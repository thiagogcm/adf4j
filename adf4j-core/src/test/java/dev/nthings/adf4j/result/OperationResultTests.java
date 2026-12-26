package dev.nthings.adf4j.result;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.internal.DiagnosticRecord;
import dev.nthings.adf4j.result.Diagnostic.Code;
import java.util.List;
import org.junit.jupiter.api.Test;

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
}
