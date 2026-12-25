package dev.nthings.adf4j.markdown.rendering;

import static dev.nthings.adf4j.markdown.testing.AdfSnippets.atom;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.bulletList;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.doc;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.heading;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.item;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.mark;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.paragraph;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.text;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.markdown.AdfToMarkdown;
import org.junit.jupiter.api.Test;

/// Markdown syntax edge cases: escaping at line starts, hard breaks, cards, nested lists, link
/// titles, code fences and sub/superscript.
class MarkdownSyntaxTests {

  private static final AdfToMarkdown processor = AdfToMarkdown.create();

  @Test
  void convert_renders_card_variants_without_losing_identity_or_escaping() {
    // Cases mirror the docs/spec card shapes. The last embedCard omits its required url, and bad
    // producer data falls back without throwing.
    var adf =
        """
        {
          "type": "doc",
          "version": 1,
          "content": [
            {
              "type": "paragraph",
              "content": [
                { "type": "text", "text": "Inline " },
                { "type": "inlineCard", "attrs": { "url": "https://example.com/ticket/123" } }
              ]
            },
            {
              "type": "blockCard",
              "attrs": { "url": "/wiki/spaces/DEV/pages/123" }
            },
            {
              "type": "blockCard",
              "attrs": {
                "data": {
                  "@type": "Object",
                  "name": "Dashboard *42*",
                  "url": "https://example.com/dashboards/42"
                }
              }
            },
            {
              "type": "blockCard",
              "attrs": {
                "datasource": {
                  "id": "source-1",
                  "parameters": {},
                  "views": [{ "type": "table" }]
                }
              }
            },
            {
              "type": "embedCard",
              "attrs": { "layout": "center" }
            }
          ]
        }
        """;

    var markdown = processor.convert(adf).body();

    assertThat(markdown)
        .isEqualToNormalizingNewlines(
            """
            Inline <https://example.com/ticket/123>

            [/wiki/spaces/DEV/pages/123](/wiki/spaces/DEV/pages/123)

            [Dashboard \\*42\\*](https://example.com/dashboards/42)

            \\[Card: source-1\\]

            \\[Embed card\\]
            """
                .strip());
  }

  @Test
  void convert_leaves_out_editor_hints() {
    var hint = atom("placeholder", "{\"text\":\"Add a date\"}");
    var strong = mark("strong");

    var result =
        processor.convert(
            doc(
                heading(2, hint),
                paragraph(hint),
                paragraph(text("Due: "), hint),
                paragraph(text("Pay", strong), hint, text("ment", strong)),
                paragraph(hint, text("- not a list")),
                bulletList(item(paragraph(hint)), item(paragraph(text("Owner"))))));

    assertThat(result.body())
        .isEqualToNormalizingNewlines(
            """
            Due:

            **Payment**

            \\- not a list

            -
            - Owner""");
    assertThat(result.diagnostics()).isEmpty();
    assertThat(result.metadata().headings()).isEmpty();
  }

  @Test
  void convert_escapes_text_after_hard_break_as_a_new_line_start() {
    var adf = doc(paragraph(text("alpha"), atom("hardBreak", "{}"), text("# beta")));
    var collapsing = AdfToMarkdown.builder().markdown(m -> m.collapseHardBreaks(true)).build();

    assertThat(processor.convert(adf).body()).isEqualTo("alpha  \n\\# beta");
    assertThat(collapsing.convert(adf).body()).isEqualTo("alpha\n\\# beta");
  }

  @Test
  void convert_keeps_a_nested_ordered_list_that_starts_above_one() {
    // A start != 1 sublist must get the blank line CommonMark needs, or it folds into the
    // paragraph.
    var adf =
        """
        {
          "type": "doc",
          "version": 1,
          "content": [
            {
              "type": "bulletList",
              "content": [
                {
                  "type": "listItem",
                  "content": [
                    { "type": "paragraph", "content": [{ "type": "text", "text": "top" }] },
                    {
                      "type": "orderedList",
                      "attrs": { "order": 3 },
                      "content": [
                        {
                          "type": "listItem",
                          "content": [
                            { "type": "paragraph", "content": [{ "type": "text", "text": "n1" }] }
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

    assertThat(processor.convert(adf).body()).isEqualToNormalizingNewlines("- top\n\n  3. n1");
  }

  @Test
  void convert_collapses_a_link_title_newline_to_a_space() {
    var adf =
        """
        {
          "type": "doc",
          "version": 1,
          "content": [
            {
              "type": "paragraph",
              "content": [
                {
                  "type": "text",
                  "text": "x",
                  "marks": [{ "type": "link", "attrs": { "href": "https://e.com", "title": "a\\nb" } }]
                }
              ]
            }
          ]
        }
        """;

    assertThat(processor.convert(adf).body()).isEqualTo("[x](https://e.com \"a b\")");
  }

  @Test
  void convert_trims_whitespace_from_a_code_block_language() {
    assertThat(processor.convert(codeBlock("  js  ")).body())
        .isEqualTo(
            """
            ```js
            code
            ```""");
  }

  @Test
  void convert_drops_backticks_from_a_code_block_language() {
    assertThat(processor.convert(codeBlock("a`b`c")).body())
        .isEqualTo(
            """
            ```abc
            code
            ```""");
  }

  @Test
  void convert_leaves_an_unknown_subsup_subtype_unwrapped() {
    assertThat(processor.convert(subSupMark("foo")).body()).isEqualTo("x");
    assertThat(processor.convert(subSupMark("sub")).body()).isEqualTo("<sub>x</sub>");
  }

  private static String codeBlock(String language) {
    return """
        {
          "type": "doc",
          "version": 1,
          "content": [
            {
              "type": "codeBlock",
              "attrs": { "language": "%s" },
              "content": [{ "type": "text", "text": "code" }]
            }
          ]
        }
        """
        .formatted(language);
  }

  private static String subSupMark(String type) {
    return """
        {
          "type": "doc",
          "version": 1,
          "content": [
            {
              "type": "paragraph",
              "content": [
                {
                  "type": "text",
                  "text": "x",
                  "marks": [{ "type": "subsup", "attrs": { "type": "%s" } }]
                }
              ]
            }
          ]
        }
        """
        .formatted(type);
  }

  @Test
  void a_card_title_without_a_url_cannot_open_a_block() {
    var card =
        "{\"type\":\"doc\",\"version\":1,\"content\":[{\"type\":\"blockCard\","
            + "\"attrs\":{\"data\":{\"name\":\"# One\"}}}]}";

    assertThat(AdfToMarkdown.create().convert(card).body()).isEqualTo("\\# One");
  }
}
