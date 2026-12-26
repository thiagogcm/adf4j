package dev.nthings.adf4j.markdown.options;

import static dev.nthings.adf4j.markdown.testing.AdfSnippets.atom;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.doc;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.link;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.mark;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.markedParagraph;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.node;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.paragraph;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.text;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.TableFallback;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TableFallbackOptionsTests {

  // A header-less 2x2 table: two tableCell-only rows (a1/a2 then b1/b2).
  private static final String HEADERLESS_TABLE =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "table",
            "content": [
              {
                "type": "tableRow",
                "content": [
                  { "type": "tableCell", "content": [ { "type": "paragraph", "content": [ { "type": "text", "text": "a1" } ] } ] },
                  { "type": "tableCell", "content": [ { "type": "paragraph", "content": [ { "type": "text", "text": "a2" } ] } ] }
                ]
              },
              {
                "type": "tableRow",
                "content": [
                  { "type": "tableCell", "content": [ { "type": "paragraph", "content": [ { "type": "text", "text": "b1" } ] } ] },
                  { "type": "tableCell", "content": [ { "type": "paragraph", "content": [ { "type": "text", "text": "b2" } ] } ] }
                ]
              }
            ]
          }
        ]
      }
      """;

  // A table that GFM cannot express (a cell spanning two columns) stays HTML regardless of policy.
  private static final String COLSPAN_TABLE =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "table",
            "content": [
              {
                "type": "tableRow",
                "content": [
                  { "type": "tableCell", "attrs": { "colspan": 2 }, "content": [ { "type": "paragraph", "content": [ { "type": "text", "text": "wide" } ] } ] }
                ]
              },
              {
                "type": "tableRow",
                "content": [
                  { "type": "tableCell", "content": [ { "type": "paragraph", "content": [ { "type": "text", "text": "b1" } ] } ] },
                  { "type": "tableCell", "content": [ { "type": "paragraph", "content": [ { "type": "text", "text": "b2" } ] } ] }
                ]
              }
            ]
          }
        ]
      }
      """;

  // Plain text skips CommonMark, and everything else goes through it.
  @ParameterizedTest
  @CsvSource(
      quoteCharacter = '`',
      delimiter = '|',
      textBlock =
          """
          Plain words, 50% (or more): a/b-c; it's 1.5? | Plain words, 50% (or more): a/b-c; it's 1.5?
          2024-12-25 | 2024-12-25
          1. first | 1. first
          2) second | 2) second
          - dash | - dash
          a & b < c | a &amp; b &lt; c
          é ü 漢字 | é ü 漢字
          3.14 | 3.14
          User’s “item” — ok… ✅ | User’s “item” — ok… ✅
          """)
  void a_cell_of_an_html_table_shows_its_text(String text, String html) {
    var cell = node("tableCell", "{\"colspan\":2}", paragraph(text(text)));
    var table = node("table", "{}", node("tableRow", "{}", cell));

    assertThat(AdfToMarkdown.create().convert(doc(table)).body())
        .isEqualTo("<table><tr><td colspan=\"2\">" + html + "</td></tr></table>");
  }

  @Test
  void gfm_promote_first_row_treats_the_first_row_as_the_header() {
    var converter =
        AdfToMarkdown.builder()
            .markdown(m -> m.tableFallback(TableFallback.GFM_PROMOTE_FIRST_ROW))
            .build();
    var markdown = converter.convert(HEADERLESS_TABLE).body().strip();

    assertThat(markdown)
        .isEqualTo(
            """
            | a1  | a2  |
            | --- | --- |
            | b1  | b2  |""");
  }

  @Test
  void inexpressible_table_stays_html_even_under_a_gfm_policy() {
    var converter =
        AdfToMarkdown.builder()
            .markdown(m -> m.tableFallback(TableFallback.GFM_PROMOTE_FIRST_ROW))
            .build();
    var markdown = converter.convert(COLSPAN_TABLE).body().strip();

    assertThat(markdown)
        .isEqualTo(
            "<table><tr><td colspan=\"2\">wide</td></tr><tr><td>b1</td><td>b2</td></tr></table>");
  }

  @Test
  void html_fallback_preserves_relative_and_http_links_in_a_cell() {
    // The fallback re-parses cell Markdown to HTML; its URL sanitiser must keep safe hrefs.
    var adf =
        """
        {
          "type": "doc",
          "version": 1,
          "content": [
            {
              "type": "table",
              "content": [
                {
                  "type": "tableRow",
                  "content": [
                    {
                      "type": "tableCell",
                      "attrs": { "colspan": 2 },
                      "content": [
                        {
                          "type": "paragraph",
                          "content": [
                            {
                              "type": "text",
                              "text": "rel",
                              "marks": [{ "type": "link", "attrs": { "href": "/wiki/page" } }]
                            },
                            {
                              "type": "text",
                              "text": " abs",
                              "marks": [{ "type": "link", "attrs": { "href": "https://example.com/p" } }]
                            }
                          ]
                        }
                      ]
                    }
                  ]
                }
              ]
            }
          ]
        }
        """;

    var markdown = AdfToMarkdown.create().convert(adf).body().strip();

    assertThat(markdown)
        .isEqualTo(
            "<table><tr><td colspan=\"2\"><a rel=\"nofollow\" href=\"/wiki/page\">rel</a><a rel=\"nofollow\" href=\"https://example.com/p\"> abs</a></td></tr></table>");
  }

  @Test
  void a_captioned_image_in_an_html_cell_keeps_balanced_paragraphs() {
    var adf =
        """
        {"type": "doc", "version": 1, "content": [{"type": "table", "content": [{"type": "tableRow", "content": [
          {"type": "tableCell", "attrs": {"colspan": 2}, "content": [{"type": "mediaSingle", "content": [
            {"type": "media", "attrs": {"type": "external", "url": "https://a/1.png"}},
            {"type": "caption", "content": [{"type": "text", "text": "cap"}]}
          ]}]}
        ]}]}]}
        """;

    var html = AdfToMarkdown.create().convert(adf).body();

    assertThat(html)
        .isEqualTo(
            """
            <table><tr><td colspan="2"><p><img src="https://a/1.png" alt="media" /></p>
            <p>cap</p></td></tr></table>""");
  }

  @Test
  void headings_in_html_cells_carry_no_ids_of_their_own() {
    // Anchors come only from the document outline; per-cell slugs would duplicate "notes".
    var json =
        """
        {"type": "doc", "version": 1, "content": [
          {"type": "heading", "attrs": {"level": 2}, "content": [{"type": "text", "text": "Notes"}]},
          {"type": "table", "content": [
            {"type": "tableRow", "content": [
              {"type": "tableCell", "attrs": {"colspan": 2}, "content": [
                {"type": "paragraph", "content": [{"type": "text", "text": "wide"}]}]}]},
            {"type": "tableRow", "content": [
              {"type": "tableCell", "content": [
                {"type": "heading", "attrs": {"level": 2}, "content": [{"type": "text", "text": "Notes"}]}]},
              {"type": "tableCell", "content": [
                {"type": "heading", "attrs": {"level": 2}, "content": [{"type": "text", "text": "Notes"}]}]}]}]}]}
        """;

    var markdown = AdfToMarkdown.create().convert(json).requireSuccess().body();

    assertThat(markdown).contains("<h2>Notes</h2>").doesNotContain("id=\"notes\"");
  }

  private static Document cell(String... blocks) {
    var table =
        node("table", "{}", node("tableRow", "{}", node("tableCell", "{\"colspan\":2}", blocks)));
    return Jsoup.parse(AdfToMarkdown.create().convert(doc(table)).body());
  }

  @Test
  void code_in_an_html_cell_keeps_blank_lines_without_ending_the_table() {
    var code = "a\u00a0b\n\n \n# c";
    var table =
        node(
            "table",
            "{}",
            node("tableRow", "{}", node("tableCell", "{\"colspan\":2}", codeBlock(code))));

    var markdown = AdfToMarkdown.create().convert(doc(table)).body();

    assertThat(markdown).doesNotContainPattern("\n[ \\t]*\n");
    assertThat(Jsoup.parse(markdown).select("td pre code").first().wholeText())
        .isEqualTo(code + "\n");
  }

  @Test
  void text_in_an_html_cell_keeps_its_invisible_characters_and_opens_no_block() {
    var cell =
        cell(
            paragraph(text("\u200b# a")),
            paragraph(text("\u00a0- b")),
            markedParagraph(mark("indentation", "{\"level\":1}"), text("c")));

    assertThat(cell.select("td h1, td ul, td pre")).isEmpty();
    assertThat(cell.select("td p").stream().map(Element::wholeText))
        .containsExactly("\u200b# a", "\u00a0- b", "\u00a0".repeat(4) + "c");
  }

  @Test
  void a_line_break_survives_in_every_block_of_an_html_cell() {
    var lines = paragraph(text("a"), atom("hardBreak", "{}"), text("b\nc"));

    assertThat(cell(lines).select("td > br")).hasSize(2);
    assertThat(cell(node("panel", "{\"panelType\":\"info\"}", lines)).select("p br")).hasSize(2);
  }

  @Test
  void an_html_cell_allows_the_same_url_schemes_as_the_body() {
    var links =
        cell(paragraph(text("a", link("tel:1")), text("b", link("javascript:x")))).select("a");

    assertThat(links.eachAttr("href")).containsExactly("tel:1", "javascript%3Ax");
  }

  @Test
  void one_long_cell_does_not_pad_every_row_to_its_length() {
    var row = node("tableRow", "{}", node("tableHeader", "{}", paragraph(text("a"))));
    var longRow = node("tableRow", "{}", node("tableCell", "{}", paragraph(text("b".repeat(500)))));

    var lines =
        AdfToMarkdown.create().convert(doc(node("table", "{}", row, longRow))).body().lines();

    assertThat(lines.map(String::length)).containsExactly(84, 84, 504);
  }

  private static String codeBlock(String code) {
    return node("codeBlock", "{}", text(code));
  }
}
