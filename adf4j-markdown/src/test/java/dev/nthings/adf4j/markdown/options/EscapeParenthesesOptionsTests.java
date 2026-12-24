package dev.nthings.adf4j.markdown.options;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.ConversionOptions;
import org.junit.jupiter.api.Test;

class EscapeParenthesesOptionsTests {

  private static final String PARAGRAPH_WITH_PARENS =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "paragraph",
            "content": [ { "type": "text", "text": "See (a) and (b)." } ]
          }
        ]
      }
      """;

  // A status node followed by text that, unescaped, would read as a Markdown link.
  private static final String LINK_LOOKALIKE =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "paragraph",
            "content": [ { "type": "text", "text": "[Done](see ref)" } ]
          }
        ]
      }
      """;

  // A paragraph whose text starts with "1)" — a CommonMark ordered-list delimiter.
  private static final String LEADING_ORDERED_PAREN =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "paragraph",
            "content": [ { "type": "text", "text": "1) not a list" } ]
          }
        ]
      }
      """;

  private static final String IMAGE_WITH_PARENS_ALT =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "mediaSingle",
            "attrs": { "layout": "center" },
            "content": [
              {
                "type": "media",
                "attrs": {
                  "type": "external",
                  "url": "https://example.com/chart.png",
                  "alt": "chart (v2)"
                }
              }
            ]
          }
        ]
      }
      """;

  @Test
  void parentheses_are_not_escaped_by_default() {
    var markdown = AdfToMarkdown.create().convert(PARAGRAPH_WITH_PARENS).body().strip();

    assertThat(markdown).isEqualTo("See (a) and (b).");
  }

  @Test
  void parentheses_are_escaped_when_opted_in() {
    var options = ConversionOptions.defaults().withEscapeParentheses(true);

    var markdown = AdfToMarkdown.with(options).convert(PARAGRAPH_WITH_PARENS).body().strip();

    assertThat(markdown).isEqualTo("See \\(a\\) and \\(b\\).");
  }

  @Test
  void unescaped_parentheses_still_cannot_form_a_link_because_brackets_stay_escaped() {
    // Bracket escaping, not paren escaping, defuses the link: default output stays inert text.
    var markdown = AdfToMarkdown.create().convert(LINK_LOOKALIKE).body().strip();

    assertThat(markdown).isEqualTo("\\[Done\\](see ref)");
  }

  @Test
  void a_leading_ordered_paren_marker_is_neutralised_even_when_parentheses_are_not_escaped() {
    // "1)" at column 0 would open an ordered list, so it is escaped whatever this option is.
    var defaultOutput = AdfToMarkdown.create().convert(LEADING_ORDERED_PAREN).body().strip();
    var escapedOutput =
        AdfToMarkdown.with(ConversionOptions.defaults().withEscapeParentheses(true))
            .convert(LEADING_ORDERED_PAREN)
            .body()
            .strip();

    assertThat(defaultOutput).isEqualTo("1\\) not a list");
    assertThat(escapedOutput).isEqualTo("1\\) not a list");
  }

  @Test
  void image_alt_text_parentheses_follow_the_same_toggle() {
    var defaultOutput = AdfToMarkdown.create().convert(IMAGE_WITH_PARENS_ALT).body().strip();
    var escapedOutput =
        AdfToMarkdown.with(ConversionOptions.defaults().withEscapeParentheses(true))
            .convert(IMAGE_WITH_PARENS_ALT)
            .body()
            .strip();

    assertThat(defaultOutput).isEqualTo("![chart (v2)](https://example.com/chart.png)");
    assertThat(escapedOutput).isEqualTo("![chart \\(v2\\)](https://example.com/chart.png)");
  }
}
