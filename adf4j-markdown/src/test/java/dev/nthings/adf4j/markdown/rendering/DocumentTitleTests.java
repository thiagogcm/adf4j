package dev.nthings.adf4j.markdown.rendering;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.MarkdownResult;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.result.AdfException;
import java.util.List;
import org.junit.jupiter.api.Test;

/// Prepending `documentTitle` as a level-1 heading: escaping, one-line collapse, and failure
/// handling.
class DocumentTitleTests {

  private static final String ONE_PARAGRAPH =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          { "type": "paragraph", "content": [{ "type": "text", "text": "body" }] }
        ]
      }
      """;

  private static final String EMPTY_DOC =
      """
      { "type": "doc", "version": 1, "content": [] }
      """;

  @Test
  void document_title_is_prepended_as_an_h1_above_the_body() {
    assertThat(convertTitled("My Page", ONE_PARAGRAPH).body())
        .isEqualToNormalizingNewlines("# My Page\n\nbody");
  }

  @Test
  void document_title_on_an_empty_document_renders_just_the_heading() {
    assertThat(convertTitled("My Page", EMPTY_DOC).body())
        .isEqualToNormalizingNewlines("# My Page");
  }

  @Test
  void failed_conversion_never_emits_a_publishable_title() {
    for (var input : List.of("   ", "{\"type\":\"paragraph\",\"version\":1,\"content\":[]}")) {
      var result = convertTitled("My Page", input);
      assertThat(result.isSuccess()).isFalse();
      assertThat(result.body()).isEmpty();
      assertThatThrownBy(result::requireSuccess).isInstanceOf(AdfException.class);
    }
  }

  @Test
  void document_title_collapses_newlines_to_a_single_line_heading() {
    assertThat(convertTitled("Line one\nLine two", ONE_PARAGRAPH).body())
        .isEqualToNormalizingNewlines("# Line one Line two\n\nbody");
  }

  @Test
  void blank_document_title_emits_no_heading() {
    assertThat(convertTitled("   ", ONE_PARAGRAPH).body()).isEqualToNormalizingNewlines("body");
  }

  @Test
  void document_title_escapes_markdown_and_html_punctuation() {
    assertThat(convertTitled("<b> & *x*", ONE_PARAGRAPH).body())
        .isEqualToNormalizingNewlines("# \\<b> \\& \\*x\\*\n\nbody");
  }

  @Test
  void document_title_of_dashes_stays_literal_text_not_a_thematic_break() {
    assertThat(convertTitled("---", ONE_PARAGRAPH).body())
        .isEqualToNormalizingNewlines("# ---\n\nbody");
  }

  @Test
  void document_title_ending_in_a_backslash_escapes_it_and_cannot_escape_the_line_end() {
    assertThat(convertTitled("Title\\", ONE_PARAGRAPH).body())
        .isEqualToNormalizingNewlines("# Title\\\\\n\nbody");
  }

  @Test
  void document_title_is_unaffected_by_html_visual_marks() {
    var converter = AdfToMarkdown.builder().markdown(m -> m.htmlVisualMarks(true)).build();
    var context = DocumentContext.empty().withTitle("My Page");
    assertThat(converter.convert(ONE_PARAGRAPH, context).body())
        .isEqualToNormalizingNewlines("# My Page\n\nbody");
  }

  @Test
  void document_title_is_not_deduplicated_against_an_existing_leading_heading() {
    var adf =
        """
        {
          "type": "doc",
          "version": 1,
          "content": [
            {
              "type": "heading",
              "attrs": { "level": 1 },
              "content": [{ "type": "text", "text": "Body Heading" }]
            }
          ]
        }
        """;
    assertThat(convertTitled("My Page", adf).body())
        .isEqualToNormalizingNewlines("# My Page\n\n# Body Heading");
  }

  private static MarkdownResult convertTitled(String title, String adf) {
    return AdfToMarkdown.create().convert(adf, DocumentContext.empty().withTitle(title));
  }
}
