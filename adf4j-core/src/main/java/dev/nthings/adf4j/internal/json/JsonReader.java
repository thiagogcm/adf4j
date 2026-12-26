package dev.nthings.adf4j.internal.json;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// Reads JSON (RFC 8259) into plain Java values: a `Map` in source order, a `List`, `String`,
/// `Boolean`, `Long`, `BigInteger` beyond `long`, `BigDecimal` for a number with a fraction or an
/// exponent, and `null`. The last of several equal keys wins.
///
/// This is our own reader because a general one is most of the size of the WASM module, and the
/// size sets how long the module takes to load.
public final class JsonReader {

  // Caps nesting: a deep payload fails as unreadable instead of overflowing the stack.
  // Every phase recurses per level. ~2 JSON levels per ADF block: 100 admits ~50 nested blocks.
  private static final int MAX_NESTING_DEPTH = 100;

  // Reading a number takes quadratic time in its digits.
  private static final int MAX_NUMBER_LENGTH = 1000;

  // A power of two.
  private static final int KNOWN_NAMES = 256;

  private final char[] text;
  private int position;
  private int depth;

  // The names read so far, by hash. ADF repeats a few names thousands of times.
  private final @Nullable String[] names = new String[KNOWN_NAMES];

  private JsonReader(String json) {
    text = json.toCharArray();
  }

  /// Whether `value` is nested too deeply to be read back from its JSON.
  public static boolean isTooDeep(@Nullable Object value) {
    return isDeeperThan(MAX_NESTING_DEPTH, value);
  }

  private static boolean isDeeperThan(int levels, @Nullable Object value) {
    var elements =
        switch (value) {
          case Map<?, ?> members -> members.values();
          case List<?> list -> list;
          case null, default -> null;
        };
    if (elements == null) {
      return false;
    }
    if (levels == 0) {
      return true;
    }
    for (var element : elements) {
      if (isDeeperThan(levels - 1, element)) {
        return true;
      }
    }
    return false;
  }

  /// Throws {@link JsonException} for anything but one JSON value.
  public static @Nullable Object read(String json) {
    var reader = new JsonReader(json);
    var value = reader.value();
    reader.skipWhitespace();
    if (reader.position < reader.text.length) {
      throw reader.unreadable("Unexpected text after the value");
    }
    return value;
  }

  private @Nullable Object value() {
    return switch (token()) {
      case '{' -> object();
      case '[' -> array();
      case '"' -> string();
      case 't' -> literal("true", true);
      case 'f' -> literal("false", false);
      case 'n' -> literal("null", null);
      default -> number();
    };
  }

  private Map<String, @Nullable Object> object() {
    open();
    var members = new LinkedHashMap<String, @Nullable Object>();
    if (token() != '}') {
      do {
        if (token() != '"') {
          throw unreadable("Expected a name in double quotes");
        }
        var name = name();
        if (token() != ':') {
          throw unreadable("Expected ':' after a name");
        }
        position++;
        members.put(name, value());
      } while (hasNext('}'));
    }
    close();
    return members;
  }

  private List<@Nullable Object> array() {
    open();
    var elements = new ArrayList<@Nullable Object>();
    if (token() != ']') {
      do {
        elements.add(value());
      } while (hasNext(']'));
    }
    close();
    return elements;
  }

  private void open() {
    if (++depth > MAX_NESTING_DEPTH) {
      throw unreadable("More than " + MAX_NESTING_DEPTH + " levels of nesting");
    }
    position++;
  }

  private void close() {
    depth--;
    position++;
  }

  // Whether a comma announces another element. Otherwise the container ends here, with `end`.
  private boolean hasNext(char end) {
    var c = token();
    if (c == ',') {
      position++;
      return true;
    }
    if (c != end) {
      throw unreadable("Expected ',' or '" + end + "'");
    }
    return false;
  }

  private @Nullable Object literal(String literal, @Nullable Object value) {
    for (var i = 0; i < literal.length(); i++, position++) {
      if (position == text.length || text[position] != literal.charAt(i)) {
        throw unreadable("Expected a value");
      }
    }
    return value;
  }

  private Object number() {
    var start = position;
    if (text[position] == '-') {
      position++;
    }
    var digits = position;
    skipDigits(start == position ? "Expected a value" : "Expected a digit");
    if (text[digits] == '0' && position - digits > 1) {
      position = digits;
      throw unreadable("Number with a leading zero");
    }
    var whole = true;
    if (at('.')) {
      whole = false;
      position++;
      skipDigits("Expected a digit");
    }
    if (at('e') || at('E')) {
      whole = false;
      position++;
      if (at('+') || at('-')) {
        position++;
      }
      skipDigits("Expected a digit");
    }
    var length = position - start;
    if (length > MAX_NUMBER_LENGTH) {
      position = start;
      throw unreadable("Number with more than " + MAX_NUMBER_LENGTH + " characters");
    }
    if (whole) {
      return integer(new String(text, start, length));
    }
    try {
      return new BigDecimal(text, start, length);
    } catch (NumberFormatException _) {
      position = start;
      throw unreadable("Number with an exponent out of range");
    }
  }

