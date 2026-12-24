package dev.nthings.adf4j.markdown.options;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import dev.nthings.adf4j.ast.Adf;
import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.metadata.ExcerptDefinition;
import dev.nthings.adf4j.options.ExcerptRequest;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.UnresolvedResource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ExcerptResolverOptionsTests {

  // A block-level excerpt-include targeting the unnamed excerpt of another page.
  private static final String BLOCK_EXCERPT_INCLUDE =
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
              "parameters": {
                "macroParams": {
                  "": { "value": "Shared Notices" },
                  "nopanel": { "value": "true" }
                }
              }
            }
          }
        ]
      }
      """;

  // The shape observed in the wild: an inline extension targeting a named excerpt.
  private static final String INLINE_NAMED_EXCERPT_INCLUDE =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "paragraph",
            "content": [
              { "type": "text", "text": "Status: " },
              {
                "type": "inlineExtension",
                "attrs": {
                  "extensionType": "com.atlassian.confluence.macro.core",
                  "extensionKey": "excerpt-include",
                  "parameters": {
                    "macroParams": {
                      "": { "value": "Dados Cadastrais" },
                      "name": { "value": "Problemas Conhecidos" },
                      "nopanel": { "value": "true" }
                    }
                  }
                }
              }
            ]
          }
        ]
      }
      """;

  // No source page in the default parameter: not a usable reference.
  private static final String MALFORMED_EXCERPT_INCLUDE =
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
              "parameters": { "macroParams": { "nopanel": { "value": "true" } } }
            }
          }
        ]
      }
      """;

  @Test
  void a_resolver_sees_the_reference_and_where_it_is() {
    var seen = new ExcerptRequest[1];
    var converter =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.excerpts(
                        request -> {
                          seen[0] = request;
                          return null;
                        }))
            .build();

    converter.convert(BLOCK_EXCERPT_INCLUDE);

    assertThat(seen[0].path()).isEqualTo("/content/0");
    var reference = seen[0].reference();
    assertThat(reference.page()).isEqualTo("Shared Notices");
    assertThat(reference.excerptName()).isNull();
    assertThat(reference.parameters()).containsEntry("nopanel", "true");
  }

  @Test
  void without_a_resolver_the_macro_keeps_a_placeholder_and_is_reported_unresolved() {
    var result = AdfToMarkdown.create().convert(BLOCK_EXCERPT_INCLUDE);

    assertThat(result.body()).isEqualTo("\\[Excerpt include: Shared Notices\\]");
    assertThat(result.unresolved())
        .singleElement()
        .isInstanceOfSatisfying(
            UnresolvedResource.Excerpt.class,
            missing -> assertThat(missing.reference().page()).isEqualTo("Shared Notices"));
    assertThat(result.diagnostics())
        .extracting(Diagnostic::code)
        .containsExactly(Diagnostic.Code.EXCERPT_UNRESOLVED);
  }

  @Test
  void a_named_include_placeholder_names_the_excerpt() {
    var result = AdfToMarkdown.create().convert(INLINE_NAMED_EXCERPT_INCLUDE);

    assertThat(result.body())
        .isEqualTo("Status: \\[Excerpt include: Dados Cadastrais / Problemas Conhecidos\\]");
    assertThat(result.unresolved())
        .singleElement()
        .isInstanceOfSatisfying(
            UnresolvedResource.Excerpt.class,
            missing -> {
              assertThat(missing.reference().page()).isEqualTo("Dados Cadastrais");
              assertThat(missing.reference().excerptName()).isEqualTo("Problemas Conhecidos");
              assertThat(missing.fallback())
                  .isEqualTo("\\[Excerpt include: Dados Cadastrais / Problemas Conhecidos\\]");
            });
  }

  @Test
  void a_declining_resolver_keeps_the_placeholder_and_records_the_reference() {
    var converter = AdfToMarkdown.builder().resolvers(r -> r.excerpts(request -> null)).build();

    var result = converter.convert(BLOCK_EXCERPT_INCLUDE);

    assertThat(result.body()).isEqualTo("\\[Excerpt include: Shared Notices\\]");
    assertThat(result.unresolved()).hasSize(1);
  }

  @Test
  void a_throwing_resolver_counts_as_declined() {
    var converter =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.excerpts(
                        request -> {
                          throw new IllegalStateException("index unavailable");
                        }))
            .build();

    var result = converter.convert(BLOCK_EXCERPT_INCLUDE);

    assertThat(result.body()).isEqualTo("\\[Excerpt include: Shared Notices\\]");
    assertThat(result.unresolved()).hasSize(1);
  }

  @Test
  void an_empty_excerpt_suppresses_the_macro_and_counts_as_resolved() {
    var converter =
        AdfToMarkdown.builder()
            .resolvers(r -> r.excerpts(request -> new ExcerptDefinition(null, List.of())))
            .build();

    var result = converter.convert(BLOCK_EXCERPT_INCLUDE);

    assertThat(result.body()).isEmpty();
    assertThat(result.unresolved()).isEmpty();
  }

  @Test
  void an_include_without_a_source_page_falls_back_to_the_generic_placeholder() {
    var converter =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.excerpts(
                        request -> new ExcerptDefinition(null, List.of(Adf.paragraph("resolved")))))
            .build();

    var result = converter.convert(MALFORMED_EXCERPT_INCLUDE);

    assertThat(result.body())
        .isEqualTo("\\[Extension: com.atlassian.confluence.macro.core/excerpt-include\\]");
    assertThat(result.unresolved()).isEmpty();
    assertThat(result.diagnostics())
        .anyMatch(
            d ->
                d.code() == Diagnostic.Code.UNSUPPORTED_MACRO
                    && d.severity() == Diagnostic.Severity.WARNING);
  }

  @Test
  void a_resolver_renders_the_excerpt_blocks_in_place() {
    var definition =
        new ExcerptDefinition(
            null,
            List.of(
                Adf.paragraph(Adf.text("Shared", Adf.strong()), Adf.text(" notice")),
                Adf.bulletList(Adf.listItem("Item one"))));
    var converter =
        AdfToMarkdown.builder().resolvers(r -> r.excerpts(request -> definition)).build();

    var result = converter.convert(BLOCK_EXCERPT_INCLUDE);

    assertThat(result.body()).isEqualTo("**Shared** notice\n\n- Item one");
    assertThat(result.unresolved()).isEmpty();
  }

  @Test
  void a_single_paragraph_renders_inline_for_an_inline_include() {
    var definition =
        new ExcerptDefinition(
            "Problemas Conhecidos", List.of(Adf.paragraph(Adf.text("none", Adf.em()))));
    var converter =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.excerpts(
                        request ->
                            "Problemas Conhecidos".equals(request.reference().excerptName())
                                ? definition
                                : null))
            .build();

    var result = converter.convert(INLINE_NAMED_EXCERPT_INCLUDE);

    assertThat(result.body()).isEqualTo("Status: *none*");
    assertThat(result.unresolved()).isEmpty();
  }

  @Test
  void a_cyclic_excerpt_expands_once_and_falls_back_to_placeholder() {
    var recursiveInclude =
        Adf.extension(
            "com.atlassian.confluence.macro.core",
            "excerpt-include",
            Adf.macroParameters(Map.of("", "Self")));
    var definition = new ExcerptDefinition(null, List.of(recursiveInclude));
    var requested = new ArrayList<String>();
    var converter =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.excerpts(
                        request -> {
                          requested.add(request.reference().page());
                          return definition;
                        }))
            .build();

    var result = converter.convert(BLOCK_EXCERPT_INCLUDE);

    assertThat(result.isSuccess()).isTrue();
    assertThat(result.body()).isEqualTo("\\[Excerpt include: Self\\]");
    assertThat(result.unresolved()).hasSize(1);
    // The outer page and "Self" are each resolved once; the cycle is cut before a third lookup.
    assertThat(requested).hasSize(2).doesNotHaveDuplicates();
  }

  @Test
  void repeated_includes_of_one_excerpt_resolve_once_per_render() {
    var include =
        Adf.extension(
            "com.atlassian.confluence.macro.core",
            "excerpt-include",
            Adf.macroParameters(Map.of("", "Shared")));
    var calls = new AtomicInteger();
    var converter =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.excerpts(
                        request -> {
                          calls.incrementAndGet();
                          return new ExcerptDefinition(null, List.of(Adf.paragraph("Notice")));
                        }))
            .build();

    var result = converter.convert(Adf.doc(include, include));

    assertThat(result.body()).isEqualTo("Notice\n\nNotice");
    assertThat(calls).hasValue(1);
  }

  @Test
  void content_from_another_page_is_reported_at_the_macro_that_includes_it() {
    var linked = Adf.link("https://x.example/wiki/spaces/S/pages/12345/Spec");
    var excerpt =
        new ExcerptDefinition(
            null,
            List.of(
                Adf.paragraph(Adf.text("red", Adf.textColor("#ff0000")), Adf.text("spec", linked)),
                Adf.mediaSingle(Adf.media("file-1", "c"))));
    var linkPaths = new ArrayList<String>();
    var filePaths = new ArrayList<String>();
    var converter =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.excerpts(request -> excerpt)
                        .pageLinks(
                            request -> {
                              linkPaths.add(request.path());
                              return null;
                            })
                        .files(
                            request -> {
                              filePaths.add(request.path());
                              return null;
                            }))
            .build();

    var result = converter.convert(BLOCK_EXCERPT_INCLUDE);

    assertThat(result.diagnostics())
        .extracting(Diagnostic::code, Diagnostic::path)
        .containsExactly(
            tuple(Diagnostic.Code.VISUAL_MARK_OMITTED, "/content/0"),
            tuple(Diagnostic.Code.MEDIA_UNRESOLVED, "/content/0"));
    assertThat(result.unresolved()).extracting(UnresolvedResource::path).containsOnly("/content/0");
    assertThat(linkPaths).containsExactly("/content/0");
    assertThat(filePaths).containsExactly("/content/0");
  }
}
