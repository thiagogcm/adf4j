package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.internal.DiagnosticRecord;
import dev.nthings.adf4j.internal.Strings;
import dev.nthings.adf4j.result.AdfException;
import dev.nthings.adf4j.result.Diagnostic;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/// One value of the portable configuration, with its place in it. Each accessor throws an
/// `AdfException` that names the full key when the value has another type. A `null` value counts as
/// an absent key.
record OptionValue(@Nullable Object value, String pointer, String key) {

  static OptionValue root(@Nullable Object value) {
    return new OptionValue(value, "", "");
  }

  private static AdfException invalid(String pointer, String problem) {
    return new AdfException(
        List.of(DiagnosticRecord.of(Diagnostic.Code.INVALID_OPTIONS, pointer, problem)));
  }

  /// This value, once it is known to be an object without any key besides `keys`.
  OptionValue object(String... keys) {
    var known = List.of(keys);
    for (var name : members().keySet()) {
      if (!known.contains(name)) {
        var unknown = child(name, value);
        throw invalid(unknown.pointer, "unknown key " + unknown.key);
      }
    }
    return this;
  }

  <T extends @Nullable Object> T read(String name, T fallback, Function<OptionValue, T> reader) {
    var member = members().get(name);
    return member == null ? fallback : reader.apply(child(name, member));
  }

  OptionValue required(String name) {
    var member = child(name, members().get(name));
    if (member.value == null) {
      throw invalid(member.pointer, member.key + " is required");
    }
    return member;
  }

  <T> List<T> elements(Function<OptionValue, T> reader) {
    if (!(value instanceof List<?> array)) {
      throw mustBe("an array");
    }
    var elements = new ArrayList<T>(array.size());
    for (var i = 0; i < array.size(); i++) {
      elements.add(
          reader.apply(new OptionValue(array.get(i), pointer + "/" + i, key + "[" + i + "]")));
    }
    return elements;
  }

  /// The values of an object whose keys are data, such as ids. A key with a `null` value is left
  /// out.
  <T> Map<String, T> entries(Function<OptionValue, T> reader) {
    var entries = new LinkedHashMap<String, T>();
    members()
        .forEach(
            (name, member) -> {
              if (member != null) {
                entries.put(name, reader.apply(child(name, member)));
              }
            });
    return entries;
  }

  boolean bool() {
    if (!(value instanceof Boolean bool)) {
      throw mustBe("a boolean");
    }
    return bool;
  }

  /// An integer that is not negative.
  int count() {
    try {
      if (value instanceof Number number) {
        var count = new BigDecimal(number.toString()).intValueExact();
        if (count >= 0) {
          return count;
        }
      }
    } catch (ArithmeticException _) {
      // Has a fraction or is out of range.
    }
    throw mustBe("an integer that is not negative");
  }

  String string() {
    if (!(value instanceof String string)) {
      throw mustBe("a string");
    }
    return string;
  }

  /// A string that is not blank.
  String text() {
    var value = string();
    if (value.isBlank()) {
      throw mustBe("a string that is not blank");
    }
    return value;
  }

  /// A template whose placeholders are all in `names`.
  String template(String... names) {
    var known = List.of(names);
    var value = string();
    for (var name : Placeholders.names(value)) {
      if (!known.contains(name)) {
        throw rejected(
            "has the unknown placeholder {"
                + name
                + "}; allowed: {"
                + String.join("}, {", known)
                + "}");
      }
    }
    return value;
  }

  // Takes the constants, not the Class, to avoid reflection in native images.
  <E extends Enum<E>> E constant(E[] constants) {
    var name = string();
    for (var constant : constants) {
      if (constant.name().equals(name)) {
        return constant;
      }
    }
    throw mustBe(
        "one of " + Arrays.stream(constants).map(Enum::name).collect(Collectors.joining(", ")));
  }

  private AdfException mustBe(String expected) {
    return rejected("must be " + expected);
  }

  private AdfException rejected(String problem) {
    return invalid(pointer, (key.isEmpty() ? "it" : key) + " " + problem);
  }

  @SuppressWarnings("unchecked") // The reader gives objects no other keys.
  private Map<String, @Nullable Object> members() {
    if (!(value instanceof Map<?, ?> object)) {
      throw mustBe("an object");
    }
    return (Map<String, @Nullable Object>) object;
  }

  private OptionValue child(String name, @Nullable Object member) {
    return new OptionValue(
        member,
        pointer + "/" + Strings.pointerToken(name),
        key.isEmpty() ? name : key + "." + name);
  }
}
