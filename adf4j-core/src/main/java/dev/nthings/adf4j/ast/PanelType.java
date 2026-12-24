package dev.nthings.adf4j.ast;

import dev.nthings.adf4j.internal.Strings;
import org.jspecify.annotations.Nullable;

/// The `panelType` of a {@link Panel}.
public enum PanelType {
  INFO,
  NOTE,
  TIP,
  WARNING,
  ERROR,
  SUCCESS,
  CUSTOM;

  /// The spelling in ADF JSON.
  public String value() {
    return Strings.kebabCase(this);
  }

  /// The constant that ADF JSON spells `value`, in any letter case, or `null` when there is none.
  public static @Nullable PanelType fromValue(@Nullable String value) {
    return AttributeValues.find(values(), PanelType::value, value);
  }
}
