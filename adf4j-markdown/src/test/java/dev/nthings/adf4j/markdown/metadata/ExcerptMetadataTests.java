package dev.nthings.adf4j.markdown.metadata;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.ConversionOptions;
import org.junit.jupiter.api.Test;

class ExcerptMetadataTests {

  private static final String SOURCE_PAGE_WITH_EXCERPT =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          { "type": "paragraph", "content": [ { "type": "text", "text": "before" } ] },
          {
            "type": "bodiedExtension",
            "attrs": {
              "extensionType": "com.atlassian.confluence.macro.core",
              "extensionKey": "excerpt",
              "parameters": {
                "macroParams": {
                  "name": { "value": "Known Issues" },
                  "atlassian-macro-output-type": { "value": "BLOCK" }
                }
              }
            },
            "content": [
              { "type": "paragraph", "content": [ { "type": "text", "text": "shared *fragment*" } ] }
            ]
          },
          { "type": "paragraph", "content": [ { "type": "text", "text": "after" } ] }
        ]
      }
      """;

  private static final String PAGE_WITH_INCLUDES =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "extension",
            "attrs": {
              "extensionType": "com.atlassian.confluence.macro.core",
              "extensionKey": "excerpt-include",
              "parameters": { "macroParams": { "": { "value": "Source Page" } } }
            }
          },
          {
            "type": "paragraph",
            "content": [
              {
                "type": "inlineExtension",
                "attrs": {
                  "extensionType": "com.atlassian.confluence.macro.core",
                  "extensionKey": "excerpt-include",
                  "parameters": {
                    "macroParams": {
                      "": { "value": "Source Page" },
                      "name": { "value": "Known Issues" }
                    }
                  }
                }
              }
            ]
          }
        ]
      }
      """;

  @Test
  void the_excerpt_body_still_renders_transparently_on_the_source_page() {
    var markdown = AdfToMarkdown.create().toMarkdown(SOURCE_PAGE_WITH_EXCERPT);

    assertThat(markdown)
        .isEqualTo(
            """
            before

            shared \\*fragment\\*

            after""");
  }

  @Test
  void a_definition_converts_into_resolver_ready_markdown() {
    // Documented recipe: index excerpts, render one standalone, answer includes elsewhere.
    var converter = AdfToMarkdown.create();
    var excerpt =
        converter.analyze(AdfJson.parse(SOURCE_PAGE_WITH_EXCERPT)).metadata().excerpts().getFirst();
    var fragmentMarkdown = converter.convert(excerpt).body();

    var options =
        ConversionOptions.defaults()
            .withExcerptResolver(
                reference ->
                    "Known Issues".equals(reference.excerptName()) ? fragmentMarkdown : null);
    var result = AdfToMarkdown.with(options).convert(PAGE_WITH_INCLUDES);

    assertThat(fragmentMarkdown).isEqualTo("shared \\*fragment\\*");
    assertThat(result.body())
        .isEqualTo(
            """
            \\[Excerpt include: Source Page\\]

            shared \\*fragment\\*""");
    // The unnamed include declined and stays trackable; the named one resolved.
    assertThat(result.unresolved()).hasSize(1);
  }

  @Test
  void converting_a_definition_ignores_the_document_title() {
    var options = ConversionOptions.defaults().withDocumentTitle("Source page");
    var converter = AdfToMarkdown.with(options);
    var parsed = AdfJson.parse(SOURCE_PAGE_WITH_EXCERPT);
    var excerpt = converter.analyze(parsed).metadata().excerpts().getFirst();

    assertThat(converter.convert(excerpt).body()).isEqualTo("shared \\*fragment\\*");
    // The title still belongs to the whole page.
    assertThat(converter.convert(parsed).body())
        .isEqualTo(
            """
            # Source page

            before

            shared \\*fragment\\*

            after""");
  }
}
