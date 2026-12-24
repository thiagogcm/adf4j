package dev.nthings.adf4j.internal.writer;

import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.ast.AdfInline;
import dev.nthings.adf4j.ast.AdfMark;
import dev.nthings.adf4j.ast.AdfNode;
import dev.nthings.adf4j.ast.AdfUnknown;
import dev.nthings.adf4j.ast.Attributes;
import dev.nthings.adf4j.ast.Extension;
import dev.nthings.adf4j.ast.Media;
import dev.nthings.adf4j.ast.Rule;
import dev.nthings.adf4j.ast.SyncBlock;
import dev.nthings.adf4j.ast.Text;
import java.io.StringWriter;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.json.JsonMapper;

/// Writes an {@link AdfDocument} as ADF JSON. Empty `attrs` and `marks` are omitted; containers
/// always write `content`, which several nodes require.
public final class AdfJsonWriter {

  private AdfJsonWriter() {}

  public static String write(AdfDocument document) {
    var json = new StringWriter();
    try (var out = JsonMapper.shared().createGenerator(json)) {
      write(document, out);
    }
    return json.toString();
  }

  private static void write(AdfNode node, JsonGenerator out) {
    if (node instanceof AdfUnknown unknown) {
      out.writeRawValue(unknown.rawJson());
      return;
    }
    out.writeStartObject();
    out.writeStringProperty("type", node.type());
    switch (node) {
      case AdfDocument document -> out.writeNumberProperty("version", document.version());
      case Text text -> out.writeStringProperty("text", text.text());
      default -> {}
    }
    writeAttrs(node.attrs(), out);
    if (isContainer(node)) {
      out.writeArrayPropertyStart("content");
      node.content().forEach(child -> write(child, out));
      out.writeEndArray();
    }
    if (!node.marks().isEmpty()) {
      out.writeArrayPropertyStart("marks");
      node.marks().forEach(mark -> write(mark, out));
      out.writeEndArray();
    }
    out.writeEndObject();
  }

  private static void write(AdfMark mark, JsonGenerator out) {
    if (mark instanceof AdfUnknown unknown) {
      out.writeRawValue(unknown.rawJson());
      return;
    }
    out.writeStartObject();
    out.writeStringProperty("type", mark.type());
    writeAttrs(mark.attrs(), out);
    out.writeEndObject();
  }

  private static void writeAttrs(Attributes attrs, JsonGenerator out) {
    if (!attrs.isEmpty()) {
      out.writePOJOProperty("attrs", attrs.values());
    }
  }

  private static boolean isContainer(AdfNode node) {
    return switch (node) {
      case AdfInline _, Extension _, Media _, Rule _, SyncBlock _ -> false;
      default -> true;
    };
  }
}
