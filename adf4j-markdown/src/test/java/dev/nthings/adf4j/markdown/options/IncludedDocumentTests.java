package dev.nthings.adf4j.markdown.options;

import static dev.nthings.adf4j.markdown.testing.AdfSnippets.atom;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.doc;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.heading;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.link;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.macro;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.mark;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.node;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.paragraph;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.quote;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.text;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.toc;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.ExtensionRenderer;
import dev.nthings.adf4j.markdown.MarkdownResult;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.options.PageLink;
import dev.nthings.adf4j.result.Diagnostic;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/// `ExtensionContext.renderDocument`, through an `include` macro that shows another page.
class IncludedDocumentTests {

  private static final String BUILT_IN =
      "\\[Extension: com.atlassian.confluence.macro.core/include\\]";

  private final Map<String, String> pages = new HashMap<>();
  private final Map<String, DocumentContext> contexts = new HashMap<>();

  private static String include(String page) {
    return macro("extension", "include", "{\"\":{\"value\":" + quote(page) + "}}");
  }

  private ExtensionRenderer includes() {
    return (extension, context) ->
        "include".equals(extension.extensionKey())
            ? context.renderDocument(
                page(extension.macroParams().get("")),
                contexts.getOrDefault(extension.macroParams().get(""), DocumentContext.empty()))
            : null;
  }

  private AdfDocument page(String title) {
    return AdfJson.parse(pages.get(title)).requireDocument();
  }

  private MarkdownResult convert(String adf) {
    return AdfToMarkdown.builder()
        .resolvers(r -> r.extensions(includes()))
        .build()
        .convert(adf, DocumentContext.empty().withId("outer"));
  }

  @Test
  void a_page_renders_in_place_of_the_macro_without_its_title() {
    pages.put("Notice", doc(heading(2, text("Hours")), paragraph(text("Closed *today*"))));
    contexts.put("Notice", DocumentContext.empty().withTitle("Notice"));

    var result =
        convert(doc(paragraph(text("Before")), include("Notice"), paragraph(text("After"))));

    assertThat(result.body()).isEqualTo("Before\n\n## Hours\n\nClosed \\*today\\*\n\nAfter");
    assertThat(result.diagnostics()).isEmpty();
    assertThat(result.metadata().headings()).isEmpty();
  }

  @Test
  void its_table_of_contents_and_its_links_lead_to_its_own_headings() {
    pages.put(
        "Release Notes",
        doc(
            toc(),
            heading(2, text("Known Issues")),
            paragraph(text("See", link("#ReleaseNotes-KnownIssues")))));
    contexts.put("Release Notes", DocumentContext.empty().withTitle("Release Notes"));

    // The outer page has the same heading, so the included one needs another id.
    var result = convert(doc(heading(1, text("Known Issues")), include("Release Notes")));

    assertThat(result.body())
        .isEqualTo(
            """
            # Known Issues

            - [Known Issues](#known-issues-1)

            <a id="known-issues-1"></a>
            ## Known Issues

            [See](#known-issues-1)""");
  }

  @Test
  void a_heading_that_the_outer_page_repeats_gets_its_anchor_without_a_table_of_contents() {
    pages.put(
        "Part",
        doc(
            paragraph(text("See", link("#Scope"))),
            heading(2, text("Scope")),
            heading(2, text("Dates"))));

    assertThat(convert(doc(include("Part"), heading(1, text("Scope")))).body())
        .isEqualTo(
            """
            [See](#scope-1)

            <a id="scope-1"></a>
            ## Scope

            ## Dates

            # Scope""");
  }

  @Test
  void a_page_included_twice_gets_different_anchors() {
    pages.put("Part", doc(toc(), heading(2, text("Scope"))));

    var body = convert(doc(include("Part"), include("Part"))).body();

    assertThat(body)
        .containsOnlyOnce("<a id=\"scope\"></a>")
        .containsOnlyOnce("<a id=\"scope-1\"></a>")
        .contains("(#scope)", "(#scope-1)");
  }

