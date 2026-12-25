package dev.nthings.adf4j.internal.writer;

import static dev.nthings.adf4j.testing.AdfJsonComparison.canonical;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.ast.Attributes;
import dev.nthings.adf4j.ast.HardBreak;
import dev.nthings.adf4j.ast.Paragraph;
import dev.nthings.adf4j.ast.Strong;
import dev.nthings.adf4j.ast.TableCell;
import dev.nthings.adf4j.ast.Text;
import dev.nthings.adf4j.ast.UnknownBlock;
import dev.nthings.adf4j.ast.UnknownInline;
import dev.nthings.adf4j.ast.UnknownMark;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AdfJsonWriterTests {

  @Test
  void writes_type_attrs_content_and_marks_omitting_empty_attrs_and_marks() {
    var text = new Text("hi", List.of(new Strong(Attributes.empty())));
    var document =
        new AdfDocument(
            1, List.of(new Paragraph(new Attributes(Map.of("a", 1)), List.of(text), List.of())));

    assertThat(AdfJsonWriter.write(document, false))
        .isEqualTo(
            "{\"type\":\"doc\",\"version\":1,\"content\":[{\"type\":\"paragraph\","
                + "\"attrs\":{\"a\":1},\"content\":[{\"type\":\"text\",\"text\":\"hi\","
                + "\"marks\":[{\"type\":\"strong\"}]}]}]}");
  }

  @Test
  void a_container_always_writes_content_and_a_leaf_never_does() {
    var document =
        new AdfDocument(
            2,
            List.of(
                new TableCell(true, Attributes.empty(), List.of(), List.of()),
                new Paragraph(
                    Attributes.empty(),
                    List.of(new HardBreak(Attributes.empty(), List.of())),
                    List.of())));

    assertThat(AdfJsonWriter.write(document, false))
        .isEqualTo(
            "{\"type\":\"doc\",\"version\":2,\"content\":[{\"type\":\"tableHeader\",\"content\":[]},"
                + "{\"type\":\"paragraph\",\"content\":[{\"type\":\"hardBreak\"}]}]}");
  }

  @Test
  void every_attribute_value_type_keeps_its_json_type() {
    var attrs =
        new Attributes(
            Map.of(
                "long",
                5,
                "big",
                new BigInteger("99999999999999999999999"),
                "double",
                1.5,
                "decimal",
                new BigDecimal("1.2345678901234567890123456"),
                "bool",
                true,
                "nested",
                Map.of("list", Arrays.asList("x", null, 1))));
    var document = new AdfDocument(1, List.of(new Paragraph(attrs, List.of(), List.of())));

    // Map.of iterates in a per-JVM order, so compare key-order-insensitively.
    assertThat(canonical(AdfJsonWriter.write(document, false)))
        .isEqualTo(
            canonical(
                """
                {"type": "doc", "version": 1, "content": [{"type": "paragraph", "attrs": {
                  "long": 5, "big": 99999999999999999999999, "double": 1.5,
                  "decimal": 1.2345678901234567890123456, "bool": true,
                  "nested": {"list": ["x", null, 1]}}}]}
                """));
  }

  @Test
  void unknown_nodes_and_marks_write_their_raw_json() {
    var inline = new Text("x", List.of(UnknownMark.of("{\"type\":\"m\",\"a\":1}")));
    var document =
        new AdfDocument(
            1,
            List.of(
                UnknownBlock.of("{\"type\":\"b\",\"x\":[1]}"),
                new Paragraph(
                    Attributes.empty(),
                    List.of(inline, UnknownInline.of("{\"type\":\"i\"}")),
                    List.of())));

    assertThat(AdfJsonWriter.write(document, false))
        .isEqualTo(
            "{\"type\":\"doc\",\"version\":1,\"content\":[{\"type\":\"b\",\"x\":[1]},{\"type\":\"paragraph\",\"content\":[{\"type\":\"text\",\"text\":\"x\",\"marks\":[{\"type\":\"m\",\"a\":1}]},{\"type\":\"i\"}]}]}");
  }

  @Test
  void pretty_json_indents_known_and_unknown_nodes() {
    var document =
        new AdfDocument(
            1,
            List.of(
                UnknownBlock.of("{\"type\":\"b\",\"x\":[1]}"),
                new Paragraph(Attributes.empty(), List.of(), List.of())));

    assertThat(AdfJsonWriter.write(document, true))
        .isEqualTo(
            """
            {
              "type" : "doc",
              "version" : 1,
              "content" : [ {
                "type" : "b",
                "x" : [ 1 ]
              }, {
                "type" : "paragraph",
                "content" : [ ]
              } ]
            }""");
  }
}
