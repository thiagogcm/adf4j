package dev.nthings.adf4j.internal.writer;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.ast.Attributes;
import dev.nthings.adf4j.ast.HardBreak;
import dev.nthings.adf4j.ast.Paragraph;
import dev.nthings.adf4j.ast.TableCell;
import java.util.List;
import org.junit.jupiter.api.Test;

class AdfJsonWriterTests {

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
}
