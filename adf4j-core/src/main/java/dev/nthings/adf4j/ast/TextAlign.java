package dev.nthings.adf4j.ast;

import dev.nthings.adf4j.internal.Strings;
import org.jspecify.annotations.Nullable;

/// The `align` of an {@link Alignment} mark.
public enum TextAlign {
  CENTER,
  END;

  /// The spelling in ADF JSON.
  public String value() {
    return Strings.kebabCase(this);
  }

  /// The constant that ADF JSON spells `value`, in any letter case, or `null` when there is none.
  public static @Nullable TextAlign fromValue(@Nullable String value) {
    return AttributeValues.find(values(), TextAlign::value, value);
  }
}
