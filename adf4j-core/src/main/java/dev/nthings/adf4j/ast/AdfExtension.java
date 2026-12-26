package dev.nthings.adf4j.ast;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// The fields shared by the extension nodes ({@link Extension}, {@link BodiedExtension},
/// {@link MultiBodiedExtension}, {@link InlineExtension}), read from their `attrs`.
public sealed interface AdfExtension extends AdfNode
    permits Extension, BodiedExtension, MultiBodiedExtension, InlineExtension {

  /// The extension namespace, e.g. `com.atlassian.confluence.macro.core`.
  default @Nullable String extensionType() {
    return attrs().text("extensionType");
  }

  /// The extension name within its namespace, e.g. `toc`.
  default @Nullable String extensionKey() {
    return attrs().text("extensionKey");
  }

  /// The fallback text the editor stored for display.
  default @Nullable String text() {
    return attrs().text("text");
  }

  default Attributes parameters() {
    return attrs().object("parameters");
  }

  /// The flattened `parameters.macroParams` that most Confluence macros use, in source order: each
  /// entry is a scalar, or the scalar in its `value` envelope, as text. Non-scalars are dropped.
  default Map<String, String> macroParams() {
    var macroParams = parameters().object("macroParams");
    if (macroParams.isEmpty()) {
      return Map.of();
    }
    var values = LinkedHashMap.<String, String>newLinkedHashMap(macroParams.values().size());
    for (var key : macroParams.values().keySet()) {
      var scalar = macroParams.text(key);
      var value = scalar != null ? scalar : macroParams.object(key).text("value");
      if (value != null) {
        values.put(key, value);
      }
    }
    return Collections.unmodifiableMap(values);
  }
}
