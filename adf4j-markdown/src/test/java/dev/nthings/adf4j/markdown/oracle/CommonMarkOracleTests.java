package dev.nthings.adf4j.markdown.oracle;

import static dev.nthings.adf4j.markdown.oracle.CommonMarkTestSupport.parsed;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.atom;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.doc;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.heading;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.link;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.mark;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.markedParagraph;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.node;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.paragraph;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.text;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.toc;
import static dev.nthings.adf4j.markdown.testing.TestResources.spec;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.markdown.AdfToMarkdown;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;

/// Each case parses the converter's Markdown with `commonmark` and checks the HTML tree. A stray
/// heading, a list escaping its paragraph, or a leaked HTML tag fails.
class CommonMarkOracleTests {

  private static final AdfToMarkdown CONVERTER = AdfToMarkdown.create();
  private static final AdfToMarkdown VISUAL_CONVERTER =
      AdfToMarkdown.builder().markdown(m -> m.htmlVisualMarks(true)).build();

  private static Document document(String adfJson) {
    return parsed(CONVERTER.convert(adfJson).body());
  }

  @Test
  void level_two_heading_parses_to_an_h2_with_matching_text() {
    var adf = doc(heading(2, text("Release Notes")));

    var document = document(adf);

    assertThat(document.select("h2")).hasSize(1);
    assertThat(document.selectFirst("h2").text()).isEqualTo("Release Notes");
    assertThat(document.select("h1")).isEmpty();
  }

  @Test
  void indented_paragraph_stays_a_paragraph_and_does_not_promote_to_a_code_block() {
    // The nbsp indent run is plain text: a deep indent must stay <p>, not an indented code block.
    var adf = spec("nodes/paragraph-indentation");

    var document = document(adf);

    assertThat(document.select("pre, code")).isEmpty();
    assertThat(document.select("p")).hasSize(1);
    assertThat(document.selectFirst("p").text()).endsWith("Indented twice.");
  }

  @Test
  void indented_heading_stays_a_heading() {
    // The nbsp run sits after the "# " marker, so the block is still parsed as an ATX heading.
    var adf = spec("nodes/heading-indentation");

    var document = document(adf);

    assertThat(document.select("h2")).hasSize(1);
    assertThat(document.selectFirst("h2").text()).endsWith("Indented heading");
  }

  @Test
  void paragraph_that_merely_starts_with_text_does_not_produce_a_stray_heading() {
    // "# notes" inside a paragraph's text must render as a paragraph, never an ATX heading.
    var adf = doc(paragraph(text("# notes are not a heading")));

    var document = document(adf);

    assertThat(document.select("h1, h2, h3, h4, h5, h6")).isEmpty();
    assertThat(document.select("p")).hasSize(1);
    assertThat(document.selectFirst("p").text()).isEqualTo("# notes are not a heading");
  }

  @Test
  void expand_title_with_inline_html_does_not_introduce_a_live_b_element() {
    var adf = spec("nodes/expand-title-escapes-html");

    var html = CommonMarkTestSupport.toHtml(CONVERTER.convert(adf).body());
    var document = Jsoup.parse(html);

    assertThat(document.select("summary b")).isEmpty();
    assertThat(html).contains("&lt;b&gt;").doesNotContain("<b>");
    assertThat(document.selectFirst("summary").text()).isEqualTo("A <b>B</b> & C");
  }

  @Test
  void single_text_node_with_embedded_markers_stays_one_paragraph() {
    var adf = spec("nodes/escape-text-node-embedded-newline");

    var document = document(adf);

    assertThat(document.select("p")).hasSize(1);
    assertThat(document.select("h1")).isEmpty();
    assertThat(document.select("ul")).isEmpty();
    assertThat(document.select("li")).isEmpty();
    var paragraphText = document.selectFirst("p").text();
    assertThat(paragraphText).contains("intro").contains("# heading").contains("- item");
  }

  @Test
  void link_on_whitespace_with_bracket_in_href_stays_a_real_anchor() {
    // A ']' in a whitespace-only link href must still yield a parseable anchor.
    var adf = spec("marks/link-blank-text-bracket-href");

    var document = document(adf);

    var anchor = document.selectFirst("a");
    assertThat(anchor).as("the link was not broken into literal text").isNotNull();
    assertThat(anchor.attr("href")).isEqualTo("https://e.com/x]y");
  }

  @Test
  void placeholder_with_link_and_emphasis_metacharacters_stays_inert_text() {
    var adf =
        doc(
            paragraph(
                text("Owner: "), atom("placeholder", "{\"text\":\"[label](http://evil) *x*\"}")));

    var document = document(adf);

    assertThat(document.select("a")).isEmpty();
    assertThat(document.select("em")).isEmpty();
    assertThat(document.selectFirst("p").text()).isEqualTo("Owner: [label](http://evil) *x*");
  }

