package dev.nthings.adf4j.markdown.oracle;

import static dev.nthings.adf4j.markdown.oracle.CommonMarkTestSupport.parsed;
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
import static java.util.stream.Collectors.joining;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.TableFallback;
import dev.nthings.adf4j.options.PageLink;
import dev.nthings.adf4j.result.Diagnostic;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.TextNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/// Inline rendering covers text-run merging and escapes that depend on where a node sits in its
/// line, checked against the CommonMark parse of that Markdown.
class InlineMarkdownOracleTests {

  private static final String STRONG = mark("strong");
  private static final String EM = mark("em");
  private static final String STRIKE = mark("strike");
  private static final String CODE = mark("code");

  private static final AdfToMarkdown CONVERTER = AdfToMarkdown.create();
  private static final AdfToMarkdown VISUAL =
      AdfToMarkdown.builder().markdown(m -> m.htmlVisualMarks(true)).build();

  private static String render(String... inlines) {
    return CONVERTER.convert(doc(paragraph(inlines))).body();
  }

  private static String color(String value) {
    return mark("textColor", "{\"color\":" + quote(value) + "}");
  }

  private static String subsup(String type) {
    return mark("subsup", "{\"type\":" + quote(type) + "}");
  }

  private static String linkWith(String attrs) {
    return mark("link", attrs);
  }

  private static String annotation(String id) {
    return mark("annotation", "{\"id\":" + quote(id) + ",\"annotationType\":\"inlineComment\"}");
  }

  private static List<List<String>> markLists() {
    var pool =
        List.of(
            STRONG,
            EM,
            CODE,
            mark("strike"),
            mark("underline"),
            subsup("sup"),
            subsup("SUP"),
            subsup("sub"),
            subsup("x"),
            color("#ff0000"),
            color("#00ff00"),
            color("red;top:0"),
            mark("backgroundColor", "{\"color\":\"#eeeeee\"}"),
            mark("fontSize", "{\"fontSize\":\"small\"}"),
            mark("border", "{\"size\":2,\"color\":\"#000000\"}"),
            link("https://a"),
            link("https://b"),
            linkWith("{\"href\":\"https://a\",\"id\":\"1\"}"),
            linkWith("{\"href\":\"https://a\",\"title\":\"t\"}"),
            linkWith("{\"href\":\" \"}"),
            annotation("a"),
            mark("alignment", "{\"align\":\"center\"}"),
            mark("indentation", "{\"level\":1}"),
            mark("breakout", "{\"mode\":\"wide\"}"),
            mark("futureMark", "{\"k\":1}"));
    var lists = new ArrayList<List<String>>();
    lists.add(List.of());
    for (var first : pool) {
      lists.add(List.of(first));
      for (var second : pool) {
        lists.add(List.of(first, second));
      }
    }
    return lists;
  }

  private static String[] marks(List<String> list) {
    return list.toArray(String[]::new);
  }

