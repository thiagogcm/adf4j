package dev.nthings.adf4j.result;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.ast.Adf;
import dev.nthings.adf4j.internal.DiagnosticRecord;
import dev.nthings.adf4j.internal.Results;
import dev.nthings.adf4j.result.Diagnostic.Code;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/// What every operation result offers over its diagnostics.
class OperationResultTests {

  @Test
  void diagnostics_group_by_code_in_first_seen_order() {
    var result =
        AdfJson.parse(
            """
            {"type": "doc", "version": 2, "stray": 1, "content": [null, 7]}
            """);

    var groups = result.diagnosticsByCode();

    assertThat(groups.keySet()).containsExactly(Code.UNSUPPORTED_VERSION, Code.UNPRESERVED_JSON);
    assertThat(groups.get(Code.UNPRESERVED_JSON))
        .extracting(Diagnostic::path)
        .containsExactly("/stray", "/content/0", "/content/1");
    assertThat(groups.values().stream().flatMap(List::stream))
        .containsExactlyElementsOf(result.diagnostics());
    assertThatThrownBy(groups::clear).isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void a_clean_result_has_no_groups() {
    var result = AdfJson.parse("{\"type\": \"doc\", \"version\": 1, \"content\": []}");

    assertThat(result.diagnosticsByCode()).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "not json",
        "[]",
        "{\"type\": \"doc\", \"version\": 1}",
        "{\"type\": \"doc\", \"version\": 2, \"content\": [null]}",
        "{\"type\": \"doc\", \"version\": 1, \"content\": []}"
      })
  void a_parse_has_a_document_exactly_when_it_succeeds(String json) {
    var result = AdfJson.parse(json);

    assertThat(result.document() != null).isEqualTo(result.isSuccess());
  }

  @Test
  void a_parse_cannot_hold_both_a_document_and_an_error_or_neither() {
    var error = DiagnosticRecord.of(Code.INVALID_JSON, "", "broken");

    assertThatThrownBy(() -> new Results.Parsed(null, List.of()))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> new Results.Parsed(Adf.doc(), List.of(error)))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void a_failure_that_came_as_an_exception_becomes_a_failed_result() {
    var error = DiagnosticRecord.of(Code.INVALID_OPTIONS, "/markdown", "broken");

    var result = AnalysisResult.failed(new AdfException(List.of(error)));

    assertThat(result.isSuccess()).isFalse();
    assertThat(result.diagnostics()).containsExactly(error);
    assertThat(result.metadata().pages()).isEmpty();
  }

  @Test
  void an_error_message_says_what_failed_where_and_how_many_more_there_are() {
    var one = AdfJson.parse("{\"type\": \"doc\", \"version\": 1}");
    var two = AdfJson.parse("{\"type\": \"page\", \"version\": 1}");

    assertThat(one.errorMessage())
        .isEqualTo("INVALID_CONTENT at /content: ADF root must contain array field 'content'.");
    assertThat(two.errorMessage())
        .isEqualTo(
            "INVALID_ROOT_NODE at /type: ADF root node must have type 'doc'. (first of 2 errors)");
    assertThatThrownBy(two::requireSuccess)
        .isInstanceOf(AdfException.class)
        .hasMessage(two.errorMessage());
  }

  @Test
  void a_success_has_no_error_message_even_with_warnings() {
    var result = AdfJson.parse("{\"type\": \"doc\", \"version\": 2, \"content\": []}");

    assertThat(result.hasWarnings()).isTrue();
    assertThat(result.errorMessage()).isNull();
  }

  @Test
  void a_diagnostic_prints_as_one_line_for_a_log() {
    assertThat(DiagnosticRecord.of(Code.UNPRESERVED_JSON, "/content/0", "Null dropped."))
        .hasToString("[WARNING] UNPRESERVED_JSON at /content/0: Null dropped.");
    assertThat(DiagnosticRecord.of(Code.INVALID_JSON, "", "broken"))
        .hasToString("[ERROR] INVALID_JSON: broken");
  }

  @Test
  void an_exception_needs_an_error() {
    var warning = DiagnosticRecord.of(Code.UNSUPPORTED_VERSION, "", "newer");

    assertThatThrownBy(() -> new AdfException(List.of(warning)))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
