package dev.nthings.adf4j.markdown.api;

import static dev.nthings.adf4j.ast.Adf.doc;
import static dev.nthings.adf4j.ast.Adf.paragraph;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import dev.nthings.adf4j.markdown.ConversionOptions;
import dev.nthings.adf4j.markdown.TableFallback;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import dev.nthings.adf4j.result.AdfException;
import dev.nthings.adf4j.result.Diagnostic;
import java.util.List;
import org.junit.jupiter.api.Test;

/// The portable JSON configuration becomes a converter and a document context.
class ConversionOptionsTests {

  @Test
  void blank_configuration_is_the_defaults() {
    for (var json : new String[] {null, "  ", "{}"}) {
      var options = ConversionOptions.fromJson(json);

      assertThat(options.unknownNodes()).isEqualTo(UnknownNodePolicy.PLACEHOLDER);
      assertThat(options.markdown().tableFallback()).isEqualTo(TableFallback.GFM_EMPTY_HEADER);
      assertThat(options.markdown().imageSizeAttributes()).isFalse();
      assertThat(options.markdown().htmlVisualMarks()).isFalse();
      assertThat(options.markdown().collapseHardBreaks()).isFalse();
      assertThat(options.markdown().escapeParentheses()).isFalse();
      assertThat(options.context()).isEqualTo(DocumentContext.empty());
    }
  }

  @Test
  void every_key_of_the_configuration_is_read() {
    var options =
        ConversionOptions.fromJson(
            """
            {
              "unknownNodePolicy": "skip",
              "markdown": {
                "imageSizeAttributes": true,
                "tableFallback": "html",
                "htmlVisualMarks": true,
                "collapseHardBreaks": true,
                "escapeParentheses": true
              },
              "context": {
                "title": "Guide",
                "attachments": [
                  {
                    "fileId": "a",
                    "title": "a.pdf",
                    "mediaType": "application/pdf",
                    "downloadUrl": "files/a.pdf"
                  }
                ]
              }
            }
            """);

    assertThat(options.unknownNodes()).isEqualTo(UnknownNodePolicy.SKIP);
    assertThat(options.markdown().imageSizeAttributes()).isTrue();
    assertThat(options.markdown().tableFallback()).isEqualTo(TableFallback.HTML);
    assertThat(options.markdown().htmlVisualMarks()).isTrue();
    assertThat(options.markdown().collapseHardBreaks()).isTrue();
    assertThat(options.markdown().escapeParentheses()).isTrue();
    assertThat(options.context())
        .isEqualTo(
            DocumentContext.of(
                "Guide",
                List.of(
                    AttachmentEntry.of("a")
                        .withTitle("a.pdf")
                        .withMediaType("application/pdf")
                        .withDownloadUrl("files/a.pdf"))));
  }

  @Test
  void the_configured_converter_takes_the_configured_context() {
    var options =
        ConversionOptions.fromJson(
            """
            {"markdown":{"escapeParentheses":true},"context":{"title":"Guide"}}
            """);
    var document = doc(paragraph("f(x)"));

    var converter = options.toBuilder().build();

    assertThat(converter.convert(document, options.context()).body())
        .isEqualTo("# Guide\n\nf\\(x\\)");
    assertThat(converter.convert(document).body()).isEqualTo("f\\(x\\)");
  }

  @Test
  void invalid_portable_configuration_throws_one_invalid_options_diagnostic() {
    for (var json :
        List.of(
            "{",
            "{\"markdown\":{\"bogus\":true}}",
            "{\"markdown\":{\"unknownNodePolicy\":\"skip\"}}",
            "{\"markdown\":{\"tableFallback\":\"nope\"}}",
            "{\"context\":{\"attachments\":{}}}",
            "{\"context\":{\"attachments\":[{\"fileId\":\" \"}]}}")) {
      assertThatExceptionOfType(AdfException.class)
          .isThrownBy(() -> ConversionOptions.fromJson(json))
          .satisfies(
              failure ->
                  assertThat(failure.diagnostics())
                      .extracting(Diagnostic::code)
                      .containsExactly(Diagnostic.Code.INVALID_OPTIONS));
    }
    assertThatExceptionOfType(AdfException.class)
        .isThrownBy(() -> ConversionOptions.fromJson("{\"markdown\":{\"tableFallback\":\"nope\"}}"))
        .withMessage(
            "Invalid configuration: tableFallback must be one of: html, gfm-promote-first-row,"
                + " gfm-empty-header");
  }
}
