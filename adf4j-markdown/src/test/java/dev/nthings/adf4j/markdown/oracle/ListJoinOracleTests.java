package dev.nthings.adf4j.markdown.oracle;

import static dev.nthings.adf4j.markdown.testing.AdfSnippets.atom;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.bullets;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.doc;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.heading;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.mark;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.markedParagraph;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.node;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.paragraph;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.text;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.toc;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.ConversionOptions;
import dev.nthings.adf4j.markdown.testing.AdfSnippets;
import java.util.List;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;

/// Block marks on a list item's first paragraph, and the separator between adjacent lists, follow
/// the rendered join. AST sibling structure does not decide them.
class ListJoinOracleTests {

  private static final String SEPARATOR = "<!-- -->";
  private static final String CENTER = mark("alignment", "{\"align\":\"center\"}");
  private static final String INDENT = mark("indentation", "{\"level\":1}");
  private static final String NBSP_RUN = "\u00a0\u00a0\u00a0\u00a0";

  private static final AdfToMarkdown CONVERTER = AdfToMarkdown.create();
  private static final AdfToMarkdown VISUAL =
      AdfToMarkdown.with(ConversionOptions.defaults().withHtmlVisualMarks(true));

  private static Document parsed(String markdown) {
    return Jsoup.parse(CommonMarkTestSupport.toHtml(markdown));
  }

  private static String item(String... blocks) {
    return node("listItem", "{}", blocks);
  }

  private static String bulletList(String... items) {
    return node("bulletList", "{}", items);
  }

  private static String orderedList(int order, String... items) {
    return node("orderedList", "{\"order\":" + order + "}", items);
  }

  private static String numbers(String... values) {
    return orderedList(
        1,
        List.of(values).stream().map(value -> item(paragraph(text(value)))).toArray(String[]::new));
  }

  private static String excerpt(String... blocks) {
    return AdfSnippets.macro("bodiedExtension", "excerpt", "{}", blocks);
  }

  private static String columns(String... columnContents) {
    var columns =
        List.of(columnContents).stream()
            .map(content -> node("layoutColumn", "{\"width\":50}", content))
            .toArray(String[]::new);
    return node("layoutSection", "{}", columns);
  }

  @Test
  void the_first_paragraph_of_an_item_keeps_its_alignment_like_the_second() {
    var first = markedParagraph(CENTER, text("one"));
    var second = markedParagraph(CENTER, text("two"));

    var markdown = VISUAL.convert(doc(bulletList(item(first, second)))).body();

    assertThat(markdown)
        .isEqualTo(
            """
            - <div align="center">

              one

              </div>

              <div align="center">

              two

              </div>""");
    assertThat(parsed(markdown).select("li p").eachText()).containsExactly("one", "two");
  }

  @Test
  void the_first_paragraph_of_an_item_keeps_its_indentation() {
    var markdown =
        CONVERTER
            .convert(
                doc(
                    bulletList(
                        item(
                            markedParagraph(INDENT, text("one")),
                            markedParagraph(INDENT, text("two"))))))
            .body();

    assertThat(markdown).isEqualTo("- " + NBSP_RUN + "one\n\n  " + NBSP_RUN + "two");
  }

  @Test
  void the_first_paragraph_of_a_task_item_keeps_its_block_marks_after_the_checkbox() {
    var task =
        node(
            "taskList",
            "{}",
            node("blockTaskItem", "{\"state\":\"TODO\"}", markedParagraph(INDENT, text("- one"))));

    assertThat(CONVERTER.convert(doc(task)).body()).isEqualTo("- [ ] " + NBSP_RUN + "- one");
  }

  @Test
  void a_list_item_first_paragraph_still_neutralizes_leading_markers() {
    assertThat(CONVERTER.convert(doc(bulletList(item(paragraph(text("# no")))))).body())
        .isEqualTo("- \\# no");
  }

  @Test
  void no_separator_follows_an_empty_first_list() {
    var markdown = CONVERTER.convert(doc(bulletList(item(bulletList(), bullets("a"))))).body();

    assertThat(markdown).isEqualTo("-\n  - a");
    assertThat(parsed(markdown).select("ul ul li").eachText()).containsExactly("a");
  }

  @Test
  void a_separator_still_follows_a_first_list_that_rendered() {
    var markdown = CONVERTER.convert(doc(bulletList(item(bullets("a"), bullets("b"))))).body();

    assertThat(markdown).isEqualTo("-\n  - a\n\n  " + SEPARATOR + "\n\n  - b");
    assertThat(parsed(markdown).select("li > ul")).hasSize(2);
  }

