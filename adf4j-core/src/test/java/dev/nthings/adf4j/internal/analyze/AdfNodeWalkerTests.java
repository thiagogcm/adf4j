package dev.nthings.adf4j.internal.analyze;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.ast.Attributes;
import dev.nthings.adf4j.ast.BlockCard;
import dev.nthings.adf4j.ast.BodiedExtension;
import dev.nthings.adf4j.ast.BodiedSyncBlock;
import dev.nthings.adf4j.ast.ExtensionFrame;
import dev.nthings.adf4j.ast.Paragraph;
import dev.nthings.adf4j.ast.Text;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class AdfNodeWalkerTests {

  @Test
  void walk_visits_bodied_extension_and_bodied_sync_block_children_in_document_order() {
    var document =
        new AdfDocument(
            1,
            List.of(
                new BodiedExtension(
                    Attributes.empty(),
                    List.of(
                        new ExtensionFrame(
                            Attributes.empty(), List.of(paragraph("extension body")), List.of())),
                    List.of()),
                new BodiedSyncBlock(
                    Attributes.empty(), List.of(paragraph("synced body")), List.of()),
                new BlockCard(Attributes.empty(), List.of())));
    var visited = new ArrayList<String>();

    AdfNodeWalker.walk(
        document,
        (node, path) ->
            visited.add(
                path
                    + " "
                    + node.getClass().getSimpleName()
                    + (node instanceof Text text ? ":" + text.text() : "")));

    assertThat(visited)
        .containsExactly(
            "/content/0 BodiedExtension",
            "/content/0/content/0 ExtensionFrame",
            "/content/0/content/0/content/0 Paragraph",
            "/content/0/content/0/content/0/content/0 Text:extension body",
            "/content/1 BodiedSyncBlock",
            "/content/1/content/0 Paragraph",
            "/content/1/content/0/content/0 Text:synced body",
            "/content/2 BlockCard");
  }

  private static Paragraph paragraph(String text) {
    return new Paragraph(Attributes.empty(), List.of(new Text(text, List.of())), List.of());
  }
}
