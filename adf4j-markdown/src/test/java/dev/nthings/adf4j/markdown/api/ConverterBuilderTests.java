package dev.nthings.adf4j.markdown.api;

import static dev.nthings.adf4j.ast.Adf.bodiedExtension;
import static dev.nthings.adf4j.ast.Adf.doc;
import static dev.nthings.adf4j.ast.Adf.extension;
import static dev.nthings.adf4j.ast.Adf.hardBreak;
import static dev.nthings.adf4j.ast.Adf.link;
import static dev.nthings.adf4j.ast.Adf.macroParameters;
import static dev.nthings.adf4j.ast.Adf.media;
import static dev.nthings.adf4j.ast.Adf.mediaSingle;
import static dev.nthings.adf4j.ast.Adf.paragraph;
import static dev.nthings.adf4j.ast.Adf.text;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.metadata.ExcerptDefinition;
import dev.nthings.adf4j.options.PageLink;
import dev.nthings.adf4j.options.PageTreeEntry;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/// Sections of the builder accumulate, and converters never share state with it.
class ConverterBuilderTests {

  private static final String MACROS = "com.atlassian.confluence.macro.core";
  private static final AdfDocument EVERY_CALLBACK =
      doc(
          mediaSingle(media("file-1", "collection")),
          paragraph(text("page", link("https://x.example/wiki/spaces/S/pages/12345/Spec"))),
          extension(MACROS, "pagetree"),
          extension(MACROS, "excerpt-include", macroParameters(Map.of("", "Source"))),
          bodiedExtension("app", "report", paragraph("body")));

  @Test
  void sections_accumulate_over_several_calls() {
    var document = doc(paragraph(text("f(x)"), hardBreak(), text("next")));

    var converter =
        AdfToMarkdown.builder()
            .markdown(m -> m.escapeParentheses(true))
            .markdown(m -> m.collapseHardBreaks(true))
            .build();

    assertThat(converter.convert(document).body()).isEqualTo("f\\(x\\)\nnext");
  }

  @Test
  void every_resolver_reaches_the_converter() {
    var converter =
        AdfToMarkdown.builder()
            .resolvers(r -> r.files(file -> "files/" + file.fileId()))
            .resolvers(r -> r.pageLinks(page -> PageLink.of("pages/" + page.pageId())))
            .resolvers(r -> r.pageTrees(tree -> List.of(PageTreeEntry.of(0, "Child"))))
            .resolvers(
                r ->
                    r.excerpts(
                        include -> new ExcerptDefinition(null, List.of(paragraph("shared")))))
            .resolvers(r -> r.extensions((extension, _) -> report(extension.extensionKey())))
            .build();

    var result = converter.convert(EVERY_CALLBACK);

    assertThat(result.body())
        .isEqualTo(
            """
            [file-1](files/file-1)

            [page](pages/12345)

            - Child

            shared

            Report""");
    assertThat(result.unresolved()).isEmpty();
  }

  @Test
  void null_removes_a_resolver_and_no_renderers_remove_them_all() {
    var plain = AdfToMarkdown.create();
    var configured =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.files(file -> "file")
                        .pageLinks(page -> PageLink.of("page"))
                        .pageIds(page -> "1")
                        .pageTrees(tree -> List.of())
                        .excerpts(include -> new ExcerptDefinition(null, List.of()))
                        .extensions((_, _) -> "extension"))
            .build();

    var cleared =
        configured.toBuilder()
            .resolvers(
                r ->
                    r.files(null)
                        .pageLinks(null)
                        .pageIds(null)
                        .pageTrees(null)
                        .excerpts(null)
                        .extensions())
            .build();

    assertThat(configured.convert(EVERY_CALLBACK)).isNotEqualTo(plain.convert(EVERY_CALLBACK));
    assertThat(cleared.convert(EVERY_CALLBACK)).isEqualTo(plain.convert(EVERY_CALLBACK));
  }

  @Test
  void later_builder_calls_leave_built_converters_alone() {
    var document = doc(paragraph("f(x)"));
    var builder = AdfToMarkdown.builder();
    var before = builder.build();
    var after = builder.markdown(m -> m.escapeParentheses(true)).build();
    var derived = after.toBuilder().markdown(m -> m.escapeParentheses(false)).build();

    assertThat(before.convert(document).body()).isEqualTo("f(x)");
    assertThat(after.convert(document).body()).isEqualTo("f\\(x\\)");
    assertThat(derived.convert(document).body()).isEqualTo("f(x)");
  }

  @Test
  void a_null_policy_is_rejected_where_it_is_set() {
    var builder = AdfToMarkdown.builder();

    assertThatNullPointerException().isThrownBy(() -> builder.unknownNodes(null));
    assertThatNullPointerException().isThrownBy(() -> builder.markdown(m -> m.tableFallback(null)));
  }

  private static String report(String extensionKey) {
    return extensionKey.equals("report") ? "Report" : null;
  }
}