  @Test
  void a_paragraph_after_an_empty_first_block_stays_in_its_item() {
    var markdown =
        CONVERTER
            .convert(doc(bulletList(item(paragraph(), paragraph(text("kept"))))))
            .requireSuccess()
            .body();

    assertThat(parsed(markdown).select("li").eachText()).containsExactly("kept");
    assertThat(parsed(markdown).select("body > p")).isEmpty();
  }

  @Test
  void lists_across_layout_columns_stay_separate() {
    var markdown = CONVERTER.convert(doc(columns(bullets("a"), bullets("b")))).body();

    assertThat(markdown).isEqualTo("- a\n\n" + SEPARATOR + "\n\n- b");
    assertThat(parsed(markdown).select("ul")).hasSize(2);
  }

  @Test
  void ordered_lists_across_layout_columns_stay_separate() {
    var markdown = CONVERTER.convert(doc(columns(numbers("a"), numbers("b")))).body();

    assertThat(parsed(markdown).select("ol")).hasSize(2);
  }

  @Test
  void a_bodied_excerpt_opening_with_a_list_stays_separate_from_the_list_before_it() {
    var markdown =
        CONVERTER.convert(doc(bullets("a"), excerpt(bullets("b"), paragraph(text("c"))))).body();

    assertThat(markdown).isEqualTo("- a\n\n" + SEPARATOR + "\n\n- b\n\nc");
    assertThat(parsed(markdown).select("ul")).hasSize(2);
  }

  @Test
  void a_bodied_excerpt_closing_with_a_list_stays_separate_from_the_list_after_it() {
    var markdown =
        CONVERTER.convert(doc(excerpt(paragraph(text("c")), bullets("a")), bullets("b"))).body();

    assertThat(parsed(markdown).select("ul")).hasSize(2);
  }

  @Test
  void a_layout_closing_with_a_list_stays_separate_from_the_list_after_it() {
    var markdown =
        CONVERTER.convert(doc(columns(paragraph(text("p")), bullets("a")), bullets("b"))).body();

    assertThat(parsed(markdown).select("ul")).hasSize(2);
  }

  @Test
  void a_transparent_join_inside_a_list_item_stays_separate() {
    var markdown =
        CONVERTER
            .convert(
                doc(bulletList(item(paragraph(text("p")), bullets("a"), excerpt(bullets("b"))))))
            .body();

    assertThat(parsed(markdown).select("li > ul")).hasSize(2);
  }

  @Test
  void an_empty_column_between_two_lists_does_not_hide_the_join() {
    var section = columns(bullets("a"), paragraph(), bullets("b"));

    assertThat(parsed(CONVERTER.convert(doc(section)).body()).select("ul")).hasSize(2);
  }

  @Test
  void a_nested_list_ending_a_block_is_not_a_trailing_list_of_another_kind() {
    var nested = bulletList(item(paragraph(text("a")), numbers("n")));

    var markdown = CONVERTER.convert(doc(nested, numbers("b"))).requireSuccess().body();

    assertThat(markdown).doesNotContain(SEPARATOR);
    assertThat(parsed(markdown).select("body > ol li").eachText()).containsExactly("b");
  }

  @Test
  void lists_of_different_kinds_and_non_lists_need_no_separator() {
    assertThat(CONVERTER.convert(doc(columns(bullets("a"), numbers("b")))).requireSuccess().body())
        .doesNotContain(SEPARATOR);
    assertThat(
            CONVERTER
                .convert(doc(columns(bullets("a"), paragraph(text("- b")))))
                .requireSuccess()
                .body())
        .doesNotContain(SEPARATOR);
    assertThat(
            CONVERTER
                .convert(doc(columns(paragraph(text("1. a")), numbers("b"))))
                .requireSuccess()
                .body())
        .doesNotContain(SEPARATOR);
    assertThat(
            CONVERTER
                .convert(doc(bullets("a"), atom("rule", "{}"), bullets("b")))
                .requireSuccess()
                .body())
        .doesNotContain(SEPARATOR);
    assertThat(
            CONVERTER
                .convert(doc(node("blockquote", "{}", bullets("a")), bullets("b")))
                .requireSuccess()
                .body())
        .doesNotContain(SEPARATOR);
  }

  @Test
  void code_that_looks_like_a_list_is_not_a_list() {
    var code = node("codeBlock", "{}", text("- a"));

    assertThat(CONVERTER.convert(doc(code, bullets("b"))).requireSuccess().body())
        .doesNotContain(SEPARATOR);
  }

  @Test
  void a_macro_list_is_kept_apart_from_a_list_after_it() {
    var markdown = CONVERTER.convert(doc(heading(2, text("H")), toc(), bullets("b"))).body();

    assertThat(markdown).contains("- [H](#h)\n\n" + SEPARATOR + "\n\n- b");
  }
}
