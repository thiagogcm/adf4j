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
import dev.nthings.adf4j.internal.json.JsonReader;
import dev.nthings.adf4j.internal.json.JsonWriter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// Writes an {@link AdfDocument} as ADF JSON. Empty `attrs` and `marks` are omitted; containers
/// always write `content`, which several nodes require.
public final class AdfJsonWriter {

  private AdfJsonWriter() {}

  public static String write(AdfDocument document, boolean pretty) {
    if (pretty) {
      return JsonWriter.writePretty(json(document));
    }
    var out = new StringBuilder(256);
    appendCompact(out, document);
    return out.toString();
  }

  /// The plain values of the JSON that {@link #write} writes.
  public static @Nullable Object tree(AdfDocument document) {
    return json(document);
  }

  // Without the plain values in between, this takes half the time. Its shape is that of `json`.
  private static void appendCompact(StringBuilder out, AdfNode node) {
    if (node instanceof AdfUnknown unknown) {
      out.append(unknown.rawJson());
      return;
    }
    out.append("{\"type\":");
    JsonWriter.appendString(out, node.type());
    switch (node) {
      case AdfDocument document -> out.append(",\"version\":").append(document.version());
      case Text text -> {
        out.append(",\"text\":");
        JsonWriter.appendString(out, text.text());
      }
      default -> {}
    }
    var attrs = node.attrs();
    if (!attrs.isEmpty()) {
      out.append(",\"attrs\":");
      JsonWriter.append(out, attrs.values());
    }
    if (isContainer(node)) {
      out.append(",\"content\":[");
      var content = node.content();
      for (var i = 0; i < content.size(); i++) {
        if (i > 0) {
          out.append(',');
        }
        appendCompact(out, content.get(i));
      }
      out.append(']');
    }
    var marks = node.marks();
    if (!marks.isEmpty()) {
      out.append(",\"marks\":[");
      for (var i = 0; i < marks.size(); i++) {
        if (i > 0) {
          out.append(',');
        }
        appendCompact(out, marks.get(i));
      }
      out.append(']');
    }
    out.append('}');
  }

  private static void appendCompact(StringBuilder out, AdfMark mark) {
    if (mark instanceof AdfUnknown unknown) {
      out.append(unknown.rawJson());
      return;
    }
    out.append("{\"type\":");
    JsonWriter.appendString(out, mark.type());
    var attrs = mark.attrs();
    if (!attrs.isEmpty()) {
      out.append(",\"attrs\":");
      JsonWriter.append(out, attrs.values());
    }
    out.append('}');
  }

  private static @Nullable Object json(AdfNode node) {
    if (node instanceof AdfUnknown unknown) {
      return JsonReader.read(unknown.rawJson());
    }
    var members = new LinkedHashMap<String, @Nullable Object>();
    members.put("type", node.type());
    switch (node) {
      case AdfDocument document -> members.put("version", document.version());
      case Text text -> members.put("text", text.text());
      default -> {}
    }
    putAttrs(members, node.attrs());
    if (isContainer(node)) {
      members.put("content", list(node.content(), AdfJsonWriter::json));
    }
    if (!node.marks().isEmpty()) {
      members.put("marks", list(node.marks(), AdfJsonWriter::json));
    }
    return members;
  }

  private static @Nullable Object json(AdfMark mark) {
    if (mark instanceof AdfUnknown unknown) {
      return JsonReader.read(unknown.rawJson());
    }
    var members = new LinkedHashMap<String, @Nullable Object>();
    members.put("type", mark.type());
    putAttrs(members, mark.attrs());
    return members;
  }

  private static void putAttrs(Map<String, @Nullable Object> members, Attributes attrs) {
    if (!attrs.isEmpty()) {
      members.put("attrs", attrs.values());
    }
  }

  private static <T> List<@Nullable Object> list(
      List<? extends T> values, Function<T, @Nullable Object> json) {
    var elements = new ArrayList<@Nullable Object>(values.size());
    for (var value : values) {
      elements.add(json.apply(value));
    }
    return elements;
  }

  private static boolean isContainer(AdfNode node) {
    return switch (node) {
      case AdfInline _, Extension _, Media _, Rule _, SyncBlock _ -> false;
      default -> true;
    };
  }
}