  private static Number integer(String number) {
    if (number.length() <= 18) {
      return Long.parseLong(number);
    }
    var value = new BigInteger(number);
    return value.bitLength() < Long.SIZE ? (Number) value.longValue() : value;
  }

  private void skipDigits(String problem) {
    var start = position;
    while (position < text.length && text[position] >= '0' && text[position] <= '9') {
      position++;
    }
    if (position == start) {
      throw unreadable(problem);
    }
  }

  private boolean at(char c) {
    return position < text.length && text[position] == c;
  }

  private String name() {
    var hash = 0;
    for (var i = position + 1; i < text.length; i++) {
      var c = text[i];
      if (c == '\\' || c < ' ') {
        break;
      }
      if (c == '"') {
        var slot = (hash ^ hash >>> 8) & KNOWN_NAMES - 1;
        var known = names[slot];
        if (known != null && isAt(known, position + 1, i)) {
          position = i + 1;
          return known;
        }
        var name = new String(text, position + 1, i - position - 1);
        position = i + 1;
        return names[slot] = name;
      }
      hash = 31 * hash + c;
    }
    return string();
  }

  private boolean isAt(String name, int start, int end) {
    if (name.length() != end - start) {
      return false;
    }
    for (var i = 0; i < name.length(); i++) {
      if (name.charAt(i) != text[start + i]) {
        return false;
      }
    }
    return true;
  }

  private String string() {
    var start = ++position;
    for (; position < text.length; position++) {
      var c = text[position];
      if (c == '"') {
        return new String(text, start, position++ - start);
      }
      if (c == '\\') {
        return unescaped(start);
      }
      checkStringCharacter(c);
    }
    throw unreadable("Unexpected end of the text in a string");
  }

  // The string from `start`, whose first escape is at `position`.
  private String unescaped(int start) {
    var result = new StringBuilder();
    var copied = start;
    while (position < text.length) {
      var c = text[position];
      if (c == '"') {
        return result.append(text, copied, position++ - copied).toString();
      }
      if (c == '\\') {
        result.append(text, copied, position - copied);
        position++;
        result.append(escape());
        copied = position;
      } else {
        checkStringCharacter(c);
        position++;
      }
    }
    throw unreadable("Unexpected end of the text in a string");
  }

  private void checkStringCharacter(char c) {
    if (c < ' ') {
      throw unreadable("Unescaped control character in a string");
    }
  }

  // The character of the escape after a backslash.
  private char escape() {
    var c = position < text.length ? text[position] : '\0';
    var unescaped =
        switch (c) {
          case '"', '\\', '/' -> c;
          case 'b' -> '\b';
          case 'f' -> '\f';
          case 'n' -> '\n';
          case 'r' -> '\r';
          case 't' -> '\t';
          case 'u' -> hexadecimal();
          default -> throw unreadable("Unknown escape in a string");
        };
    position++;
    return unescaped;
  }

  // Ends at the last of the four digits.
  private char hexadecimal() {
    var value = 0;
    for (var i = 0; i < 4; i++) {
      position++;
      var c = position < text.length ? text[position] : '\0';
      var digit = c < 128 ? Character.digit(c, 16) : -1;
      if (digit < 0) {
        throw unreadable("Expected four hexadecimal digits");
      }
      value = value << 4 | digit;
    }
    return (char) value;
  }

  // The next character that is not whitespace.
  private char token() {
    skipWhitespace();
    if (position == text.length) {
      throw unreadable("Unexpected end of the text");
    }
    return text[position];
  }

  private void skipWhitespace() {
    while (position < text.length) {
      var c = text[position];
      if (c != ' ' && c != '\n' && c != '\r' && c != '\t') {
        return;
      }
      position++;
    }
  }

  private JsonException unreadable(String problem) {
    var line = 1;
    var lineStart = 0;
    for (var i = 0; i < position; i++) {
      var c = text[i];
      if (c == '\n' || c == '\r' && !(i + 1 < text.length && text[i + 1] == '\n')) {
        line++;
        lineStart = i + 1;
      }
    }
    return new JsonException(problem, line, position - lineStart + 1);
  }
}