  @Test
  void leading_spaces_split_across_marks_do_not_make_a_code_block() {
    var html = parsed(render(text("  "), text("   x", STRONG)));

    assertThat(html.select("pre")).isEmpty();
    assertThat(html.select("p > strong").eachText()).containsExactly("x");
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void runs_merge_exactly_when_their_marks_render_identically(boolean visual) {
    var converter = visual ? VISUAL : CONVERTER;
    var lists = markLists();
    var rendered = new ArrayList<String>();
    for (var list : lists) {
      rendered.add(converter.convert(doc(paragraph(text("x", marks(list))))).body());
    }

    // Each list is checked against a spread of the others. The full pair matrix adds no coverage.
    for (var left = 0; left < lists.size(); left++) {
      for (var right = left % 13; right < lists.size(); right += 13) {
        var merged = converter.convert(doc(paragraph(text("ab", marks(lists.get(left)))))).body();
        var adjacent =
            converter
                .convert(
                    doc(
                        paragraph(
                            text("a", marks(lists.get(left))), text("b", marks(lists.get(right))))))
                .body();

        assertThat(adjacent.equals(merged))
            .as("%s + %s", lists.get(left), lists.get(right))
            .isEqualTo(rendered.get(left).equals(rendered.get(right)));
      }
    }
  }

  @Test
  void a_non_rendering_extra_mark_does_not_split_a_bold_run() {
    var markdown = render(text("foo", STRONG), text("bar", STRONG, annotation("a")));

    assertThat(markdown).isEqualTo("**foobar**");
    assertThat(parsed(markdown).select("strong").eachText()).containsExactly("foobar");
  }

  @Test
  void runs_merge_regardless_of_mark_order() {
    assertThat(render(text("a", STRONG, EM), text("b", EM, STRONG))).isEqualTo("***ab***");
  }

  @Test
  void repeated_marks_render_once_so_equal_effect_sets_really_render_alike() {
    assertThat(render(text("x", STRONG, STRONG))).isEqualTo("**x**");
    assertThat(render(text("a", STRONG, STRONG, EM), text("b", STRONG, EM, EM)))
        .isEqualTo("***ab***");
  }

  @Test
  void the_effect_comparison_keeps_differently_marked_runs_apart() {
    assertThat(render(text("a", STRONG), text("b", STRONG, EM))).isEqualTo("**a*****b***");
  }

  /// Every pair of marked texts, between a neighbor on each side. The edges of the texts are what
  /// decides whether a delimiter works.
  @Test
  void delimited_text_reads_back_whatever_is_beside_it() {
    var runs = new ArrayList<Run>();
    for (var value : List.of("b", ".b", "b.", "→b→", "\u00a0b\u00a0")) {
      for (var marks :
          List.of("", "strong", "em", "strike", "strong em", "strong strike", "strong link")) {
        runs.add(new Run(value, marks));
      }
    }
    var neighbors =
        List.of(new Run("a", ""), new Run(".", ""), new Run(" ", ""), new Run("a", "em"));

    for (var before : neighbors) {
      for (var first : runs) {
        for (var second : runs) {
          for (var after : neighbors) {
            var sequence = List.of(before, first, second, after);
            var markdown = render(sequence.stream().map(Run::json).toArray(String[]::new));

            assertThat(formatting(markdown))
                .as(markdown)
                .isEqualTo(sequence.stream().map(Run::formatting).collect(joining()));
          }
        }
      }
    }
  }

  private record Run(String value, String marks) {

    private static final Map<String, String> TAGS =
        Map.of("strong", "strong", "em", "em", "strike", "del", "link", "a");

    String json() {
      return text(
          value,
          names()
              .map(name -> name.equals("link") ? link("https://e.com") : mark(name))
              .toArray(String[]::new));
    }

    String formatting() {
      return describe(value, names().map(TAGS::get));
    }

    private Stream<String> names() {
      return marks.isEmpty() ? Stream.empty() : Stream.of(marks.split(" "));
    }
  }

  private static String formatting(String markdown) {
    return parsed(markdown)
        .expectFirst("p")
        .nodeStream(TextNode.class)
        .map(
            node ->
                describe(
                    node.getWholeText(),
                    Stream.iterate(node.parent(), tag -> !tag.nameIs("p"), Element::parent)
                        .map(Element::tagName)))
        .collect(joining());
  }

  /// Each visible character of `value`, with the tags around it.
  private static String describe(String value, Stream<String> tags) {
    var suffix = tags.sorted().toList() + " ";
    return value
        .codePoints()
        .filter(c -> c != ' ' && c != '\u00a0')
        .mapToObj(c -> Character.toString(c) + suffix)
        .collect(joining());
  }

  @Test
  void delimiters_that_would_stay_literal_become_tags() {
    assertThat(render(text("Note:", STRONG), text("text"))).isEqualTo("<strong>Note:</strong>text");
    assertThat(render(text("Note:", STRONG), text(" text"))).isEqualTo("**Note:** text");
    assertThat(render(text("a"), text("(b)", STRONG, EM)))
        .isEqualTo("a<em><strong>(b)</strong></em>");
    assertThat(render(text("a", STRIKE), text("b", STRIKE, STRONG)))
        .isEqualTo("~~a~~<del>**b**</del>");
    assertThat(render(text("a", STRONG), text("b", STRONG, EM), text("c", EM)))
        .isEqualTo("**a**<em><strong>b</strong></em>*c*");
  }

  @Test
  void delimiters_do_not_depend_on_the_commonmark_version() {
    // `→` is punctuation only since CommonMark 0.31.
    assertThat(render(text("→"), text("(b)", STRONG))).isEqualTo("→<strong>(b)</strong>");
    assertThat(render(text("a"), text("→b", STRONG))).isEqualTo("a<strong>→b</strong>");
    // GitHub looks past the tildes for what is beside the `*`.
    assertThat(render(text("a", STRIKE), text("(b)", STRONG)))
        .isEqualTo("~~a~~<strong>(b)</strong>");
  }

  // GitHub takes `https://e.com/\\~me` for the URL, and `https://e.com**` before a no-break space.
  @Test
  void a_bare_url_that_would_hide_markup_from_github_is_broken() {
    assertThat(render(text("https://e.com/~me?a=1&b=2")))
        .isEqualTo("https\\://e.com/\\~me?a=1\\&b=2");
    assertThat(render(text("http://e.com!"))).isEqualTo("http\\://e.com\\!");
    assertThat(render(text("at www.e.com/*"))).isEqualTo("at www\\.e.com/\\*");
    assertThat(render(text("https://e.com", STRONG), text("\u00a0and")))
        .isEqualTo("**https\\://e.com**\u00a0and");
    assertThat(render(text("https://e.com/"), text("id", CODE))).isEqualTo("https\\://e.com/`id`");
    assertThat(render(text("https://e.com/"), text("id", link("https://e.com/1"))))
        .isEqualTo("https\\://e.com/[id](https://e.com/1)");
    assertThat(render(atom("mention", "{\"text\":\"https://e.com/<id>\"}")))
        .isEqualTo("https\\://e.com/\\<id>");
  }

  @Test
  void a_bare_url_starts_with_a_scheme_or_www_in_any_letter_case() {
    assertThat(render(text("HTTPS://e.com!"))).isEqualTo("HTTPS\\://e.com\\!");
    assertThat(render(text("fTp://e.com!"))).isEqualTo("fTp\\://e.com\\!");
    assertThat(render(text("1WWW.e.com!"))).isEqualTo("1WWW\\.e.com\\!");
    for (var other : List.of("xhttp://e.com", "awww.e.com", "ww.e.com", "https:/e.com", "s://e")) {
      assertThat(render(text(other + "!"))).isEqualTo(other + "\\!");
    }
  }

  @Test
  void a_bare_url_that_hides_nothing_stays_as_it_is() {
    for (var url : List.of("https://e.com/a_b?c=(d)", "ftp://e.com", "www.e.com")) {
      assertThat(render(text(url))).isEqualTo(url);
      assertThat(render(text(url), text(" *"))).isEqualTo(url + " \\*");
      assertThat(render(text("(" + url + "), "), text("b", STRONG)))
          .isEqualTo("(" + url + "), **b**");
      assertThat(render(text("("), text(url, STRONG), text(")."))).isEqualTo("(**" + url + "**).");
      assertThat(render(text(url, mark("underline")), text("*")))
          .isEqualTo("<u>" + url + "</u>\\*");
    }
    // Nothing in a link or in code becomes a link.
    assertThat(render(text("https://e.com/~me", link("https://e.com/~me"))))
        .isEqualTo("[https://e.com/\\~me](https://e.com/~me)");
    assertThat(render(text("https://e.com/~me", CODE))).isEqualTo("`https://e.com/~me`");
  }

  @ParameterizedTest
  @ValueSource(strings = {"a\n\nb", "a\r\n \t\r\n\nb"})
  void a_blank_line_does_not_end_the_marks_of_its_text(String value) {
    assertThat(render(text(value, STRONG))).isEqualTo("**a\nb**");
    assertThat(render(text(value, EM))).isEqualTo("*a\nb*");
    assertThat(render(text(value, STRIKE))).isEqualTo("~~a\nb~~");
    assertThat(render(text(value, mark("underline")))).isEqualTo("<u>a\nb</u>");
    assertThat(render(text(value, link("https://e.com")))).isEqualTo("[a\nb](https://e.com)");
    assertThat(render(text("a\n\nb"))).isEqualTo("a\n\nb");
  }

  @Test
  void thousands_of_blank_lines_in_marked_text_do_not_overflow_the_stack() {
    var markdown = render(text("a" + "\n".repeat(10_000) + "b", STRONG));

    assertThat(markdown).isEqualTo("**a\nb**");
  }

  @Test
  void repeated_bare_url_prefixes_in_one_token_break_consistently_with_parens() {
    assertThat(render(text("www.www.www."))).isEqualTo("www.www.www.");
    assertThat(render(text("www.www.*x"))).isEqualTo("www\\.www\\.\\*x");
    assertThat(render(text("("), text("www.www.", STRONG), text(")"))).isEqualTo("(**www.www.**)");
    assertThat(render(text("www.(www.*)"))).isEqualTo("www\\.(www\\.\\*)");
    assertThat(render(text("www.".repeat(2_000)))).isEqualTo("www.".repeat(2_000));
  }

  @Test
  void no_break_spaces_stay_outside_the_delimiters() {
    assertThat(render(text("a"), text("\u00a0b\u00a0", STRONG), text("c")))
        .isEqualTo("a\u00a0**b**\u00a0c");
    assertThat(render(text("a"), text("\u00a0", STRONG), text("c"))).isEqualTo("a\u00a0c");
  }

  @Test
  void a_link_over_blank_text_stays_a_link_that_shows_nothing() {
    var markdown = render(text("a"), text(" ", link("https://e.com")), text("b"));

    assertThat(markdown).isEqualTo("a[ ](https://e.com)b");
    assertThat(parsed(markdown).select("a[href=https://e.com]")).hasSize(1);
    assertThat(parsed(markdown).text()).isEqualTo("a b");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "https://e.com/?a=1&copy;=2",
        "https://e.com/?a=1&amp;b=2&c=3",
        "https://e.com/#&#8203;x",
        "https://e.com/a\\_b",
        "https://e.com/a\\",
        "https://e.com/a b\\",
        "https://e.com/\\&amp;"
      })
  void a_link_destination_and_title_survive_commonmark(String value) {
    var markdown =
        render(
            text("x", linkWith("{\"href\":" + quote(value) + ",\"title\":" + quote(value) + "}")));

    var link = parsed(markdown).expectFirst("a");
    assertThat(link.attr("href")).as(markdown).isEqualTo(value);
    assertThat(link.attr("title")).as(markdown).isEqualTo(value);
  }

