package dev.nthings.adf4j.markdown.options;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.DocumentContext;
import java.util.List;
import org.junit.jupiter.api.Test;

/// A supplied attachment inventory carrying `downloadUrl`s makes real links the default: no
/// resolver callback is needed for attachment macros or `media`/`mediaInline` file nodes.
class AttachmentDownloadUrlDefaultsTests {

  private static final String DOWNLOAD_URL =
      "https://example.atlassian.net/wiki/rest/api/content/1/child/attachment/att9/download";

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

  private static final String MEDIA_INLINE =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "paragraph",
            "content": [
              {
                "type": "mediaInline",
                "attrs": {
                  "id": "cd01b020-40c6-4e88-acf8-ddc6dcce835c",
                  "collection": "contentId-1"
                }
              }
            ]
          }
        ]
      }
      """;

  private static final String MEDIA_SINGLE =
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
                "attrs": {
                  "type": "file",
                  "id": "cd01b020-40c6-4e88-acf8-ddc6dcce835c",
                  "collection": "contentId-1"
                }
              }
            ]
          }
        ]
      }
      """;

  private static DocumentContext withInventory(AttachmentEntry... attachments) {
    return DocumentContext.empty().withAttachments(List.of(attachments));
  }

  @Test
  void viewpdf_links_to_the_inventory_download_url_by_default() {
    var context =
        withInventory(
            AttachmentEntry.of("file-pdf-1")
                .withTitle("guide.pdf")
                .withMediaType("application/pdf")
                .withDownloadUrl(DOWNLOAD_URL));

    var markdown = AdfToMarkdown.create().convert(VIEWPDF, context).body().strip();

    assertThat(markdown).isEqualTo("[PDF: guide.pdf](" + DOWNLOAD_URL + ")");
  }

  @Test
  void a_title_less_entry_supplies_its_download_url_to_media_by_file_id() {
    var context =
        withInventory(
            AttachmentEntry.of("cd01b020-40c6-4e88-acf8-ddc6dcce835c")
                .withMediaType("image/png")
                .withDownloadUrl(DOWNLOAD_URL));

    var markdown = AdfToMarkdown.create().convert(MEDIA_SINGLE, context).body().strip();

    assertThat(markdown).isEqualTo("![media](" + DOWNLOAD_URL + ")");
  }

  @Test
  void a_macro_reaches_a_title_less_entry_by_file_id() {
    var viewPdf =
        """
        {"type": "doc", "version": 1, "content": [
          {"type": "extension", "attrs": {
            "extensionType": "com.atlassian.confluence.macro.core",
            "extensionKey": "viewpdf",
            "parameters": {"macroParams": {
              "name": {"value": "guide.pdf"}, "fileId": {"value": "file-pdf-1"}
            }}
          }}
        ]}
        """;
    var context = withInventory(AttachmentEntry.of("file-pdf-1").withDownloadUrl(DOWNLOAD_URL));

    var markdown = AdfToMarkdown.create().convert(viewPdf, context).body().strip();

    assertThat(markdown).isEqualTo("[PDF: guide.pdf](" + DOWNLOAD_URL + ")");
  }

  @Test
  void the_second_attachment_sharing_a_title_keeps_its_download_url() {
    var first =
        AttachmentEntry.of("first")
            .withTitle("report.png")
            .withMediaType("image/png")
            .withDownloadUrl("https://x/first");
    var second =
        AttachmentEntry.of("cd01b020-40c6-4e88-acf8-ddc6dcce835c")
            .withTitle("report.png")
            .withMediaType("image/png")
            .withDownloadUrl(DOWNLOAD_URL);

    var markdown =
        AdfToMarkdown.create().convert(MEDIA_SINGLE, withInventory(first, second)).body().strip();

    assertThat(markdown).isEqualTo("![report.png](" + DOWNLOAD_URL + ")");
  }

  @Test
  void file_resolver_still_wins_over_the_download_url() {
    var context =
        withInventory(
            AttachmentEntry.of("file-pdf-1")
                .withTitle("guide.pdf")
                .withMediaType("application/pdf")
                .withDownloadUrl(DOWNLOAD_URL));
    var converter =
        AdfToMarkdown.builder()
            .resolvers(r -> r.files(request -> "files/" + request.attachment().title()))
            .build();

    var markdown = converter.convert(VIEWPDF, context).body().strip();

    assertThat(markdown).isEqualTo("[PDF: guide.pdf](files/guide.pdf)");
  }

  @Test
  void attachments_macro_lists_the_download_urls() {
    var attachmentsMacro =
        """
        {
          "type": "doc",
          "version": 1,
          "content": [
            {
              "type": "extension",
              "attrs": {
                "extensionType": "com.atlassian.confluence.macro.core",
                "extensionKey": "attachments"
              }
            }
          ]
        }
        """;
    var context =
        withInventory(
            AttachmentEntry.of("file-pdf-1")
                .withTitle("guide.pdf")
                .withMediaType("application/pdf")
                .withDownloadUrl(DOWNLOAD_URL));

    var markdown = AdfToMarkdown.create().convert(attachmentsMacro, context).body().strip();

    assertThat(markdown).isEqualTo("- [guide.pdf](" + DOWNLOAD_URL + ")");
  }

  @Test
  void media_inline_file_node_links_to_the_matching_inventory_entry() {
    var context =
        withInventory(
            AttachmentEntry.of("cd01b020-40c6-4e88-acf8-ddc6dcce835c")
                .withTitle("Model spreadsheet.xlsx")
                .withMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                .withDownloadUrl(DOWNLOAD_URL));

    var markdown = AdfToMarkdown.create().convert(MEDIA_INLINE, context).body().strip();

    assertThat(markdown).isEqualTo("[Model spreadsheet.xlsx](" + DOWNLOAD_URL + ")");
  }

  @Test
  void media_image_node_embeds_the_matching_inventory_entry() {
    var context =
        withInventory(
            AttachmentEntry.of("cd01b020-40c6-4e88-acf8-ddc6dcce835c")
                .withTitle("diagram.png")
                .withMediaType("image/png")
                .withDownloadUrl(DOWNLOAD_URL));

    var markdown = AdfToMarkdown.create().convert(MEDIA_SINGLE, context).body().strip();

    assertThat(markdown).isEqualTo("![diagram.png](" + DOWNLOAD_URL + ")");
  }

  @Test
  void file_resolver_still_wins_over_the_inventory_entry() {
    var context =
        withInventory(
            AttachmentEntry.of("cd01b020-40c6-4e88-acf8-ddc6dcce835c")
                .withTitle("diagram.png")
                .withMediaType("image/png")
                .withDownloadUrl(DOWNLOAD_URL));
    var converter =
        AdfToMarkdown.builder()
            .resolvers(r -> r.files(request -> "local/" + request.fileId() + ".png"))
            .build();

    var markdown = converter.convert(MEDIA_SINGLE, context).body().strip();

    assertThat(markdown)
        .isEqualTo("![diagram.png](local/cd01b020-40c6-4e88-acf8-ddc6dcce835c.png)");
  }

  @Test
  void media_without_a_matching_entry_keeps_the_synthetic_placeholder() {
    var context =
        withInventory(
            AttachmentEntry.of("some-other-file")
                .withTitle("other.png")
                .withMediaType("image/png")
                .withDownloadUrl(DOWNLOAD_URL));

    var markdown = AdfToMarkdown.create().convert(MEDIA_INLINE, context).body().strip();

    assertThat(markdown)
        .isEqualTo("[file](media:contentId-1/cd01b020-40c6-4e88-acf8-ddc6dcce835c)");
  }

  @Test
  void entry_without_a_download_url_keeps_the_attachment_placeholder() {
    var context =
        withInventory(
            AttachmentEntry.of("file-pdf-1")
                .withTitle("guide.pdf")
                .withMediaType("application/pdf"));

    var markdown = AdfToMarkdown.create().convert(VIEWPDF, context).body().strip();

    assertThat(markdown).isEqualTo("[PDF: guide.pdf](attachment:file-pdf-1)");
  }

  @Test
  void file_id_match_ignores_case_and_surrounding_whitespace() {
    var context =
        withInventory(
            AttachmentEntry.of(" CD01B020-40C6-4E88-ACF8-DDC6DCCE835C ")
                .withTitle("diagram.png")
                .withMediaType("image/png")
                .withDownloadUrl(DOWNLOAD_URL));

    var markdown = AdfToMarkdown.create().convert(MEDIA_SINGLE, context).body().strip();

    assertThat(markdown).isEqualTo("![diagram.png](" + DOWNLOAD_URL + ")");
  }
}
