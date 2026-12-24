package dev.nthings.adf4j.markdown.options;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.ConversionOptions;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.result.Diagnostic;
import java.util.List;
import org.junit.jupiter.api.Test;

class MediaResolverOptionsTests {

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

  @Test
  void file_link_takes_its_label_from_the_resolved_destinations_file_name() {
    var options = ConversionOptions.defaults().withMediaResolver(attrs -> "attachments/report.pdf");
    var markdown = AdfToMarkdown.with(options).toMarkdown(UNLABELLED_FILE_MEDIA).strip();

    assertThat(markdown).isEqualTo("[report.pdf](attachments/report.pdf)");
  }

  @Test
  void file_link_falls_back_to_file_when_only_the_synthetic_placeholder_is_available() {
    var markdown = AdfToMarkdown.create().toMarkdown(UNLABELLED_FILE_MEDIA).strip();

    assertThat(markdown).isEqualTo("[file](media:c-42/abc-123)");
  }

  @Test
  void untyped_media_embeds_as_an_image_when_the_resolved_path_has_an_image_extension() {
    var options =
        ConversionOptions.defaults()
            .withMediaResolver(attrs -> "attachments/" + attrs.alt() + ".png");
    var markdown = AdfToMarkdown.with(options).toMarkdown(UNTYPED_FILE_MEDIA).strip();

    assertThat(markdown).isEqualTo("![diagram](attachments/diagram.png)");
  }

  @Test
  void untyped_media_renders_as_a_link_when_the_resolved_path_is_not_an_image() {
    var options = ConversionOptions.defaults().withMediaResolver(attrs -> "attachments/report.pdf");
    var markdown = AdfToMarkdown.with(options).toMarkdown(UNTYPED_FILE_MEDIA).strip();

    assertThat(markdown).isEqualTo("[diagram](attachments/report.pdf)");
  }

  @Test
  void default_emits_the_synthetic_media_placeholder() {
    var markdown = AdfToMarkdown.create().toMarkdown(FILE_MEDIA).strip();

    assertThat(markdown).isEqualTo("![diagram](media:contentId-42/abc-123)");
  }

  @Test
  void resolver_turns_file_media_into_a_real_url() {
    var options =
        ConversionOptions.defaults()
            .withMediaResolver(attrs -> "https://cdn.example.com/" + attrs.id());
    var markdown = AdfToMarkdown.with(options).toMarkdown(FILE_MEDIA).strip();

    assertThat(markdown).isEqualTo("![diagram](https://cdn.example.com/abc-123)");
  }

  @Test
  void resolver_returning_null_falls_back_to_the_placeholder() {
    var options = ConversionOptions.defaults().withMediaResolver(attrs -> null);
    var markdown = AdfToMarkdown.with(options).toMarkdown(FILE_MEDIA).strip();

    assertThat(markdown).isEqualTo("![diagram](media:contentId-42/abc-123)");
  }

  @Test
  void resolver_that_throws_is_contained_and_falls_back_to_the_placeholder() {
    var options =
        ConversionOptions.defaults()
            .withMediaResolver(
                attrs -> {
                  throw new RuntimeException("boom");
                });
    var markdown = AdfToMarkdown.with(options).toMarkdown(FILE_MEDIA).strip();

    assertThat(markdown).isEqualTo("![diagram](media:contentId-42/abc-123)");
  }

  @Test
  void inventory_download_url_after_a_resolver_failure_is_still_scheme_sanitized() {
    var options =
        ConversionOptions.defaults()
            .withAttachments(
                List.of(
                    AttachmentEntry.of("abc-123")
                        .withTitle("diagram.png")
                        .withMediaType("image/png")
                        .withDownloadUrl("javascript:alert(1)")))
            .withMediaResolver(
                attrs -> {
                  throw new IllegalStateException("offline");
                });
    var result = AdfToMarkdown.with(options).convert(FILE_MEDIA);

    assertThat(result.body().strip()).isEqualTo("![diagram](javascript%3Aalert(1))");
    assertThat(result.diagnostics())
        .singleElement()
        .satisfies(
            diagnostic -> assertThat(diagnostic.code()).isEqualTo(Diagnostic.Code.CALLBACK_FAILED));
    assertThat(result.unresolved()).isEmpty();
  }
}
