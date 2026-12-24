package dev.nthings.adf4j.ast;

import dev.nthings.adf4j.internal.Strings;
import org.jspecify.annotations.Nullable;

/// The `color` of a {@link Status}.
public enum StatusColor {
  NEUTRAL,
  PURPLE,
  BLUE,
  RED,
  YELLOW,
  GREEN;

  /// The spelling in ADF JSON.
  public String value() {
    return Strings.kebabCase(this);
  }

  /// The constant that ADF JSON spells `value`, in any letter case, or `null` when there is none.
  public static @Nullable StatusColor fromValue(@Nullable String value) {
    return AttributeValues.find(values(), StatusColor::value, value);
  }
}