  @Test
  void placeholder_as_first_inline_starting_with_hash_does_not_become_a_heading() {
    // A placeholder is a block's first inline; its "# ..." text must stay a paragraph.
    var adf = spec("inline/placeholder-leading-hash");

    var document = document(adf);

    assertThat(document.select("h1, h2, h3, h4, h5, h6")).isEmpty();
    assertThat(document.select("p")).hasSize(1);
    assertThat(document.selectFirst("p").text()).isEqualTo("# fill in the title");
  }

  @Test
  void mention_as_first_inline_starting_with_dash_does_not_become_a_list() {
    var adf = spec("inline/mention-leading-dash");

    var document = document(adf);

    assertThat(document.select("ul, ol, li")).isEmpty();
    assertThat(document.select("p")).hasSize(1);
    assertThat(document.selectFirst("p").text()).isEqualTo("- dash-led name");
  }

  @Test
  void non_numeric_date_as_first_inline_starting_with_gt_does_not_become_a_blockquote() {
    // Non-numeric date passes through verbatim; a leading ">" must not start a quote.
    var adf = spec("inline/date-leading-quote");

    var document = document(adf);

    assertThat(document.select("blockquote")).isEmpty();
    assertThat(document.select("p")).hasSize(1);
    assertThat(document.selectFirst("p").text()).isEqualTo("> see linked page");
  }

  @Test
  void status_then_placeholder_with_leading_paren_does_not_inject_a_link() {
    // "[Done]" (status) glued to "(see ref)" (placeholder) must not parse into an inline link.
    var adf = spec("inline/status-then-placeholder-paren");

    var document = document(adf);

    assertThat(document.select("a")).isEmpty();
    assertThat(document.selectFirst("p").text()).isEqualTo("[Done](see ref)");
  }

  @Test
  void gfm_table_with_header_row_parses_to_a_table_with_a_header_cell() {
    var adf = spec("nodes/table-with-header-row");

    var document = document(adf);

    assertThat(document.select("table")).hasSize(1);
    assertThat(document.select("th")).hasSize(2);
    assertThat(document.select("th").eachText()).containsExactly("Name", "Score");
    assertThat(document.select("td")).hasSize(2);
  }

  @Test
  void toc_referenced_heading_emits_an_anchor_that_matches_its_toc_link() {
    // Duplicate slugs ("dup", "dup-1"): each injected <a id> equals its toc link target, so the
    // link resolves without a consumer-side slugger.
    var adf = doc(toc(), heading(1, text("Dup")), heading(1, text("Dup")));

    var document = document(adf);

    var tocTargets = document.select("ul a").eachAttr("href");
    assertThat(tocTargets).containsExactly("#dup", "#dup-1");
    for (var target : tocTargets) {
      assertThat(document.select("a[id=" + target.substring(1) + "]"))
          .as("injected anchor for %s", target)
          .hasSize(1);
    }
  }

  @Test
  void header_column_table_keeps_the_header_cells_in_the_left_column_of_both_rows() {
    // A header column (first cell of each row is tableHeader) stays raw HTML: <th> remains in the
    // left column and does not become a GFM header row.
    var adf = spec("nodes/table-header-column-html-fallback");

    var document = document(adf);

    assertThat(document.select("table")).hasSize(1);
    assertThat(document.select("th").eachText()).containsExactly("R1H", "R2H");
    for (var row : document.select("tr")) {
      assertThat(row.child(0).tagName()).as("first cell of each row is the header").isEqualTo("th");
      assertThat(row.child(1).tagName()).as("second cell of each row is data").isEqualTo("td");
    }
  }

  @Test
  void header_row_that_is_not_first_keeps_its_cells_as_th_outside_the_first_row() {
    // A header row in second position must stay <th> and must not move to the first row.
    var adf = spec("nodes/table-header-row-not-first");

    var document = document(adf);

    assertThat(document.select("table")).hasSize(1);
    assertThat(document.select("th").eachText()).containsExactly("H1", "H2");
    var firstRow = document.selectFirst("tr");
    assertThat(firstRow.select("th")).as("the header cells are not in the first row").isEmpty();
    assertThat(firstRow.select("td").eachText()).containsExactly("d1", "d2");
  }