  @Test
  void colors_split_a_run_only_when_they_render() {
    var red = text("a", color("#ff0000"));
    var green = text("b", color("#00ff00"));

    assertThat(CONVERTER.convert(doc(paragraph(red, green))).body()).isEqualTo("ab");
    assertThat(VISUAL.convert(doc(paragraph(red, green))).body())
        .isEqualTo("<span style=\"color:#ff0000\">a</span><span style=\"color:#00ff00\">b</span>");
  }

  @Test
  void a_color_that_does_not_render_merges_with_plain_text_under_visual_marks() {
    assertThat(VISUAL.convert(doc(paragraph(text("a", color("red;top:0")), text("b")))).body())
        .isEqualTo("ab");
  }

  @Test
  void the_last_of_two_same_property_declarations_wins_whatever_the_comparison_saw() {
    var ab = VISUAL.convert(doc(paragraph(text("x", color("#111111"), color("#222222"))))).body();

    assertThat(ab).isEqualTo("<span style=\"color:#222222\">x</span>");
  }

  @Test
  void subsup_spellings_that_render_alike_merge() {
    assertThat(render(text("a", subsup("sup")), text("b", subsup("SUP"))))
        .isEqualTo("<sup>ab</sup>");
  }

  @Test
  void unknown_subsup_types_render_nothing_so_they_merge_with_each_other_and_with_plain_text() {
    assertThat(render(text("a", subsup("x")), text("b", subsup("y")), text("c"))).isEqualTo("abc");
  }

