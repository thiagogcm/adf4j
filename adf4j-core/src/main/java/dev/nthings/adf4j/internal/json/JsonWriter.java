package dev.nthings.adf4j.internal.json;

import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// Writes the plain values that {@link JsonReader} gives, and `Integer` and `Double` numbers, as
/// JSON.
public final class JsonWriter {

  private static final char[] HEX_DIGITS = "0123456789ABCDEF".toCharArray();

  private JsonWriter() {}

  /// The JSON of `value` on one line, without spaces.
  public static String write(@Nullable Object value) {
    var out = new StringBuilder();
    append(out, value);
    return out.toString();
  }

  /// The JSON of `value` with one member per line, indented by two spaces. Lines end in `\n`.
  public static String writePretty(@Nullable Object value) {
    var out = new StringBuilder();
    appendPretty(out, value, "\n");
    return out.toString();
  }

  /// Appends the JSON of `value` without spaces.
  public static void append(StringBuilder out, @Nullable Object value) {
    switch (value) {
      case Map<?, ?> members -> {
        out.append('{');
        var first = true;
        for (var member : members.entrySet()) {
          if (!first) {
            out.append(',');
          }
          first = false;
          appendString(out, (String) member.getKey());
          out.append(':');
          append(out, member.getValue());
        }
        out.append('}');
      }
      case List<?> elements -> {
        out.append('[');
        for (var i = 0; i < elements.size(); i++) {
          if (i > 0) {
            out.append(',');
          }
          append(out, elements.get(i));
        }
        out.append(']');
      }
      case null, default -> appendScalar(out, value);
    }
  }

  // `newline` is the line end and the indentation of the line that `value` starts on.
  private static void appendPretty(StringBuilder out, @Nullable Object value, String newline) {
    switch (value) {
      case Map<?, ?> members when !members.isEmpty() -> {
        var separator = "{";
        for (var member : members.entrySet()) {
          out.append(separator).append(newline).append("  ");
          appendString(out, (String) member.getKey());
          out.append(" : ");
          appendPretty(out, member.getValue(), newline + "  ");
          separator = ",";
        }
        out.append(newline).append('}');
      }
      case List<?> elements when !elements.isEmpty() -> {
        var separator = "[ ";
        for (var element : elements) {
          out.append(separator);
          appendPretty(out, element, newline);
          separator = ", ";
        }
        out.append(" ]");
      }
      case Map<?, ?> _ -> out.append("{ }");
      case List<?> _ -> out.append("[ ]");
      case null, default -> appendScalar(out, value);
    }
  }

  private static void appendScalar(StringBuilder out, @Nullable Object value) {
    switch (value) {
      case String text -> appendString(out, text);
      case Number _, Boolean _ -> out.append(value);
      case null -> out.append("null");
      default -> throw new IllegalArgumentException("Not a JSON value: " + value.getClass());
    }
  }

  /// Appends `text` as a JSON string, with only the escapes that JSON requires.
  public static void appendString(StringBuilder out, String text) {
    out.append('"');
    var copied = 0;
    for (var i = 0; i < text.length(); i++) {
      var c = text.charAt(i);
      if (c >= ' ' && c != '"' && c != '\\') {
        continue;
      }
      out.append(text, copied, i).append('\\');
      copied = i + 1;
      switch (c) {
        case '"', '\\' -> out.append(c);
        case '\b' -> out.append('b');
        case '\f' -> out.append('f');
        case '\n' -> out.append('n');
        case '\r' -> out.append('r');
        case '\t' -> out.append('t');
        default -> out.append("u00").append(HEX_DIGITS[c >> 4]).append(HEX_DIGITS[c & 15]);
      }
    }
    out.append(text, copied, text.length()).append('"');
  }
}
