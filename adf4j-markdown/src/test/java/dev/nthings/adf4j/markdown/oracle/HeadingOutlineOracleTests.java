package dev.nthings.adf4j.markdown.oracle;

import static dev.nthings.adf4j.markdown.testing.AdfSnippets.anchor;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.atom;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.doc;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.heading;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.link;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.macro;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.paragraph;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.text;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.toc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import dev.nthings.adf4j.ast.Adf;
import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.ast.Attributes;
import dev.nthings.adf4j.ast.BulletList;
import dev.nthings.adf4j.ast.Extension;
import dev.nthings.adf4j.ast.ListItem;
import dev.nthings.adf4j.ast.PanelType;
import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.metadata.ExcerptDefinition;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/// Every rendered heading is in the outline, and every anchor is unique, in both the Markdown
/// body and the metadata outline.
class HeadingOutlineOracleTests {

  private static final AdfToMarkdown CONVERTER = AdfToMarkdown.create();

  private static List<String> anchorIds(String markdown) {
    return CommonMarkTestSupport.parsed(markdown).select("a[id]").eachAttr("id");
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "mention  | {\"id\":\"abc\"}                  | ## @abc              | @abc",
        "mention  | {\"localId\":\"loc\"}             | ## @loc              | @loc",
        "mention  | {}                                | ## @unknown          | @unknown",
        "mention  | {\"text\":\"@Bob\"}               | ## @Bob              | @Bob",
        "status   | {}                                | ## \\[status\\]      | [status]",
        "status   | {\"text\":\" \"}                  | ## \\[status\\]      | [status]",
        "status   | {\"text\":\"DONE\"}               | ## \\[DONE\\]        | [DONE]",
        "emoji    | {\"shortName\":\":smile:\"}       | ## :smile:           | :smile:",
        "emoji    | {\"text\":\"X\",\"shortName\":\":s:\"} | ## X             | X",
      })
  void a_textless_inline_renders_and_lists_the_same_label(
      String type, String attrs, String expectedLine, String expectedText) {
    var result = CONVERTER.convert(doc(heading(2, atom(type, attrs))));

    assertThat(result.body()).isEqualTo(expectedLine);
    assertThat(result.metadata().headings()).extracting("text").containsExactly(expectedText);
  }

  @Test
  void an_inline_extension_heading_is_in_the_outline_with_its_fallback_text() {
    var extension =
        atom(
            "inlineExtension",
            "{\"extensionType\":\"x\",\"extensionKey\":\"y\",\"text\":\"Fallback\"}");

    var result = CONVERTER.convert(doc(heading(2, extension)));

    assertThat(result.body()).isEqualTo("## Fallback");
    assertThat(result.metadata().headings()).extracting("text").containsExactly("Fallback");
  }

  @Test
  void a_placeholder_inline_extension_heading_is_in_the_outline_with_its_label() {
    var extension = atom("inlineExtension", "{\"extensionType\":\"x\",\"extensionKey\":\"y\"}");

    var result = CONVERTER.convert(doc(heading(2, extension)));

    assertThat(result.body()).isEqualTo("## \\[Extension: x/y\\]");
    assertThat(result.metadata().headings()).extracting("text").containsExactly("[Extension: x/y]");
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "viewpdf         | {\"name\":\"a.pdf\"}       | ## \\[PDF: a.pdf\\]        | PDF: a.pdf",
        "iframe          | {\"src\":\"https://e.com\"} | ## [Embedded content](https://e.com) | Embedded content",
        "excerpt-include | {\"\":\"P\",\"name\":\"N\"} | ## \\[Excerpt include: P / N\\] | [Excerpt include: P / N]",
        "chart           | {\"title\":\"Visits\"}     | ## \\[Chart: Visits\\]     | [Chart: Visits]",
      })
  void a_macro_heading_is_in_the_outline_with_the_label_it_shows(
      String key, String params, String expectedLine, String expectedText) {
    var result = CONVERTER.convert(doc(heading(2, macro("inlineExtension", key, params))));

    assertThat(result.body()).isEqualTo(expectedLine);
    assertThat(result.metadata().headings()).extracting("text").containsExactly(expectedText);
  }

  @Test
  void an_image_macro_in_a_heading_stays_apart_from_the_text_as_in_the_outline() {
    var image =
        atom(
            "inlineExtension",
            "{\"extensionType\":\"com.atlassian.confluence.migration\","
                + "\"extensionKey\":\"inline-media-image\","
                + "\"parameters\":{\"id\":\"f\",\"alt\":\"Logo\"}}");

    var result = CONVERTER.convert(doc(heading(2, image, text("Title"))));

    assertThat(result.body()).isEqualTo("## ![Logo](media:f) Title");
    assertThat(result.metadata().headings()).extracting("text").containsExactly("Logo Title");
  }

  @Test
  void a_media_image_macro_heading_is_in_the_outline_with_its_alt() {
    var image =
        atom(
            "inlineExtension",
            "{\"extensionType\":\"com.atlassian.confluence.migration\","
                + "\"extensionKey\":\"inline-media-image\","
                + "\"parameters\":{\"id\":\"f\",\"alt\":\"Logo\"}}");

    assertThat(CONVERTER.convert(doc(heading(2, image))).metadata().headings())
        .extracting("text")
        .containsExactly("Logo");
  }

  @Test
  void a_textless_card_heading_is_in_the_outline_with_its_label() {
    var result = CONVERTER.convert(doc(heading(2, atom("inlineCard", "{}"))));

    assertThat(result.body()).isEqualTo("## \\[Inline card\\]");
    assertThat(result.metadata().headings()).extracting("text").containsExactly("[Inline card]");
  }

  @Test
  void an_unknown_inline_heading_follows_the_unknown_node_policy_in_the_outline() {
    var document = doc(heading(2, atom("futureInline", "{}")));

    var placeholder = CONVERTER.convert(document);
    assertThat(placeholder.body()).isEqualTo("## \\[Unsupported inline: futureInline\\]");
    assertThat(placeholder.metadata().headings())
        .extracting("text")
        .containsExactly("[Unsupported inline: futureInline]");

    var raw =
        AdfToMarkdown.builder()
            .unknownNodes(UnknownNodePolicy.PRESERVE_RAW)
            .build()
            .convert(document);
    assertThat(raw.metadata().headings()).hasSize(1);

    var skip =
        AdfToMarkdown.builder().unknownNodes(UnknownNodePolicy.SKIP).build().convert(document);
    assertThat(skip.body()).isEmpty();
    assertThat(skip.metadata().headings()).isEmpty();
  }

  @Test
  void a_link_over_blank_text_adds_nothing_to_the_outline() {
    var result =
        CONVERTER.convert(
            doc(
                heading(2, text("a"), text(" ", link("https://e.com")), text("b")),
                heading(2, text(" ", link("https://e.com")))));

    assertThat(result.body()).isEqualTo("## a[ ](https://e.com)b\n\n## [ ](https://e.com)");
    assertThat(result.metadata().headings()).extracting("text").containsExactly("a b");
  }

  @Test
  void a_textless_status_heading_keeps_its_explicit_anchor() {
    var result = CONVERTER.convert(doc(heading(2, anchor("here"), atom("status", "{}"))));

    assertThat(result.body()).isEqualTo("<a id=\"here\"></a>\n## \\[status\\]");
    assertThat(result.metadata().headings())
        .extracting("text", "anchor")
        .containsExactly(tuple("[status]", "here"));
  }

  @Test
  void a_custom_rendered_heading_keeps_its_explicit_anchor_and_a_toc_entry() {
    var converter =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.extensions(
                        (extension, _) -> "y".equals(extension.extensionKey()) ? "Custom" : null))
            .build();
    var extension = atom("inlineExtension", "{\"extensionType\":\"x\",\"extensionKey\":\"y\"}");

    var result = converter.convert(doc(toc(), heading(2, anchor("here"), extension)));

    assertThat(result.body()).endsWith("<a id=\"here\"></a>\n## Custom");
    assertThat(result.metadata().headings()).extracting("anchor").containsExactly("here");
  }

  @Test
  void a_line_break_in_heading_text_is_a_space_in_the_outline_and_its_slug() {
    var result = CONVERTER.convert(doc(toc(), heading(2, text("one\ntwo"))));

    assertThat(result.metadata().headings())
        .extracting("text", "anchor")
        .containsExactly(tuple("one two", "one-two"));
    assertThat(result.body()).startsWith("- [one two](#one-two)\n");
  }

  @Test
  void an_explicit_anchor_wins_a_slug_collision_even_when_declared_later() {
    var result =
        CONVERTER.convert(
            doc(toc(), heading(2, text("Foo")), heading(2, anchor("foo"), text("Other"))));

    assertThat(anchorIds(result.body())).containsExactly("foo-1", "foo");
    assertThat(result.metadata().headings())
        .extracting("text", "anchor")
        .containsExactly(tuple("Foo", "foo-1"), tuple("Other", "foo"));
    assertThat(result.body()).startsWith("- [Foo](#foo-1)\n- [Other](#foo)\n");
  }

  @Test
  void an_explicit_anchor_is_also_reserved_when_declared_first() {
    var result =
        CONVERTER.convert(
            doc(toc(), heading(2, anchor("foo"), text("Other")), heading(2, text("Foo"))));

    assertThat(anchorIds(result.body())).containsExactly("foo", "foo-1");
  }

  @Test
  void a_generated_suffix_steps_over_an_explicit_anchor() {
    var result =
        CONVERTER.convert(
            doc(
                toc(),
                heading(2, anchor("foo-1"), text("Other")),
                heading(2, text("Foo")),
                heading(2, text("Foo"))));

    assertThat(anchorIds(result.body())).containsExactly("foo-1", "foo", "foo-2");
  }

  @Test
  void a_generated_suffix_steps_over_a_slug_generated_from_other_text() {
    var result =
        CONVERTER.convert(
            doc(
                toc(),
                heading(2, text("Foo 1")),
                heading(2, text("Foo")),
                heading(2, text("Foo"))));

    assertThat(anchorIds(result.body())).containsExactly("foo-1", "foo", "foo-2");
  }

  @Test
  void an_anchor_outside_any_heading_is_reserved_too() {
    var result = CONVERTER.convert(doc(toc(), paragraph(anchor("foo")), heading(2, text("Foo"))));

    assertThat(anchorIds(result.body())).containsExactly("foo", "foo-1");
  }

  @Test
  void an_anchor_on_a_heading_that_renders_blank_is_reserved_too() {
    var result = CONVERTER.convert(doc(toc(), heading(2, anchor("foo")), heading(2, text("Foo"))));

    assertThat(anchorIds(result.body())).containsExactly("foo", "foo-1");
  }

  @Test
  void a_heading_node_reused_at_two_source_positions_gets_distinct_anchors() {
    var shared = Adf.heading(2, "Shared");
    var document = new AdfDocument(1, List.of(tocMacro(), shared, shared));

    var result = CONVERTER.convert(document);

    assertThat(anchorIds(result.body())).containsExactly("shared", "shared-1");
    assertThat(result.metadata().headings())
        .extracting("text", "anchor")
        .containsExactly(tuple("Shared", "shared"), tuple("Shared", "shared-1"));
    assertThat(result.body()).startsWith("- [Shared](#shared)\n- [Shared](#shared-1)\n");
  }

  @Test
  void a_heading_node_reused_inside_a_nested_container_keeps_each_occurrence_anchor() {
    var shared = Adf.heading(2, "Shared");
    var document =
        new AdfDocument(
            1,
            List.of(tocMacro(), Adf.panel(PanelType.INFO, Adf.paragraph("intro"), shared), shared));

    var result = CONVERTER.convert(document);

    assertThat(anchorIds(result.body())).containsExactly("shared", "shared-1");
    assertThat(result.metadata().headings())
        .extracting("text", "anchor")
        .containsExactly(tuple("Shared", "shared"), tuple("Shared", "shared-1"));
  }

  @Test
  void headings_after_filtered_children_keep_their_source_occurrence_anchors() {
    var shared = Adf.heading(2, "Shared");
    var item = new ListItem(Attributes.empty(), List.of(shared), List.of());
    var list =
        new BulletList(
            Attributes.empty(), List.of(Adf.paragraph("ignored stray child"), item), List.of());
    var result = CONVERTER.convert(new AdfDocument(1, List.of(tocMacro(), list, shared)));

    assertThat(result.body()).doesNotContain("ignored stray child");
    assertThat(anchorIds(result.body())).containsExactly("shared", "shared-1");
    assertThat(result.metadata().headings())
        .extracting("text", "anchor")
        .containsExactly(tuple("Shared", "shared"), tuple("Shared", "shared-1"));
  }

  @Test
  void a_toc_nests_a_heading_under_the_one_before_it_whatever_levels_they_skip() {
    var body =
        CONVERTER
            .convert(
                doc(
                    toc(),
                    heading(3, text("Preface")),
                    heading(1, text("One")),
                    heading(5, text("Deep")),
                    heading(6, text("Deeper")),
                    heading(4, text("Back")),
                    heading(1, text("Two"))))
            .body();

    assertThat(body)
        .startsWith(
            """
            - [Preface](#preface)
            - [One](#one)
              - [Deep](#deep)
                - [Deeper](#deeper)
              - [Back](#back)
            - [Two](#two)

            """);
    var toc = CommonMarkTestSupport.parsed(body).selectFirst("ul");
    assertThat(toc.select("li > a").eachText())
        .containsExactly("Preface", "One", "Deep", "Deeper", "Back", "Two");
    assertThat(toc.select("ul ul ul a").eachText()).containsExactly("Deeper");
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "#Known-issues-%26-fixes            | #known-issues--fixes",
        "#known-issues--fixes               | #known-issues--fixes",
        "#ReleaseNotes2.9-KnownIssues&Fixes | #known-issues--fixes",
        "#ReleaseNotes2.9-demo              | #demo server",
        "#ReleaseNotes2%2E9-demo            | #demo server",
        "#demo server                       | #demo server",
        "#demo%20server                     | #demo%20server",
        "#Elsewhere-KnownIssues&Fixes       | #Elsewhere-KnownIssues&Fixes",
        "#100%                              | #100%",
        "#                                  | #",
      })
  void a_link_within_the_page_goes_to_the_section_that_confluence_means(
      String href, String expected) {
    var legacyAnchor =
        macro(
            "inlineExtension",
            "anchor",
            "{\"\":{\"value\":\"demo server\"},"
                + "\"legacyAnchorId\":{\"value\":\"ReleaseNotes2.9-demo\"}}");
    var document =
        doc(
            paragraph(text("go", link(href))),
            paragraph(legacyAnchor),
            heading(2, text("Known issues & fixes")));

    var result =
        CONVERTER.convert(document, DocumentContext.empty().withTitle("Release Notes 2.9"));

    assertThat(CommonMarkTestSupport.parsed(result.body()).select("a[href]").attr("href"))
        .isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource({
    "#11-Scope, #11-scope",
    "#1.1-Scope, #11-scope-1",
    "#Guide-11Scope, #11-scope",
    "#Guide-1.1Scope, #11-scope-1",
  })
  void a_link_tells_headings_with_the_same_letters_and_digits_apart(String href, String expected) {
    var document =
        doc(
            paragraph(text("go", link(href))),
            heading(2, text("11 Scope")),
            heading(2, text("1.1 Scope")));

    var result = CONVERTER.convert(document, DocumentContext.empty().withTitle("Guide"));

    assertThat(result.body()).contains("[go](" + expected + ")\n");
  }

  // `AB` has the same letters.
  @ParameterizedTest
  @ValueSource(strings = {"#a-b", "#a%2Db", "#a%2db"})
  void a_link_to_an_anchor_of_the_page_stays_as_it_is(String href) {
    var document =
        doc(
            paragraph(text("go", link(href))),
            heading(2, text("AB")),
            heading(2, text("A-B")),
            heading(2, text("C")));

    assertThat(CONVERTER.convert(document).body()).startsWith("[go](" + href + ")\n");
  }

  @Test
  void a_heading_from_another_page_has_no_generated_anchor() {
    var converter =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.excerpts(
                        request ->
                            new ExcerptDefinition(null, List.of(Adf.heading(2, "Included")))))
            .build();
    var include = macro("extension", "excerpt-include", "{\"\":{\"value\":\"Source\"}}");

    var result = converter.convert(doc(toc(), heading(2, text("Own")), include));

    assertThat(result.body()).endsWith("## Included");
    assertThat(anchorIds(result.body())).containsExactly("own");
  }

  private static Extension tocMacro() {
    return Adf.extension("com.atlassian.confluence.macro.core", "toc");
  }
}
