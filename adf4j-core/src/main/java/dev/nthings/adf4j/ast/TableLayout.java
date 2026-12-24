package dev.nthings.adf4j.ast;

import dev.nthings.adf4j.internal.Strings;
import org.jspecify.annotations.Nullable;

/// The `layout` of a {@link Table}.
public enum TableLayout {
  DEFAULT,
  WIDE,
  FULL_WIDTH,
  CENTER,
  ALIGN_END,
  ALIGN_START;

  /// The spelling in ADF JSON.
  public String value() {
    return Strings.kebabCase(this);
  }

  /// The constant that ADF JSON spells `value`, in any letter case, or `null` when there is none.
  public static @Nullable TableLayout fromValue(@Nullable String value) {
    return AttributeValues.find(values(), TableLayout::value, value);
  }
}
