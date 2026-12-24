package dev.nthings.adf4j.markdown.options;

import static dev.nthings.adf4j.markdown.testing.AdfSnippets.atom;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.doc;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.macro;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.node;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.paragraph;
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

  private static final String MEDIA_ID = "cd01b020-40c6-4e88-acf8-ddc6dcce835c";

  private static final String MEDIA_ATTRS =
      "{\"type\":\"file\",\"id\":\"" + MEDIA_ID + "\",\"collection\":\"contentId-1\"}";

  private static final String MEDIA_INLINE = doc(paragraph(atom("mediaInline", MEDIA_ATTRS)));

  private static final String MEDIA_SINGLE =
      doc(node("mediaSingle", "{}", atom("media", MEDIA_ATTRS)));

  private static String convert(String adf, AttachmentEntry... attachments) {
    var context = DocumentContext.empty().withAttachments(List.of(attachments));
    return AdfToMarkdown.create().convert(adf, context).body();
  }

  private static AttachmentEntry downloadable(String fileId) {
    return AttachmentEntry.of(fileId).withDownloadUrl(DOWNLOAD_URL);
  }

  @Test
  void viewpdf_links_to_the_entry_it_names() {
    var viewpdf = doc(macro("extension", "viewpdf", "{\"name\":{\"value\":\"guide.pdf\"}}"));

    assertThat(convert(viewpdf, downloadable("file-pdf-1").withTitle("guide.pdf")))
        .isEqualTo("[PDF: guide.pdf](" + DOWNLOAD_URL + ")");
  }

  @Test
  void a_macro_reaches_a_title_less_entry_by_file_id() {
    var viewpdf =
        doc(
            macro(
                "extension",
                "viewpdf",
                "{\"name\":{\"value\":\"guide.pdf\"},\"fileId\":{\"value\":\"file-pdf-1\"}}"));

    assertThat(convert(viewpdf, downloadable("file-pdf-1")))
        .isEqualTo("[PDF: guide.pdf](" + DOWNLOAD_URL + ")");
  }

  @Test
  void a_media_image_node_embeds_the_matching_entry() {
    assertThat(convert(MEDIA_SINGLE, downloadable(MEDIA_ID).withTitle("diagram.png")))
        .isEqualTo("![diagram.png](" + DOWNLOAD_URL + ")");
  }

  @Test
  void a_title_less_entry_supplies_its_type_and_download_url_to_media() {
    assertThat(convert(MEDIA_SINGLE, downloadable(MEDIA_ID).withMediaType("image/png")))
        .isEqualTo("![media](" + DOWNLOAD_URL + ")");
  }

  @Test
  void a_media_inline_file_node_links_to_the_matching_entry() {
    assertThat(convert(MEDIA_INLINE, downloadable(MEDIA_ID).withTitle("Model spreadsheet.xlsx")))
        .isEqualTo("[Model spreadsheet.xlsx](" + DOWNLOAD_URL + ")");
  }

  @Test
  void media_without_a_matching_entry_keeps_the_synthetic_placeholder() {
    assertThat(convert(MEDIA_INLINE, downloadable("some-other-file").withTitle("other.png")))
        .isEqualTo("[file](media:contentId-1/" + MEDIA_ID + ")");
  }
}
