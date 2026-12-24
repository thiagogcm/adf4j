package dev.nthings.adf4j.ast;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.nthings.adf4j.AdfJson;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class UnknownNodeTests {

  @Test
  void type_and_attrs_come_from_the_json() {
    var json = "{ \"type\": \"future\", \"attrs\": {\"size\": 2}, \"text\": \"kept\" }";

    var nodes =
        List.<AdfUnknown>of(UnknownBlock.of(json), UnknownInline.of(json), UnknownMark.of(json));

    assertThat(nodes)
        .allSatisfy(
            node -> {
              assertThat(node.type()).isEqualTo("future");
              assertThat(node.attrs().text("size")).isEqualTo("2");
              assertThat(node.rawJson())
                  .isEqualTo("{\"type\":\"future\",\"attrs\":{\"size\":2},\"text\":\"kept\"}");
            });
  }

  @Test
  void a_built_node_equals_the_one_that_parsing_returns() {
    var future = UnknownBlock.of("{\"type\":\"future\",\"attrs\":{\"ratio\":1.50}}");
    var built = new AdfDocument(1, List.of(future));

    assertThat(AdfJson.parse(AdfJson.write(built)).document()).isEqualTo(built);
  }

  @Test
  void attrs_that_are_not_an_object_stay_in_the_raw_json() {
    var node = UnknownBlock.of("{\"type\":\"future\",\"attrs\":[1]}");

    assertThat(node.attrs()).isEqualTo(Attributes.empty());
    assertThat(node.rawJson()).isEqualTo("{\"type\":\"future\",\"attrs\":[1]}");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "{ not json",
        "[]",
        "\"future\"",
        "{}",
        "{\"type\":\" \"}",
        "{\"type\":\"future\"} trailing"
      })
  void text_without_one_typed_object_is_rejected(String json) {
    assertThatIllegalArgumentException().isThrownBy(() -> UnknownBlock.of(json));
    assertThatIllegalArgumentException().isThrownBy(() -> UnknownInline.of(json));
    assertThatIllegalArgumentException().isThrownBy(() -> UnknownMark.of(json));
  }

  @Test
  void a_type_that_the_library_models_is_rejected() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> UnknownBlock.of("{\"type\":\"tableHeader\"}"))
        .withMessage("The type is a known block: tableHeader");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> UnknownInline.of("{\"type\":\"text\",\"text\":\"x\"}"));
    assertThatIllegalArgumentException().isThrownBy(() -> UnknownMark.of("{\"type\":\"strong\"}"));
  }
}
