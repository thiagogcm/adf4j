package dev.nthings.adf4j.validation;

import static dev.nthings.adf4j.ast.Adf.PanelType;
import static dev.nthings.adf4j.ast.Adf.TextAlign;
import static dev.nthings.adf4j.ast.Adf.alignment;
import static dev.nthings.adf4j.ast.Adf.code;
import static dev.nthings.adf4j.ast.Adf.doc;
import static dev.nthings.adf4j.ast.Adf.link;
import static dev.nthings.adf4j.ast.Adf.panel;
import static dev.nthings.adf4j.ast.Adf.paragraph;
import static dev.nthings.adf4j.ast.Adf.text;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.ast.UnknownBlock;
import dev.nthings.adf4j.result.AdfException;
import dev.nthings.adf4j.result.Diagnostic;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/// Documents validate before submission, and unreadable input reports the parser's errors.
class AdfValidationTests {

  @Test
  void editing_a_parsed_document_can_be_checked_before_submission() {
    var input = AdfJson.write(doc(panel(PanelType.INFO, paragraph("Read this"))));
    var parsed = AdfJson.parse(input).requireDocument();
    var edited = parsed.append(paragraph("Reviewed"));
    assertThat(AdfValidation.validate(edited).isSuccess()).isTrue();

    var invalid =
        doc(panel(PanelType.INFO, paragraph("Read this").withMarks(alignment(TextAlign.CENTER))));
    var json = AdfJson.write(invalid);
    // The parser must preserve imported data, even when a product would reject it.
    assertThat(AdfJson.write(AdfJson.parse(json).requireDocument())).isEqualTo(json);
    var validation = AdfValidation.validate(json);
    assertThat(validation.isSuccess()).isFalse();
    assertThat(validation.diagnostics())
        .anySatisfy(d -> assertThat(d.path()).isEqualTo("/content/0/content/0/marks"));
    assertThatThrownBy(() -> AdfValidation.requireValid(invalid)).isInstanceOf(AdfException.class);
  }

  @Test
  void a_code_mark_may_combine_with_a_link() {
    var document = doc(paragraph(text("code", code(), link("https://example.com"))));

    assertThat(AdfValidation.validate(document).isSuccess()).isTrue();
    assertThat(AdfValidation.requireValid(document)).isSameAs(document);
  }

  @Test
  void requiring_valid_json_returns_the_parsed_document_or_throws_what_validate_reports() {
    var valid = AdfJson.write(doc(paragraph("Read this")));
    var invalid =
        AdfJson.write(
            doc(
                panel(
                    PanelType.INFO,
                    paragraph("Read this").withMarks(alignment(TextAlign.CENTER)))));

    assertThat(AdfValidation.requireValid(valid)).isEqualTo(AdfJson.parse(valid).document());
    for (var json : new String[] {invalid, "{ not json", " ", null}) {
      assertThatThrownBy(() -> AdfValidation.requireValid(json))
          .isInstanceOfSatisfying(
              AdfException.class,
              failure ->
                  assertThat(failure.diagnostics())
                      .isNotEmpty()
                      .extracting(Diagnostic::code)
                      .isEqualTo(
                          AdfValidation.validate(json).diagnostics().stream()
                              .map(Diagnostic::code)
                              .toList()));
    }
  }

  @Test
  void a_successful_validation_returns_itself() {
    var validation = AdfValidation.validate(AdfJson.write(doc(paragraph("Read this"))));

    assertThat(validation.requireSuccess()).isSameAs(validation);
  }

  @Test
  void an_unknown_node_that_is_not_json_is_a_validation_failure() {
    var document = new AdfDocument(1, List.of(new UnknownBlock("mystery", "{ not json")));

    var validation = AdfValidation.validate(document);

    assertThat(validation.isSuccess()).isFalse();
    assertThat(validation.diagnostics())
        .extracting(Diagnostic::code, Diagnostic::details)
        .containsExactly(tuple(Diagnostic.Code.INVALID_JSON, Map.of("type", "mystery")));
    assertThatThrownBy(() -> AdfJson.write(document))
        .isInstanceOfSatisfying(
            AdfException.class,
            failure ->
                assertThat(failure.diagnostics())
                    .extracting(Diagnostic::code)
                    .containsExactly(Diagnostic.Code.INVALID_JSON));
  }

  @Test
  void unreadable_input_reports_the_parse_errors() {
    for (var missing : new String[] {null, ""}) {
      assertThat(AdfValidation.validate(missing).diagnostics())
          .extracting(Diagnostic::code)
          .containsExactly(Diagnostic.Code.EMPTY_INPUT);
    }
    assertThat(AdfValidation.validate("{ not json").diagnostics())
        .extracting(Diagnostic::code)
        .containsExactly(Diagnostic.Code.INVALID_JSON);
    assertThat(
            AdfValidation.validate("{\"type\":\"paragraph\",\"version\":1,\"content\":[]}")
                .diagnostics())
        .extracting(Diagnostic::code)
        .containsExactly(Diagnostic.Code.INVALID_ROOT_NODE);
  }
}