  @Test
  void link_attrs_that_do_not_render_do_not_split_a_run() {
    var markdown =
        render(
            text("a", linkWith("{\"href\":\"https://e.com\",\"id\":\"1\",\"title\":\" \"}")),
            text("b", linkWith("{\"href\":\"https://e.com\",\"occurrenceKey\":\"k\"}")));

    assertThat(markdown).isEqualTo("[ab](https://e.com)");
  }

  @Test
  void a_link_without_an_href_renders_nothing_so_it_merges_with_plain_text() {
    assertThat(render(text("a", linkWith("{\"href\":\" \"}")), text("b"))).isEqualTo("ab");
  }

  @Test
  void links_with_different_destinations_or_titles_stay_apart() {
    assertThat(render(text("a", link("https://a")), text("b", link("https://b"))))
        .isEqualTo("[a](https://a)[b](https://b)");
    assertThat(
            render(
                text("a", linkWith("{\"href\":\"https://a\",\"title\":\"t\"}")),
                text("b", link("https://a"))))
        .isEqualTo("[a](https://a \"t\")[b](https://a)");
  }

  @Test
  void page_metadata_splits_a_link_run_only_under_a_page_link_resolver() {
    var one = "{\"href\":\"/x\",\"__confluenceMetadata\":{\"pageId\":\"1\"}}";
    var two = "{\"href\":\"/x\",\"__confluenceMetadata\":{\"pageId\":\"2\"}}";
    var document = doc(paragraph(text("a", linkWith(one)), text("b", linkWith(two))));
    var calls = new ArrayList<String>();
    var resolving =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.pageLinks(
                        request -> {
                          calls.add(request.pageId());
                          return PageLink.of("https://page/" + request.pageId());
                        }))
            .build();

