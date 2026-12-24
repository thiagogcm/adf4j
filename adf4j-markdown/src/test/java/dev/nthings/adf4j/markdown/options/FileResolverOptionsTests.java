package dev.nthings.adf4j.markdown.options;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.MarkdownResult;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.options.FileRequest;
import dev.nthings.adf4j.options.FileResolver;
import dev.nthings.adf4j.result.Diagnostic;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class FileResolverOptionsTests {

  // A mediaSingle wrapping a file media node carrying id + collection but no url.
  private static final String FILE_MEDIA =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "mediaSingle",
            "attrs": { "layout": "center" },
            "content": [
              {
                "type": "media",
                "attrs": {
                  "type": "file",
                  "id": "abc-123",
                  "collection": "contentId-42",
                  "alt": "diagram",
                  "__fileName": "diagram.png"
                }
              }
            ]
          }
        ]
      }
      """;

  // File media with no intrinsic type (no fileName/mediaType): image-ness comes from the path.
  private static final String UNTYPED_FILE_MEDIA =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "mediaSingle",
            "attrs": { "layout": "center" },
            "content": [
              { "type": "media", "attrs": { "type": "file", "id": "abc-123", "alt": "diagram" } }
            ]
          }
        ]
      }
      """;

  // File media with no intrinsic label: the file name lives only in the resolved path.
  private static final String UNLABELLED_FILE_MEDIA =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "mediaSingle",
            "attrs": { "layout": "center" },
            "content": [
              { "type": "media", "attrs": { "type": "file", "id": "abc-123", "collection": "c-42" } }
            ]
          }
        ]
      }
      """;

  // A viewpdf macro whose "name" matches an attachment supplied via the render context.
  private static final String VIEWPDF =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "extension",
            "attrs": {
              "extensionType": "com.atlassian.confluence.macro.core",
              "extensionKey": "viewpdf",
              "parameters": { "macroParams": { "name": { "value": "guide.pdf" } } }
            }
          }
        ]
      }
      """;

  private static MarkdownResult convertWithGuidePdf(String adf, FileResolver resolver) {
    var guide =
        AttachmentEntry.of("file-pdf-1").withTitle("guide.pdf").withMediaType("application/pdf");
    return AdfToMarkdown.builder()
        .resolvers(r -> r.files(resolver))
        .build()
        .convert(adf, DocumentContext.empty().withAttachments(List.of(guide)));
  }

  @Test
  void file_link_takes_its_label_from_the_resolved_destinations_file_name() {
    var converter =
        AdfToMarkdown.builder()
            .resolvers(r -> r.files(request -> "attachments/report.pdf"))
            .build();
    var markdown = converter.convert(UNLABELLED_FILE_MEDIA).body().strip();

    assertThat(markdown).isEqualTo("[report.pdf](attachments/report.pdf)");
  }

  @Test
  void file_link_falls_back_to_file_when_only_the_synthetic_placeholder_is_available() {
    var markdown = AdfToMarkdown.create().convert(UNLABELLED_FILE_MEDIA).body().strip();

    assertThat(markdown).isEqualTo("[file](media:c-42/abc-123)");
  }

  @Test
  void untyped_media_embeds_as_an_image_when_the_resolved_path_has_an_image_extension() {
    var converter =
        AdfToMarkdown.builder()
            .resolvers(r -> r.files(request -> "attachments/" + request.media().alt() + ".png"))
            .build();
    var markdown = converter.convert(UNTYPED_FILE_MEDIA).body().strip();

    assertThat(markdown).isEqualTo("![diagram](attachments/diagram.png)");
  }

  @Test
  void untyped_media_renders_as_a_link_when_the_resolved_path_is_not_an_image() {
    var converter =
        AdfToMarkdown.builder()
            .resolvers(r -> r.files(request -> "attachments/report.pdf"))
            .build();
    var markdown = converter.convert(UNTYPED_FILE_MEDIA).body().strip();

    assertThat(markdown).isEqualTo("[diagram](attachments/report.pdf)");
  }

  @Test
  void media_without_a_resolver_keeps_the_synthetic_placeholder() {
    var markdown = AdfToMarkdown.create().convert(FILE_MEDIA).body().strip();

    assertThat(markdown).isEqualTo("![diagram](media:contentId-42/abc-123)");
  }

  @Test
  void resolver_turns_file_media_into_a_real_url() {
    var converter =
        AdfToMarkdown.builder()
            .resolvers(r -> r.files(request -> "https://cdn.example.com/" + request.fileId()))
            .build();
    var markdown = converter.convert(FILE_MEDIA).body().strip();

    assertThat(markdown).isEqualTo("![diagram](https://cdn.example.com/abc-123)");
  }

  @Test
  void resolver_returning_null_falls_back_to_the_media_placeholder() {
    var converter = AdfToMarkdown.builder().resolvers(r -> r.files(request -> null)).build();
    var markdown = converter.convert(FILE_MEDIA).body().strip();

    assertThat(markdown).isEqualTo("![diagram](media:contentId-42/abc-123)");
  }

  @Test
  void resolver_that_throws_is_contained_and_falls_back_to_the_placeholder() {
    var converter =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.files(
                        request -> {
                          throw new RuntimeException("boom");
                        }))
            .build();
    var markdown = converter.convert(FILE_MEDIA).body().strip();

    assertThat(markdown).isEqualTo("![diagram](media:contentId-42/abc-123)");
  }

  @Test
  void inventory_download_url_after_a_resolver_failure_is_still_scheme_sanitized() {
    var converter =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.files(
                        request -> {
                          throw new IllegalStateException("offline");
                        }))
            .build();
    var context =
        DocumentContext.empty()
            .withAttachments(
                List.of(
                    AttachmentEntry.of("abc-123")
                        .withTitle("diagram.png")
                        .withMediaType("image/png")
                        .withDownloadUrl("javascript:alert(1)")));
    var result = converter.convert(FILE_MEDIA, context);

    assertThat(result.body().strip()).isEqualTo("![diagram](javascript%3Aalert(1))");
    assertThat(result.diagnostics())
        .singleElement()
        .satisfies(
            diagnostic -> assertThat(diagnostic.code()).isEqualTo(Diagnostic.Code.CALLBACK_FAILED));
    assertThat(result.unresolved()).isEmpty();
  }

  @Test
  void an_attachment_without_a_resolver_keeps_the_synthetic_placeholder() {
    var markdown = convertWithGuidePdf(VIEWPDF, null).body().strip();

    assertThat(markdown).isEqualTo("[PDF: guide.pdf](attachment:file-pdf-1)");
  }

  @Test
  void resolver_sees_the_inventory_entry_that_a_macro_names() {
    var markdown =
        convertWithGuidePdf(
                VIEWPDF,
                request ->
                    "/blobs/" + request.fileId() + "?type=" + request.attachment().mediaType())
            .body()
            .strip();

    assertThat(markdown).isEqualTo("[PDF: guide.pdf](/blobs/file-pdf-1?type=application/pdf)");
  }

  @Test
  void resolver_returning_blank_falls_back_to_the_attachment_placeholder() {
    var markdown = convertWithGuidePdf(VIEWPDF, request -> "  ").body().strip();

    assertThat(markdown).isEqualTo("[PDF: guide.pdf](attachment:file-pdf-1)");
  }

  @Test
  void hostile_filename_in_the_label_is_inline_escaped() {
    var hostileViewpdf =
        """
        {
          "type": "doc",
          "version": 1,
          "content": [
            {
              "type": "extension",
              "attrs": {
                "extensionType": "com.atlassian.confluence.macro.core",
                "extensionKey": "viewpdf",
                "parameters": { "macroParams": { "name": { "value": "Report [final]*.pdf" } } }
              }
            }
          ]
        }
        """;
    var context =
        DocumentContext.empty()
            .withAttachments(
                List.of(
                    AttachmentEntry.of("file-pdf-1")
                        .withTitle("Report [final]*.pdf")
                        .withMediaType("application/pdf")));

    var markdown = AdfToMarkdown.create().convert(hostileViewpdf, context).body().strip();

    assertThat(markdown).isEqualTo("[PDF: Report \\[final\\]\\*.pdf](attachment:file-pdf-1)");
  }

  @Test
  void request_tells_an_embedded_file_from_one_that_a_macro_links_to() {
    var requests = new ArrayList<FileRequest>();
    FileResolver recording =
        request -> {
          requests.add(request);
          return null;
        };

    convertWithGuidePdf(FILE_MEDIA, recording);
    convertWithGuidePdf(VIEWPDF, recording);

    assertThat(requests).hasSize(2);
    var embedded = requests.getFirst();
    assertThat(embedded.fileId()).isEqualTo("abc-123");
    assertThat(embedded.media().collection()).isEqualTo("contentId-42");
    assertThat(embedded.attachment()).isNull();
    assertThat(embedded.path()).isEqualTo("/content/0/content/0");
    var linked = requests.getLast();
    assertThat(linked.fileId()).isEqualTo("file-pdf-1");
    assertThat(linked.media()).isNull();
    assertThat(linked.attachment().title()).isEqualTo("guide.pdf");
    assertThat(linked.path()).isEqualTo("/content/0");
  }

  @Test
  void a_media_node_without_a_file_id_is_never_asked_for() {
    var requests = new ArrayList<FileRequest>();
    var converter =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.files(
                        request -> {
                          requests.add(request);
                          return "resolved";
                        }))
            .build();
    var result =
        converter.convert(
            """
                {
                  "type": "doc",
                  "version": 1,
                  "content": [
                    {
                      "type": "mediaSingle",
                      "content": [
                        {
                          "type": "media",
                          "attrs": { "type": "file", "id": " ", "collection": "c", "alt": "draft" }
                        }
                      ]
                    }
                  ]
                }
                """);

    assertThat(requests).isEmpty();
    assertThat(result.body()).doesNotContain("resolved");
    assertThat(result.unresolved()).hasSize(1);
  }
}
