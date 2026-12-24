package dev.nthings.adf4j.markdown.options;

import static dev.nthings.adf4j.ast.Adf.bulletList;
import static dev.nthings.adf4j.ast.Adf.doc;
import static dev.nthings.adf4j.ast.Adf.em;
import static dev.nthings.adf4j.ast.Adf.extension;
import static dev.nthings.adf4j.ast.Adf.hardBreak;
import static dev.nthings.adf4j.ast.Adf.heading;
import static dev.nthings.adf4j.ast.Adf.indentation;
import static dev.nthings.adf4j.ast.Adf.inlineExtension;
import static dev.nthings.adf4j.ast.Adf.link;
import static dev.nthings.adf4j.ast.Adf.listItem;
import static dev.nthings.adf4j.ast.Adf.macroParameters;
import static dev.nthings.adf4j.ast.Adf.media;
import static dev.nthings.adf4j.ast.Adf.mediaSingle;
import static dev.nthings.adf4j.ast.Adf.paragraph;
import static dev.nthings.adf4j.ast.Adf.strong;
import static dev.nthings.adf4j.ast.Adf.text;
import static dev.nthings.adf4j.ast.Adf.textColor;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.MACRO_TYPE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import dev.nthings.adf4j.ast.AdfBlock;
import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.ast.Extension;
import dev.nthings.adf4j.ast.InlineExtension;
import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.metadata.ExcerptDefinition;
import dev.nthings.adf4j.options.ExcerptRequest;
import dev.nthings.adf4j.options.ExcerptResolver;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.UnresolvedResource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ExcerptResolverOptionsTests {

  private static final AdfDocument BLOCK_EXCERPT_INCLUDE =
      doc(include(Map.of("", "Shared Notices", "nopanel", "true")));

  // The shape observed in the wild: an inline extension targeting a named excerpt.
  private static final AdfDocument INLINE_NAMED_EXCERPT_INCLUDE =
      doc(
          paragraph(
              text("Status: "),
              inlineExtension(
                  MACRO_TYPE,
                  "excerpt-include",
                  macroParameters(
                      Map.of("", "Dados Cadastrais", "name", "Problemas Conhecidos")))));

  private static Extension include(String page) {
    return include(Map.of("", page));
  }

  private static Extension include(Map<String, String> params) {
    return extension(MACRO_TYPE, "excerpt-include", macroParameters(params));
  }

  private static AdfToMarkdown resolving(ExcerptResolver resolver) {
    return AdfToMarkdown.builder().resolvers(r -> r.excerpts(resolver)).build();
  }

  private static ExcerptDefinition excerpt(AdfBlock... blocks) {
    return new ExcerptDefinition(null, List.of(blocks));
  }

  @Test
  void a_resolver_sees_the_reference_and_where_it_is() {
    var seen = new ArrayList<ExcerptRequest>();

    resolving(
            request -> {
              seen.add(request);
              return null;
            })
        .convert(BLOCK_EXCERPT_INCLUDE);

    assertThat(seen).singleElement().extracting(ExcerptRequest::path).isEqualTo("/content/0");
    var reference = seen.getFirst().reference();
    assertThat(reference.page()).isEqualTo("Shared Notices");
    assertThat(reference.excerptName()).isNull();
    assertThat(reference.parameters()).containsEntry("nopanel", "true");
  }

  @Test
  void without_an_answer_the_macro_keeps_a_placeholder_and_is_reported_unresolved() {
    ExcerptResolver throwing =
        request -> {
          throw new IllegalStateException("index unavailable");
        };

    for (var converter :
        List.of(AdfToMarkdown.create(), resolving(request -> null), resolving(throwing))) {
      var result = converter.convert(BLOCK_EXCERPT_INCLUDE);

      assertThat(result.body()).isEqualTo("\\[Excerpt include: Shared Notices\\]");
      assertThat(result.unresolved())
          .singleElement()
          .isInstanceOfSatisfying(
              UnresolvedResource.Excerpt.class,
              missing -> assertThat(missing.reference().page()).isEqualTo("Shared Notices"));
      assertThat(result.diagnostics())
          .extracting(Diagnostic::code)
          .contains(Diagnostic.Code.EXCERPT_UNRESOLVED);
    }
  }

  @Test
  void a_named_include_placeholder_names_the_excerpt() {
    var result = AdfToMarkdown.create().convert(INLINE_NAMED_EXCERPT_INCLUDE);

    assertThat(result.body())
        .isEqualTo("Status: \\[Excerpt include: Dados Cadastrais / Problemas Conhecidos\\]");
    assertThat(result.unresolved())
        .extracting(UnresolvedResource::fallback)
        .containsExactly("\\[Excerpt include: Dados Cadastrais / Problemas Conhecidos\\]");
  }

  @Test
  void an_empty_excerpt_suppresses_the_macro_and_counts_as_resolved() {
    var result = resolving(request -> excerpt()).convert(BLOCK_EXCERPT_INCLUDE);

    assertThat(result.body()).isEmpty();
    assertThat(result.unresolved()).isEmpty();
  }

  @Test
  void an_include_without_a_source_page_falls_back_to_the_generic_placeholder() {
    var converter = resolving(request -> excerpt(paragraph("resolved")));

    var result = converter.convert(doc(include(Map.of("nopanel", "true"))));

    assertThat(result.body())
        .isEqualTo("\\[Extension: com.atlassian.confluence.macro.core/excerpt-include\\]");
    assertThat(result.unresolved()).isEmpty();
    assertThat(result.diagnostics())
        .extracting(Diagnostic::code)
        .containsExactly(Diagnostic.Code.UNSUPPORTED_MACRO);
  }

  @Test
  void a_resolver_renders_the_excerpt_blocks_in_place() {
    var definition =
        excerpt(
            paragraph(text("Shared", strong()), text(" notice")), bulletList(listItem("Item one")));

    var result = resolving(request -> definition).convert(BLOCK_EXCERPT_INCLUDE);

    assertThat(result.body()).isEqualTo("**Shared** notice\n\n- Item one");
    assertThat(result.unresolved()).isEmpty();
  }

  @Test
  void a_single_paragraph_renders_inline_for_an_inline_include() {
    var converter = resolving(request -> excerpt(paragraph(text("none", em()))));

    assertThat(converter.convert(INLINE_NAMED_EXCERPT_INCLUDE).body()).isEqualTo("Status: *none*");
  }

  // One page of each kind of content, and `nested` only includes `list`.
  private static final AdfToMarkdown PAGES =
      resolving(
          request ->
              switch (request.reference().page()) {
                case "word" -> excerpt(paragraph(text("none", em())));
                case "list" -> excerpt(bulletList(listItem("Item")));
                case "nested" -> excerpt(paragraph(inlineInclude("list")));
                case "section" -> excerpt(paragraph("Intro"), heading(3, "Title"));
                default -> excerpt();
              });

  private static InlineExtension inlineInclude(String page) {
    return inlineExtension(MACRO_TYPE, "excerpt-include", macroParameters(Map.of("", page)));
  }

  @Test
  void whole_blocks_stand_apart_from_what_is_beside_an_inline_include() {
    var body =
        PAGES
            .convert(
                doc(
                    paragraph(
                        text("Before "),
                        inlineInclude("word"),
                        inlineInclude("list"),
                        text(" "),
                        inlineInclude("empty"),
                        inlineInclude("section"),
                        hardBreak(),
                        text("1. after"))))
            .body();

    assertThat(body).isEqualTo("Before *none*\n\n- Item\n\nIntro\n\n### Title\n\n1\\. after");
  }

  @Test
  void whole_blocks_stand_apart_through_an_excerpt_that_includes_them() {
    var body = PAGES.convert(doc(paragraph(text("Before"), inlineInclude("nested")))).body();

    assertThat(body).isEqualTo("Before\n\n- Item");
  }

  @Test
  void whole_blocks_take_no_indentation_from_their_paragraph() {
    var indented = paragraph(inlineInclude("list"), text("after")).withMarks(indentation(1));

    var body = PAGES.convert(doc(indented)).body();

    assertThat(body).isEqualTo("- Item\n\n\u00a0\u00a0\u00a0\u00a0after");
  }

  @Test
  void whole_blocks_leave_the_heading_that_includes_them() {
    var toc = extension(MACRO_TYPE, "toc", macroParameters(Map.of()));

    assertThat(PAGES.convert(doc(heading(2, inlineInclude("word")))).body()).isEqualTo("## *none*");
    assertThat(PAGES.convert(doc(heading(2, inlineInclude("section")))).body())
        .isEqualTo("Intro\n\n### Title");
    assertThat(PAGES.convert(doc(heading(2, text("Notes"), inlineInclude("list")))).body())
        .isEqualTo("## Notes\n\n- Item");
    // The target of a link to the heading stays.
    assertThat(PAGES.convert(doc(toc, heading(2, inlineInclude("list")))).body())
        .endsWith("(#excerpt-include-list)\n\n<a id=\"excerpt-include-list\"></a>\n\n- Item");
  }

  @Test
  void a_cyclic_excerpt_expands_once_and_falls_back_to_placeholder() {
    var requested = new ArrayList<String>();
    var converter =
        resolving(
            request -> {
              requested.add(request.reference().page());
              return excerpt(include("Self"));
            });

    var result = converter.convert(BLOCK_EXCERPT_INCLUDE);

    assertThat(result.isSuccess()).isTrue();
    assertThat(result.body()).isEqualTo("\\[Excerpt include: Self\\]");
    assertThat(result.unresolved()).hasSize(1);
    // The outer page and "Self" are each resolved once; the cycle is cut before a third lookup.
    assertThat(requested).containsExactly("Shared Notices", "Self");
  }

  @Test
  void excerpts_that_include_each_other_expand_a_bounded_number_of_times() {
    // Without a bound, eight pages expand in every order: more than 100,000 times.
    var includes =
        IntStream.range(0, 8).mapToObj(page -> include("Page " + page)).toArray(AdfBlock[]::new);
    var converter = resolving(request -> excerpt(includes));

    var result = converter.convert(new AdfDocument(1, List.of(includes)));

    assertThat(result.isSuccess()).isTrue();
    assertThat(result.unresolved()).hasSizeBetween(1, 10_000);
  }

  @Test
  void any_number_of_includes_expand_when_they_do_not_nest() {
    var includes = Collections.<AdfBlock>nCopies(1_500, include("Shared"));
    var calls = new AtomicInteger();
    var converter =
        resolving(
            request -> {
              calls.incrementAndGet();
              return excerpt(paragraph("Notice"));
            });

    var result = converter.convert(new AdfDocument(1, includes));

    assertThat(result.unresolved()).isEmpty();
    assertThat(result.body().lines().filter("Notice"::equals)).hasSize(1_500);
    assertThat(calls).hasValue(1);
  }

  @Test
  void content_from_another_page_is_reported_at_the_macro_that_includes_it() {
    var linked = link("https://x.example/wiki/spaces/S/pages/12345/Spec");
    var excerpt =
        excerpt(
            paragraph(text("red", textColor("#ff0000")), text("spec", linked)),
            mediaSingle(media("file-1", "c")));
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
