package dev.nthings.adf4j.internal.analyze;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.internal.AttachmentInventory;
import dev.nthings.adf4j.metadata.OutlineHeading;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AdfDocumentAnalyzerTests {

  @Test
  void the_outline_and_the_metadata_list_the_same_headings() {
    var facts =
        analyze(
            """
            {"type":"doc","version":1,"content":[
              {"type":"mysteryBlock"},
              {"type":"heading","attrs":{"level":2},"content":[{"type":"text","text":"Title"}]}
            ]}
            """,
            UnknownNodePolicy.SKIP);

    var title = new OutlineHeading(2, "Title", "title");
    assertThat(facts.outline().headingAt("/content/1")).isEqualTo(title);
    assertThat(facts.outline().headings()).containsExactly(title);
    assertThat(facts.metadata().headings()).containsExactly(title);
  }

  @Test
  void heading_labels_follow_the_unknown_node_policy() {
    var json =
        """
        {"type":"doc","version":1,"content":[
          {"type":"heading","attrs":{"level":2},"content":[{"type":"futureInline"}]}
        ]}
        """;

    assertThat(headings(json, UnknownNodePolicy.PLACEHOLDER))
        .extracting(OutlineHeading::text)
        .containsExactly("[Unsupported inline: futureInline]");
    assertThat(headings(json, UnknownNodePolicy.SKIP)).isEmpty();
  }

  private static List<OutlineHeading> headings(String json, UnknownNodePolicy policy) {
    return analyze(json, policy).outline().headings();
  }

  private static DocumentFacts analyze(String json, UnknownNodePolicy policy) {
    return AdfDocumentAnalyzer.analyze(
        AdfJson.parse(json).requireDocument(),
        policy,
        AttachmentInventory.from(null),
        (card, _) -> card.title(),
        Set.of());
  }
}
