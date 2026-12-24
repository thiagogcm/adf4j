package dev.nthings.adf4j.markdown.options;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.ConversionOptions;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import org.junit.jupiter.api.Test;

class PreserveRawPolicyTests {

  private static final String UNKNOWN_BLOCK =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          { "type": "mysteryBlock", "attrs": { "foo": "bar" } }
        ]
      }
      """;

  private static final String UNKNOWN_INLINE =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "paragraph",
            "content": [
              { "type": "text", "text": "Before " },
              { "type": "mysteryInline", "attrs": { "x": "1" } }
            ]
          }
        ]
      }
      """;

  @Test
  void preserve_raw_emits_an_unknown_block_as_a_fenced_json_block() {
    var options =
        ConversionOptions.defaults().withUnknownNodePolicy(UnknownNodePolicy.PRESERVE_RAW);

    var markdown = AdfToMarkdown.with(options).convert(UNKNOWN_BLOCK).body().strip();

    assertThat(markdown)
        .isEqualTo("```json\n{\"type\":\"mysteryBlock\",\"attrs\":{\"foo\":\"bar\"}}\n```");
  }

  @Test
  void preserve_raw_emits_an_unknown_inline_as_a_code_span() {
    var options =
        ConversionOptions.defaults().withUnknownNodePolicy(UnknownNodePolicy.PRESERVE_RAW);

    var markdown = AdfToMarkdown.with(options).convert(UNKNOWN_INLINE).body().strip();

    assertThat(markdown).isEqualTo("Before `{\"type\":\"mysteryInline\",\"attrs\":{\"x\":\"1\"}}`");
  }
}
