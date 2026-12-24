package dev.nthings.adf4j.markdown.metadata;

import static dev.nthings.adf4j.markdown.testing.AdfSnippets.doc;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.macro;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.paragraph;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.text;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.AdfAnalysis;
import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.options.DocumentContext;
import org.junit.jupiter.api.Test;

class ExcerptMetadataTests {

  private static final String SOURCE_PAGE_WITH_EXCERPT =
      doc(
          paragraph(text("before")),
          macro(
              "bodiedExtension",
              "excerpt",
              "{\"name\":{\"value\":\"Known Issues\"}}",
              paragraph(text("shared *fragment*"))),
          paragraph(text("after")));

  private static final String PAGE_WITH_INCLUDES =
      doc(
          macro("extension", "excerpt-include", "{\"\":{\"value\":\"Source Page\"}}"),
          paragraph(
              macro(
                  "inlineExtension",
                  "excerpt-include",
                  "{\"\":{\"value\":\"Source Page\"},\"name\":{\"value\":\"Known Issues\"}}")));

  @Test
  void the_excerpt_body_still_renders_transparently_on_the_source_page() {
    var markdown = AdfToMarkdown.create().convert(SOURCE_PAGE_WITH_EXCERPT).body();

    assertThat(markdown)
        .isEqualTo(
            """
            before

            shared \\*fragment\\*

            after""");
  }

  @Test
  void a_definition_from_the_source_page_answers_includes_elsewhere() {
    // Documented recipe: index excerpts, then answer includes from the index.
    var excerpt = AdfAnalysis.analyze(SOURCE_PAGE_WITH_EXCERPT).metadata().excerpts().getFirst();

    var including =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.excerpts(
                        request ->
                            "Known Issues".equals(request.reference().excerptName())
                                ? excerpt
                                : null))
            .build();
    var result = including.convert(PAGE_WITH_INCLUDES);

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
    var context = DocumentContext.empty().withTitle("Source page");
    var converter = AdfToMarkdown.create();
    var parsed = AdfJson.parse(SOURCE_PAGE_WITH_EXCERPT);
    var excerpt = AdfAnalysis.analyze(parsed).metadata().excerpts().getFirst();

    assertThat(converter.convert(excerpt, context).body()).isEqualTo("shared \\*fragment\\*");
    // The title still belongs to the whole page.
    assertThat(converter.convert(parsed, context).body())
        .isEqualTo(
            """
            # Source page

            before

            shared \\*fragment\\*

            after""");
  }
}
