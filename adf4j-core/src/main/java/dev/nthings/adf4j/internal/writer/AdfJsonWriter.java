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
import dev.nthings.adf4j.internal.json.JsonWriter;

/// Writes an {@link AdfDocument} as ADF JSON. Empty `attrs` and `marks` are omitted; containers
/// always write `content`, which several nodes require.
public final class AdfJsonWriter {

  private AdfJsonWriter() {}

  public static String write(AdfDocument document) {
    var json = new StringBuilder();
    write(document, json);
    return json.toString();
  }

  private static void write(AdfNode node, StringBuilder out) {
    if (node instanceof AdfUnknown unknown) {
      out.append(unknown.rawJson());
      return;
    }
    writeType(node.type(), out);
    switch (node) {
      case AdfDocument document -> out.append(",\"version\":").append(document.version());
      case Text text -> {
        out.append(",\"text\":");
        JsonWriter.appendString(out, text.text());
      }
      default -> {}
    }
    writeAttrs(node.attrs(), out);
    if (isContainer(node)) {
      out.append(",\"content\":[");
      var separator = "";
      for (var child : node.content()) {
        out.append(separator);
        write(child, out);
        separator = ",";
      }
      out.append(']');
    }
    if (!node.marks().isEmpty()) {
      out.append(",\"marks\":[");
      var separator = "";
      for (var mark : node.marks()) {
        out.append(separator);
        write(mark, out);
        separator = ",";
      }
      out.append(']');
    }
    out.append('}');
  }

  private static void write(AdfMark mark, StringBuilder out) {
    if (mark instanceof AdfUnknown unknown) {
      out.append(unknown.rawJson());
      return;
    }
    writeType(mark.type(), out);
    writeAttrs(mark.attrs(), out);
    out.append('}');
  }

  private static void writeType(String type, StringBuilder out) {
    out.append("{\"type\":");
    JsonWriter.appendString(out, type);
  }

  private static void writeAttrs(Attributes attrs, StringBuilder out) {
    if (!attrs.isEmpty()) {
      out.append(",\"attrs\":");
      JsonWriter.append(out, attrs.values());
    }
  }

  private static boolean isContainer(AdfNode node) {
    return switch (node) {
      case AdfInline _, Extension _, Media _, Rule _, SyncBlock _ -> false;
      default -> true;
    };
  }
}
