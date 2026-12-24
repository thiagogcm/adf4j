package dev.nthings.adf4j.internal.engine;

import static dev.nthings.adf4j.ast.Adf.doc;
import static dev.nthings.adf4j.ast.Adf.heading;
import static dev.nthings.adf4j.ast.Adf.paragraph;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import dev.nthings.adf4j.ast.UnknownBlock;
import dev.nthings.adf4j.internal.Results;
import dev.nthings.adf4j.internal.render.AdfDocumentRenderer;
import dev.nthings.adf4j.internal.resource.ResourceResolvers;
import dev.nthings.adf4j.metadata.ContentMetadata;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import dev.nthings.adf4j.result.ConversionResult;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.ResultJson;
import dev.nthings.adf4j.result.UnresolvedResource;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/// `AdfPipeline` and `ResultJson` accept non-Markdown renderer backends.
class AdfPipelineTests {

  private record CustomResult(
      String body,
      ContentMetadata metadata,
      List<Diagnostic> diagnostics,
      List<UnresolvedResource> unresolved)
      implements ConversionResult {}

  @Test
  void custom_renderer_shares_pipeline_analysis_and_json_serialization() {
    AdfDocumentRenderer htmlStub =
        (document, env) -> {
          var firstHeading = env.headingOutline().headings().getFirst();
          return "<h%d id=\"%s\">%s</h%d>"
              .formatted(
                  firstHeading.level(),
                  firstHeading.anchor(),
                  firstHeading.text(),
                  firstHeading.level());
        };

    var document = doc(heading(2, "Overview"), paragraph("Body"));
    var result =
        AdfPipeline.render(
            new Results.Parsed(document, List.of()),
            DocumentContext.empty(),
            UnknownNodePolicy.PLACEHOLDER,
            ResourceResolvers.none(),
            htmlStub,
            CustomResult::new);

    assertThat(result.isSuccess()).isTrue();
    assertThat(result.requireSuccess().body()).isEqualTo("<h2 id=\"overview\">Overview</h2>");
    assertThat(result.metadata().headings()).hasSize(1);

    var json = JsonMapper.builder().build().readTree(ResultJson.write(result));
    assertThat(json.get("ok").asBoolean()).isTrue();
    assertThat(json.get("body").asString()).isEqualTo("<h2 id=\"overview\">Overview</h2>");
    assertThat(json.get("metadata").get("headings").get(0).get("anchor").asString())
        .isEqualTo("overview");
  }

  @Test
  void a_rejected_node_fails_the_conversion_without_stopping_it() {
    var first = UnknownBlock.of("{\"type\": \"mystery\"}");
    var second = UnknownBlock.of("{\"type\": \"enigma\"}");
    AdfDocumentRenderer renderer =
        (_, env) -> {
          env.events().unknownNode(first, "/content/0");
          env.events().layoutFlattened("/content/1", 2);
          env.events().droppedChild(second, doc(), "/content/2");
          return "discarded";
        };

    var result =
        AdfPipeline.render(
            new Results.Parsed(doc(), List.of()),
            DocumentContext.empty(),
            UnknownNodePolicy.FAIL,
            ResourceResolvers.none(),
            renderer,
            CustomResult::new);

    assertThat(result.isSuccess()).isFalse();
    assertThat(result.body()).isEmpty();
    assertThat(result.diagnostics())
        .extracting(Diagnostic::code, Diagnostic::path)
        .containsExactly(
            tuple(Diagnostic.Code.UNKNOWN_NODE_REJECTED, "/content/0"),
            tuple(Diagnostic.Code.UNKNOWN_NODE_REJECTED, "/content/2"));
  }
}
