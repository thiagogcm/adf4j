package dev.nthings.adf4j.result;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.nthings.adf4j.AdfJson;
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
    assertThatThrownBy(groups::clear).isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void a_clean_result_has_no_groups() {
    var result = AdfJson.parse("{\"type\": \"doc\", \"version\": 1, \"content\": []}");

    assertThat(result.diagnosticsByCode()).isEmpty();
  }
}
