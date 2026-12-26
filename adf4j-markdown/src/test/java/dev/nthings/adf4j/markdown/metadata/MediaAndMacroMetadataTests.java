package dev.nthings.adf4j.markdown.metadata;

import static dev.nthings.adf4j.markdown.testing.AdfSnippets.atom;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.doc;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.link;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.macro;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.node;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.quote;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.text;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.internal.AttachmentReferenceRecord;
import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.metadata.ContentMetadata;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.DocumentContext;
import java.util.List;
import org.junit.jupiter.api.Test;

/// Metadata reports what renders: references in a subtree the renderer drops, or behind a
/// placeholder macro, are not references.
class MediaAndMacroMetadataTests {

  private static final AdfToMarkdown CONVERTER = AdfToMarkdown.create();

  private static ContentMetadata metadata(String adf) {
    return CONVERTER.convert(adf).metadata();
  }

  private static String external(String url) {
    return atom("media", "{\"type\":\"external\",\"url\":" + quote(url) + "}");
  }

  private static String mediaSingle(String marks, String... content) {
    return node("mediaSingle", "{}", content)
        .replace("\"content\"", "\"marks\":[" + marks + "],\"content\"");
  }

  @Test
  void a_link_mark_on_a_media_single_is_a_reference() {
    var result =
        CONVERTER.convert(
            doc(mediaSingle(link("https://l.example"), external("https://i.example/a.png"))));

    assertThat(result.body()).isEqualTo("[![media](https://i.example/a.png)](https://l.example)");
    assertThat(result.metadata().links())
        .containsExactly("https://l.example", "https://i.example/a.png");
  }

  @Test
  void a_page_link_mark_on_a_media_single_is_a_page_reference() {
    var page = "https://x.atlassian.net/wiki/spaces/S/pages/123/T";

    assertThat(metadata(doc(mediaSingle(link(page), external("https://i/a.png")))).pages())
        .containsExactly("123");
  }

  @Test
  void a_media_group_still_feeds_its_items_and_a_media_single_its_caption() {
    var caption = node("caption", "{}", text("c", link("https://caption.example")));

    assertThat(
            metadata(
                    doc(
                        node("mediaGroup", "{}", external("https://a/1.png")),
                        mediaSingle("", external("https://b/2.png"), caption)))
                .links())
        .containsExactly("https://a/1.png", "https://b/2.png", "https://caption.example");
  }

  @Test
  void a_media_source_type_is_not_a_mime_type() {
    var file = atom("media", "{\"type\":\"file\",\"id\":\"f1\",\"url\":\"https://i/1\"}");
    var named =
        atom(
            "media",
            "{\"type\":\"external\",\"id\":\"f2\",\"__fileName\":\"a.png\",\"url\":\"https://i/2\"}");

    assertThat(metadata(doc(mediaSingle("", file), mediaSingle("", named))).attachments())
        .containsExactly(
            new AttachmentReferenceRecord("f1", null, null, null),
            new AttachmentReferenceRecord("f2", "a.png", "image/png", null));
  }

  @Test
  void a_local_id_is_not_a_file_id() {
    var media = atom("media", "{\"type\":\"file\",\"localId\":\"editor-1\"}");

    assertThat(metadata(doc(mediaSingle("", media))).attachments()).isEmpty();
  }

  @Test
  void a_link_on_several_media_wraps_each_image_so_the_links_survive() {
    var markdown =
        CONVERTER
            .convert(
                doc(
                    mediaSingle(
                        link("https://l"),
                        external("https://i/a.png"),
                        external("https://i/b.png"))))
            .body();

    assertThat(markdown)
        .isEqualTo(
            "[![media](https://i/a.png)](https://l)\n\n[![media](https://i/b.png)](https://l)");
  }

  @Test
  void page_tree_excerpt_and_attachment_macros_are_recorded() {
    var context =
        DocumentContext.empty()
            .withAttachments(
                List.of(
                    AttachmentEntry.of("1").withTitle("a.pdf").withMediaType("application/pdf")));
    var metadata =
        AdfToMarkdown.create()
            .convert(
                doc(
                    macro("extension", "pagetree", "{}"),
                    macro("extension", "excerpt-include", "{\"\":{\"value\":\"Page\"}}"),
                    macro("extension", "attachments", "{}")),
                context)
            .metadata();

    assertThat(metadata.pageTrees()).hasSize(1);
    assertThat(metadata.excerptIncludes()).hasSize(1);
    assertThat(metadata.attachments()).hasSize(1);
  }
}