  @Test
  void its_own_attachments_name_its_files() {
    var file = "{\"id\":\"f1\",\"type\":\"file\",\"collection\":\"c\"}";
    pages.put("Diagram", doc(node("mediaSingle", "{}", atom("media", file))));
    contexts.put(
        "Diagram",
        DocumentContext.of(
            "Diagram",
            List.of(
                AttachmentEntry.of("f1")
                    .withTitle("flow.png")
                    .withMediaType("image/png")
                    .withDownloadUrl("https://x.test/flow"))));

    assertThat(convert(doc(include("Diagram"))).body())
        .isEqualTo("![flow.png](https://x.test/flow)");
  }

  @Test
  void callbacks_get_the_document_being_converted_and_the_place_of_the_outermost_macro() {
    pages.put("Outer part", doc(paragraph(text("x")), include("Inner part")));
    pages.put(
        "Inner part",
        doc(paragraph(text("Plan", link("https://x.atlassian.net/wiki/spaces/S/pages/9")))));
    contexts.put("Outer part", DocumentContext.empty().withId("outer part"));
    var seen = new ArrayList<String>();
    var converter =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.pageLinks(
                            request -> {
                              seen.add(request.document().id() + request.path());
                              return PageLink.of("9.md");
                            })
                        .extensions(
                            (_, context) -> {
                              seen.add(context.document().id() + context.path());
                              return null;
                            },
                            includes()))
            .build();

    var result =
        converter.convert(
            doc(paragraph(), include("Outer part")), DocumentContext.empty().withId("page"));

    assertThat(result.body()).isEqualTo("x\n\n[Plan](9.md)");
    assertThat(seen).hasSize(3).containsOnly("page/content/1");
  }

  @Test
  void what_it_loses_is_reported_at_the_macro() {
    pages.put(
        "Lossy",
        doc(
            paragraph(text("red", mark("textColor", "{\"color\":\"#ff0000\"}"))),
            "{\"type\":\"mystery\"}",
            macro("extension", "children", "{}")));

    var result = convert(doc(paragraph(), include("Lossy")));

    assertThat(result.diagnostics())
        .extracting(Diagnostic::code)
        .containsExactly(
            Diagnostic.Code.VISUAL_MARK_OMITTED,
            Diagnostic.Code.UNKNOWN_NODE_PLACEHOLDER,
            Diagnostic.Code.PAGE_TREE_UNRESOLVED);
    assertThat(result.diagnostics())
        .allSatisfy(diagnostic -> assertThat(diagnostic.path()).isEqualTo("/content/1"));
    assertThat(result.unresolved())
        .singleElement()
        .satisfies(missing -> assertThat(missing.path()).isEqualTo("/content/1"));
  }

  @Test
  void pages_that_include_each_other_stop_at_the_built_in_output() {
    pages.put("A", doc(paragraph(text("a")), include("B")));
    pages.put("B", doc(paragraph(text("b")), include("A")));

    var fromOutside = convert(doc(include("A")));
    var fromItself = convert(pages.get("A"));

    assertThat(fromOutside.body()).isEqualTo("a\n\nb\n\n" + BUILT_IN);
    assertThat(fromItself.body()).isEqualTo("a\n\nb\n\n" + BUILT_IN);
    assertThat(fromItself.diagnostics())
        .extracting(Diagnostic::code)
        .containsExactly(Diagnostic.Code.CALLBACK_FAILED, Diagnostic.Code.UNSUPPORTED_MACRO);
  }

  @Test
  void nesting_has_a_limit() {
    for (var level = 0; level < 20; level++) {
      pages.put("P" + level, doc(paragraph(text("p" + level)), include("P" + (level + 1))));
    }

    var body = convert(doc(include("P0"))).body();

    assertThat(body)
        .startsWith("p0\n\np1\n\n")
        .contains("p7")
        .doesNotContain("p8")
        .endsWith(BUILT_IN);
  }
}