    assertThat(CONVERTER.convert(document).body()).isEqualTo("[ab](/x)");
    assertThat(resolving.convert(document).body())
        .isEqualTo("[a](https://page/1)[b](https://page/2)");
    assertThat(calls).containsExactly("1", "2");
  }

  @Test
  void merged_link_runs_look_their_page_up_once() {
    var calls = new ArrayList<String>();
    var resolving =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.pageLinks(
                        request -> {
                          calls.add(request.pageId());
                          return PageLink.of("https://page/" + request.pageId());
                        }))
            .build();
    var page = "https://x.atlassian.net/wiki/spaces/S/pages/123/T";

    var markdown =
        resolving
            .convert(doc(paragraph(text("a", link(page)), text("b", link(page), STRONG))))
            .body();
    assertThat(markdown).isEqualTo("[a](https://page/123)[**b**](https://page/123)");
    calls.clear();

    assertThat(
            resolving.convert(doc(paragraph(text("a", link(page)), text("b", link(page))))).body())
        .isEqualTo("[ab](https://page/123)");
    assertThat(calls).containsExactly("123");
  }

  @Test
  void unknown_marks_merge_but_each_one_still_counts_as_dropped() {
    var result =
        CONVERTER.convert(
            doc(
                paragraph(
                    text("a", mark("futureMark", "{\"k\":1}")),
                    text("b", mark("futureMark", "{\"k\":2}")))));

    assertThat(result.body()).isEqualTo("ab");
    assertThat(result.diagnostics())
        .extracting(Diagnostic::code)
        .containsExactly(
            Diagnostic.Code.UNKNOWN_MARK_DROPPED, Diagnostic.Code.UNKNOWN_MARK_DROPPED);
  }

  @Test
  void code_supersedes_formatting_so_code_runs_merge_into_one_span() {
    var markdown = render(text("a_", CODE), text("b", CODE, STRONG));

    assertThat(markdown).isEqualTo("`a_b`");
    assertThat(parsed(markdown).select("code").eachText()).containsExactly("a_b");
  }

  @ParameterizedTest
  @ValueSource(strings = {"one\ntwo", "one\r\ntwo", "one\u2028two"})
  void a_line_break_in_heading_text_keeps_the_heading_on_one_line(String value) {
    var markdown = CONVERTER.convert(doc(heading(2, text(value)))).requireSuccess().body();

    assertThat(markdown).isEqualTo("## one two");
    assertThat(parsed(markdown).select("h2").eachText()).containsExactly("one two");
    assertThat(parsed(markdown).select("p")).isEmpty();
  }

  @Test
  void every_inline_kind_stays_on_the_heading_line() {
    var markdown =
        CONVERTER
            .convert(
                doc(
                    heading(
                        1,
                        text("t\nu", CODE),
                        text(" "),
                        atom("emoji", "{\"text\":\"p\\nq\"}"),
                        text(" "),
                        atom("mention", "{\"text\":\"m\\nn\"}"))))
            .requireSuccess()
            .body();

    assertThat(markdown).isEqualTo("# `t u` p q m n");
    assertThat(parsed(markdown).select("h1")).hasSize(1);
    assertThat(parsed(markdown).select("p")).isEmpty();
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {"- dash|\\- dash", "# hash|\\# hash", "1. one|1\\. one", "> q|\\> q"})
  void a_whitespace_only_leading_inline_keeps_the_next_one_at_line_start(
      String value, String expected) {
    var markdown = render(text(" ", EM), text(value));

    assertThat(markdown).isEqualTo(expected);
    assertThat(parsed(markdown).select("ul, ol, h1, blockquote")).isEmpty();
    assertThat(parsed(markdown).select("p")).hasSize(1);
  }

  @Test
  void line_start_tracking_also_runs_after_a_hard_break_and_past_more_whitespace() {
    var markdown =
        render(text("a"), atom("hardBreak", "{}"), text(" ", EM), text(" ", STRONG), text("- b"));

    assertThat(markdown).isEqualTo("a  \n  \\- b");
    assertThat(parsed(markdown).select("ul")).isEmpty();
  }

  @Test
  void a_run_ending_in_a_line_break_puts_the_next_one_at_line_start() {
    var markdown = render(text("a\n", EM), text("- b"));

    assertThat(markdown).isEqualTo("*a*\n\\- b");
    assertThat(parsed(markdown).select("ul")).isEmpty();
  }

  @Test
  void text_after_real_content_is_not_at_line_start() {
    assertThat(render(text("a", EM), text(" - b"))).isEqualTo("*a* - b");
  }

  private static String tableOf(String... paragraphs) {
    var cells = new ArrayList<String>();
    for (var paragraph : paragraphs) {
      cells.add(node("tableHeader", "{}", paragraph));
    }
    return doc(node("table", "{}", node("tableRow", "{}", cells.toArray(String[]::new))));
  }

  @Test
  void no_inline_kind_is_neutralized_in_a_gfm_cell() {
    var markdown =
        CONVERTER
            .convert(
                tableOf(
                    paragraph(text("# t")),
                    paragraph(atom("mention", "{\"text\":\"- m\"}")),
                    paragraph(atom("emoji", "{\"text\":\"1. e\"}")),
                    paragraph(
                        text("a"), atom("hardBreak", "{}"), atom("mention", "{\"text\":\"> b\"}"))))
            .requireSuccess()
            .body()
            .lines()
            .findFirst()
            .orElseThrow();

    assertThat(markdown)
        .contains("| # t ")
        .contains("| - m ")
        .contains("| 1. e ")
        .contains("| a<br>> b ")
        .doesNotContain("\\");
    assertThat(
            parsed(
                    CONVERTER
                        .convert(
                            tableOf(
                                paragraph(text("# t")),
                                paragraph(atom("mention", "{\"text\":\"# p\"}"))))
                        .body())
                .select("th")
                .eachText())
        .containsExactly("# t", "# p");
  }

  @Test
  void literal_markers_in_a_gfm_cell_are_not_taken_for_lists_to_separate() {
    var cell = node("tableHeader", "{}", paragraph(text("- a")), paragraph(text("- b")));

    assertThat(CONVERTER.convert(doc(node("table", "{}", node("tableRow", "{}", cell)))).body())
        .startsWith("| - a<br><br>- b |");
  }

  @Test
  void an_html_cell_still_neutralizes_markers_because_it_is_reparsed_as_a_block_document() {
    var html =
        AdfToMarkdown.builder()
            .markdown(m -> m.tableFallback(TableFallback.HTML))
            .build()
            .convert(
                doc(
                    node(
                        "table",
                        "{}",
                        node(
                            "tableRow",
                            "{}",
                            node(
                                "tableCell",
                                "{}",
                                paragraph(atom("mention", "{\"text\":\"# p\"}")))))))
            .requireSuccess()
            .body();

    assertThat(Jsoup.parse(html).select("td h1")).isEmpty();
    assertThat(Jsoup.parse(html).select("td").text()).isEqualTo("# p");
  }

  private static String inlineExtension(String text) {
    return atom(
        "inlineExtension",
        "{\"extensionType\":\"x\",\"extensionKey\":\"y\",\"text\":" + quote(text) + "}");
  }

  @Test
  void inline_extension_fallback_text_is_escaped_for_its_real_position() {
    assertThat(render(text("x "), inlineExtension("- mid"))).isEqualTo("x - mid");
    assertThat(render(inlineExtension("- start"))).isEqualTo("\\- start");
    assertThat(render(text(" ", EM), inlineExtension("- ws"))).isEqualTo("\\- ws");
    assertThat(CONVERTER.convert(doc(heading(1, inlineExtension("- h")))).body())
        .isEqualTo("# - h");
    assertThat(
            CONVERTER
                .convert(tableOf(paragraph(inlineExtension("- c"))))
                .body()
                .lines()
                .findFirst())
        .contains("| - c |");
  }

  @Test
  void block_extension_fallback_text_stays_escaped_at_column_zero() {
    var extension =
        atom("extension", "{\"extensionType\":\"x\",\"extensionKey\":\"y\",\"text\":\"- block\"}");

    assertThat(CONVERTER.convert(doc(extension)).body()).isEqualTo("\\- block");
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {"title| a\\nb", "title|   a\\r\\nb  "})
  void the_chart_default_label_collapses_line_breaks(String param, String raw) {
    var title = raw.replace("\\n", "\n").replace("\\r", "\r");
    var markdown =
        CONVERTER
            .convert(
                doc(
                    macro(
                        "extension",
                        "chart:default",
                        "{" + quote(param) + ":{\"value\":" + quote(title) + "}}")))
            .body();

    assertThat(markdown).isEqualTo("\\[Chart: a b\\]");
  }

  private static String image(String alt) {
    return doc(
        node(
            "mediaSingle",
            "{}",
            atom(
                "media",
                "{\"type\":\"external\",\"url\":\"https://e.com/a.png\",\"alt\":"
                    + quote(alt)
                    + "}")));
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {"C:\\ | C:\\\\", "a\\]b | a\\\\\\]b", "[x] | \\[x\\]"})
  void image_alt_text_survives_commonmark(String alt, String escaped) {
    var markdown = CONVERTER.convert(image(alt)).body();

    assertThat(markdown).isEqualTo("![" + escaped + "](https://e.com/a.png)");
    var images = parsed(markdown).select("img");
    assertThat(images).hasSize(1);
    assertThat(images.getFirst().attr("alt")).isEqualTo(alt);
  }
}
