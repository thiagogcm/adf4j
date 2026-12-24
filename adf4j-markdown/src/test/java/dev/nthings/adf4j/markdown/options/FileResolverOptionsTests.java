package dev.nthings.adf4j.markdown.options;

import static dev.nthings.adf4j.markdown.testing.AdfSnippets.atom;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.doc;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.macro;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.node;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;

class FileResolverOptionsTests {

  private static final String FILE_MEDIA =
      media(
          "{\"type\":\"file\",\"id\":\"abc-123\",\"collection\":\"contentId-42\","
              + "\"alt\":\"diagram\",\"__fileName\":\"diagram.png\"}");

  // No intrinsic type (no fileName/mediaType): image-ness comes from the path.
  private static final String UNTYPED_FILE_MEDIA =
      media("{\"type\":\"file\",\"id\":\"abc-123\",\"alt\":\"diagram\"}");

  // No intrinsic label: the file name lives only in the resolved path.
  private static final String UNLABELLED_FILE_MEDIA =
      media("{\"type\":\"file\",\"id\":\"abc-123\",\"collection\":\"c-42\"}");

  // The name matches an attachment supplied via the document context.
  private static final String VIEWPDF =
      doc(macro("extension", "viewpdf", "{\"name\":{\"value\":\"guide.pdf\"}}"));

  private static final AttachmentEntry GUIDE_PDF =
      AttachmentEntry.of("file-pdf-1").withTitle("guide.pdf").withMediaType("application/pdf");

  private static final List<FileResolver> unanswering =
      List.of(
          request -> null,
          request -> "  ",
          request -> {
            throw new RuntimeException("boom");
          });

  private static String media(String attrs) {
    return doc(node("mediaSingle", "{\"layout\":\"center\"}", atom("media", attrs)));
  }

  private static MarkdownResult convert(
      String adf, FileResolver resolver, AttachmentEntry... attachments) {
    return AdfToMarkdown.builder()
        .resolvers(r -> r.files(resolver))
        .build()
        .convert(adf, DocumentContext.empty().withAttachments(List.of(attachments)));
  }

  @Test
  void file_link_takes_its_label_from_the_resolved_destinations_file_name() {
    assertThat(convert(UNLABELLED_FILE_MEDIA, request -> "attachments/report.pdf").body())
        .isEqualTo("[report.pdf](attachments/report.pdf)");
  }

  @Test
  void file_link_falls_back_to_file_when_only_the_synthetic_placeholder_is_available() {
    assertThat(convert(UNLABELLED_FILE_MEDIA, null).body()).isEqualTo("[file](media:c-42/abc-123)");
  }

  @Test
  void untyped_media_is_an_image_or_a_link_by_the_extension_of_the_resolved_path() {
    assertThat(
            convert(UNTYPED_FILE_MEDIA, request -> "attachments/" + request.media().alt() + ".png")
                .body())
        .isEqualTo("![diagram](attachments/diagram.png)");
    assertThat(convert(UNTYPED_FILE_MEDIA, request -> "attachments/report.pdf").body())
        .isEqualTo("[diagram](attachments/report.pdf)");
  }

  @Test
  void resolver_turns_file_media_into_a_real_url() {
    assertThat(convert(FILE_MEDIA, request -> "https://cdn.example.com/" + request.fileId()).body())
        .isEqualTo("![diagram](https://cdn.example.com/abc-123)");
  }

  @Test
  void resolver_sees_the_inventory_entry_that_a_macro_names() {
    var body =
        convert(
                VIEWPDF,
                request ->
                    "/blobs/" + request.fileId() + "?type=" + request.attachment().mediaType(),
                GUIDE_PDF)
            .body();

    assertThat(body).isEqualTo("[PDF: guide.pdf](/blobs/file-pdf-1?type=application/pdf)");
  }

  @ParameterizedTest
  @FieldSource("unanswering")
  void without_an_answer_the_synthetic_placeholder_stays(FileResolver resolver) {
    assertThat(convert(FILE_MEDIA, resolver).body())
        .isEqualTo("![diagram](media:contentId-42/abc-123)");
    assertThat(convert(VIEWPDF, resolver, GUIDE_PDF).body())
        .isEqualTo("[PDF: guide.pdf](attachment:file-pdf-1)");
  }

  @Test
  void inventory_download_url_after_a_resolver_failure_is_still_scheme_sanitized() {
    var result =
        convert(
            FILE_MEDIA,
            request -> {
              throw new IllegalStateException("offline");
            },
            AttachmentEntry.of("abc-123").withDownloadUrl("javascript:alert(1)"));

    assertThat(result.body()).isEqualTo("![diagram](javascript%3Aalert(1))");
    assertThat(result.diagnostics())
        .extracting(Diagnostic::code)
        .containsExactly(Diagnostic.Code.CALLBACK_FAILED);
    assertThat(result.unresolved()).isEmpty();
  }

  @Test
  void hostile_filename_in_the_label_is_inline_escaped() {
    var viewpdf =
        doc(macro("extension", "viewpdf", "{\"name\":{\"value\":\"Report [final]*.pdf\"}}"));
    var entry = AttachmentEntry.of("file-pdf-1").withTitle("Report [final]*.pdf");

    assertThat(convert(viewpdf, null, entry).body())
        .isEqualTo("[PDF: Report \\[final\\]\\*.pdf](attachment:file-pdf-1)");
  }

  @Test
  void request_tells_an_embedded_file_from_one_that_a_macro_links_to() {
    var requests = new ArrayList<FileRequest>();
    FileResolver recording =
        request -> {
          requests.add(request);
          return null;
        };

    convert(FILE_MEDIA, recording, GUIDE_PDF);
    convert(VIEWPDF, recording, GUIDE_PDF);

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
    var result =
        convert(
            media("{\"type\":\"file\",\"id\":\" \",\"collection\":\"c\",\"alt\":\"draft\"}"),
            request -> "resolved");

    assertThat(result.body()).isEqualTo("[draft](media)");
    assertThat(result.unresolved()).hasSize(1);
  }
}
