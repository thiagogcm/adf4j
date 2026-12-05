package dev.nthings.adf4j.json;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.metadata.ContentMetadata;
import dev.nthings.adf4j.result.AnalysisResult;
import java.util.List;
import org.junit.jupiter.api.Test;

class PortableJsonTests {

  @Test
  void pretty_result_json_uses_lf_newlines() {
    var json = AdfJson.writeResult(new AnalysisResult(ContentMetadata.empty(), List.of()), true);

    assertThat(json).contains("\n").doesNotContain("\r");
  }
}
