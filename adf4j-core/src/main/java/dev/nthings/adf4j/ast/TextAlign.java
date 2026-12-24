package dev.nthings.adf4j.ast;

import dev.nthings.adf4j.internal.Strings;

/// The `align` of an {@link Alignment} mark.
public enum TextAlign {
  CENTER,
  END;

  /// The spelling in ADF JSON.
  public String value() {
    return Strings.kebabCase(this);
  }
}