  @Test
  void panel_with_nested_list_keeps_its_structure() {
    var adf = spec("nodes/list-nested-in-panel");

    var markdown = CONVERTER.convert(adf).body();
    var document = parsed(markdown);

    assertThat(markdown).contains("> [!NOTE]").contains("> - Alpha").contains("> - Beta");
    assertThat(document.select("div.markdown-alert")).hasSize(1);
    assertThat(document.select("div.markdown-alert li").eachText())
        .containsExactly("Alpha", "Beta");
  }

  @Test
  void task_list_keeps_its_structure() {
    var adf = spec("nodes/task-list-nested");

    var markdown = CONVERTER.convert(adf).body();
    var document = parsed(markdown);

    assertThat(markdown).contains("- [x] Parent").contains("  - [ ] Child");
    assertThat(document.select("li").eachText()).containsExactly("Parent Child", "Child");
    assertThat(document.select("input[type=checkbox]")).hasSize(2);
    assertThat(document.select("input[checked]")).hasSize(1);
  }

  @Test
  void html_table_fallback_cell_keeps_task_list_and_alert() {
    var adf =
        doc(
            node(
                "table",
                "{}",
                node(
                    "tableRow",
                    "{}",
                    node(
                        "tableCell",
                        "{\"colspan\":2}",
                        node(
                            "taskList",
                            "{}",
                            node("taskItem", "{\"state\":\"DONE\"}", text("Checked in table")),
                            node("taskItem", "{\"state\":\"TODO\"}", text("Open in table"))),
                        node(
                            "panel",
                            "{\"panelType\":\"warning\"}",
                            paragraph(text("Alert in table")))))));

    var document = document(adf);

    assertThat(document.select("table")).hasSize(1);
    assertThat(document.select("td[colspan=2]")).hasSize(1);
    assertThat(document.select("td li").eachText())
        .containsExactly("Checked in table", "Open in table");
    assertThat(document.select("td input[type=checkbox]")).hasSize(2);
    assertThat(document.select("td div.markdown-alert")).hasSize(1);
    assertThat(document.selectFirst("td div.markdown-alert").text()).contains("Alert in table");
  }

  @Test
  void bang_before_a_linked_text_node_does_not_form_an_image() {
    // "Heads up!" glued to a link "the runbook" must not let the "!"+"[" parse into an image.
    var adf = doc(paragraph(text("Heads up!"), text("the runbook", link("https://ex.com/r"))));

    var document = document(adf);

    assertThat(document.select("a")).as("the link survived as an anchor").hasSize(1);
    assertThat(document.selectFirst("a").attr("href")).isEqualTo("https://ex.com/r");
    assertThat(document.select("img")).as("the '!'+'[' did not form an image").isEmpty();
  }

  @Test
  void inline_card_label_with_metacharacters_stays_inert_link_text() {
    // data.name with '*', backtick and '!' must escape in the link text, not spawn markup.
    var adf =
        doc(
            paragraph(
                text("See "),
                atom(
                    "inlineCard",
                    "{\"data\":{\"@type\":\"Object\",\"name\":\"Use *bold* `now`!\","
                        + "\"url\":\"https://example.com/x\"}}")));

    var document = document(adf);

    var anchor = document.selectFirst("a[href=https://example.com/x]");
    assertThat(anchor).as("the card linkified").isNotNull();
    assertThat(anchor.text()).isEqualTo("Use *bold* `now`!");
    assertThat(document.select("em")).as("no stray emphasis").isEmpty();
    assertThat(document.select("code")).as("no stray code span").isEmpty();
    assertThat(document.select("img")).as("no stray image").isEmpty();
  }

  @Test
  void aligned_block_wraps_in_a_div_whose_markdown_still_renders() {
    // Under htmlVisualMarks, the heading and the bold text parse inside the <div align> wrapper.
    var adf =
        doc(
            node("heading", "{\"level\":2}", text("Centered"))
                .replace(
                    "\"content\"",
                    "\"marks\":[" + mark("alignment", "{\"align\":\"center\"}") + "],\"content\""),
            markedParagraph(
                mark("alignment", "{\"align\":\"end\"}"),
                text("right "),
                text("bold", mark("strong"))));

    var document = parsed(VISUAL_CONVERTER.convert(adf).body());

    var centered = document.selectFirst("div[align=center]");
    assertThat(centered).as("centered heading is wrapped").isNotNull();
    assertThat(centered.selectFirst("h2")).as("heading still parses as h2").isNotNull();
    assertThat(centered.selectFirst("h2").text()).isEqualTo("Centered");

    var right = document.selectFirst("div[align=right]");
    assertThat(right).as("end-aligned paragraph is wrapped").isNotNull();
    assertThat(right.selectFirst("strong")).as("bold still parses").isNotNull();
    assertThat(right.selectFirst("strong").text()).isEqualTo("bold");
  }
}
