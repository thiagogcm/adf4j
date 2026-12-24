package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.internal.DiagnosticRecord;
import dev.nthings.adf4j.internal.Strings;
import dev.nthings.adf4j.result.AdfException;
import dev.nthings.adf4j.result.Diagnostic;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/// One value of the portable configuration, with its place in it. Each accessor throws an
/// `AdfException` that names the full key when the value has another type. A `null` value counts as
/// an absent key.
record OptionValue(JsonNode node, String pointer, String key) {

  static OptionValue root(JsonNode node) {
    return new OptionValue(node, "", "");
  }

  static AdfException invalid(String pointer, String problem, @Nullable Exception cause) {
    var diagnostic =
        DiagnosticRecord.of(
            Diagnostic.Code.INVALID_OPTIONS, pointer, "Invalid configuration: " + problem);
    return new AdfException(List.of(cause == null ? diagnostic : diagnostic.withCause(cause)));
  }

  /// This value, once it is known to be an object without any key besides `keys`.
  OptionValue object(String... keys) {
    if (!node.isObject()) {
      throw mustBe("an object");
    }
    var known = List.of(keys);
    for (var name : node.propertyNames()) {
      if (!known.contains(name)) {
        var unknown = child(name, node);
        throw invalid(unknown.pointer, "unknown key " + unknown.key, null);
      }
    }
    return this;
  }

  <T extends @Nullable Object> T read(String name, T fallback, Function<OptionValue, T> reader) {
    var value = node.get(name);
    return value == null || value.isNull() ? fallback : reader.apply(child(name, value));
  }

  OptionValue required(String name) {
    var value = node.get(name);
    if (value == null || value.isNull()) {
      var missing = child(name, node);
      throw invalid(missing.pointer, missing.key + " is required", null);
    }
    return child(name, value);
  }

  <T> List<T> elements(Function<OptionValue, T> reader) {
    if (!node.isArray()) {
      throw mustBe("an array");
    }
    var elements = new ArrayList<T>(node.size());
    for (var i = 0; i < node.size(); i++) {
      elements.add(
          reader.apply(new OptionValue(node.get(i), pointer + "/" + i, key + "[" + i + "]")));
    }
    return elements;
  }

  boolean bool() {
    if (!node.isBoolean()) {
      throw mustBe("a boolean");
    }
    return node.asBoolean();
  }

  String string() {
    if (!node.isString()) {
      throw mustBe("a string");
    }
    return node.asString();
  }

  /// A string that is not blank.
  String text() {
    var value = string();
    if (value.isBlank()) {
      throw mustBe("a string that is not blank");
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
    return invalid(pointer, (key.isEmpty() ? "it" : key) + " must be " + expected, null);
  }

  private OptionValue child(String name, JsonNode value) {
    return new OptionValue(
        value, pointer + "/" + Strings.pointerToken(name), key.isEmpty() ? name : key + "." + name);
  }
}
