package dev.nthings.adf4j.metadata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.nthings.adf4j.ast.MacroParams;
import dev.nthings.adf4j.internal.ContentMetadataRecord;
import dev.nthings.adf4j.internal.DiagnosticRecord;
import dev.nthings.adf4j.internal.Results;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.ResultJson;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/// Document-order maps must survive into portable JSON. {@code Map.copyOf} does not: its
/// iteration order is salted per JVM run.
class StableIterationOrderTests {

  private static final String PARAMETER_ORDER =
      "\"parameters\":{\"root\":\"Docs\",\"depth\":\"2\",\"excerpt\":\"intro\",\"nopanel\":\"true\",\"all\":\"true\"}";

  @Test
  void parameter_maps_keep_source_order_in_portable_json() {
    var parameters = sourceOrder();

    var metadata =
        new ContentMetadataRecord(
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(new PageTreeReference(PageTreeMacro.PAGETREE, "Docs", parameters)),
            List.of(new ExcerptIncludeReference("Page", "intro", parameters)),
            List.of(),
            List.of());

    assertThat(ResultJson.write(new Results.Analyzed(metadata, List.of())))
        .contains(PARAMETER_ORDER);
    assertThat(new MacroParams(parameters).values().keySet())
        .containsExactly("root", "depth", "excerpt", "nopanel", "all");
  }

  @Test
  void diagnostic_details_keep_source_order_in_portable_json() {
    var details = new LinkedHashMap<String, String>();
    details.put("callback", "media");
    details.put("reason", "boom");
    details.put("path", "/content/0");
    var diagnostic =
        new DiagnosticRecord(
            Diagnostic.Code.CALLBACK_FAILED,
            Diagnostic.Impact.NONE,
            "/content/0",
            "failed",
            details,
            null);

    assertThat(ResultJson.write(Results.Analyzed.failed(List.of(diagnostic))))
        .contains(
            "\"details\":{\"callback\":\"media\",\"reason\":\"boom\",\"path\":\"/content/0\"}");
  }

  @Test
  void empty_parameters_stay_empty_and_null_entries_are_rejected() {
    assertThat(new PageTreeReference(PageTreeMacro.PAGETREE, null, Map.of()).parameters())
        .isEmpty();

    var nullValue = new LinkedHashMap<String, String>();
    nullValue.put("root", null);
    assertThatThrownBy(() -> new PageTreeReference(PageTreeMacro.PAGETREE, null, nullValue))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("value");

    var nullKey = new LinkedHashMap<String, String>();
    nullKey.put(null, "x");
    assertThatThrownBy(() -> new PageTreeReference(PageTreeMacro.PAGETREE, null, nullKey))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("key");
  }

  private static LinkedHashMap<String, String> sourceOrder() {
    var parameters = new LinkedHashMap<String, String>();
    parameters.put("root", "Docs");
    parameters.put("depth", "2");
    parameters.put("excerpt", "intro");
    parameters.put("nopanel", "true");
    parameters.put("all", "true");
    return parameters;
  }
}
