package dev.nthings.adf4j.ast;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import dev.nthings.adf4j.AdfJson;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AttributeAccessorTests {

  @Test
  void a_block_card_among_inlines_keeps_its_type() {
    var document =
        AdfJson.parse(
                """
                {"type": "doc", "version": 1, "content": [{"type": "paragraph", "content": [
                  {"type": "embedCard", "attrs": {"url": "https://e.example"}},
                  {"type": "blockCard", "attrs": {"url": "https://b.example"}}]}]}
                """)
            .requireDocument();

    assertThat(document.content().getFirst().content())
        .hasExactlyElementsOfTypes(EmbedCard.class, BlockCard.class);
  }

  @Test
  void macro_params_flatten_scalars_and_value_envelopes_and_drop_the_rest() {
    var macroParams = new LinkedHashMap<String, Object>();
    macroParams.put("z", "ok");
    macroParams.put("wrapped", Map.of("value", 7));
    macroParams.put("objectNoValue", Map.of("nested", "x"));
    macroParams.put("objectNonScalar", Map.of("value", Map.of("deep", "x")));
    macroParams.put("a", true);
    var attrs = new Attributes(Map.of("parameters", Map.of("macroParams", macroParams)));

    List<AdfExtension> extensions =
        List.of(new Extension(attrs, List.of()), new BodiedExtension(attrs, List.of(), List.of()));

    assertThat(extensions)
        .allSatisfy(
            extension ->
                assertThat(extension.macroParams())
                    .containsExactly(entry("z", "ok"), entry("wrapped", "7"), entry("a", "true")));
  }

  @Test
  void closed_attributes_ignore_case_and_leave_other_values_in_attrs() {
    var upper = new Panel(new Attributes(Map.of("panelType", "Warning")), List.of(), List.of());
    var other = new Panel(new Attributes(Map.of("panelType", "sparkle")), List.of(), List.of());
    var unset = new Panel(Attributes.empty(), List.of(), List.of());

    assertThat(upper.panelType()).isEqualTo(PanelType.WARNING);
    assertThat(other.panelType()).isNull();
    assertThat(other.attrs().text("panelType")).isEqualTo("sparkle");
    assertThat(unset.panelType()).isNull();
  }

  @Test
  void filtered_accessors_hide_off_schema_children_that_content_keeps() {
    var stray = UnknownBlock.of("{\"type\":\"mystery\"}");
    var item = new ListItem(Attributes.empty(), List.of(), List.of());

    var list = new BulletList(Attributes.empty(), List.of(stray, item), List.of());

    assertThat(list.content()).containsExactly(stray, item);
    assertThat(list.items()).containsExactly(item);
  }
}
