package dev.nthings.adf4j.ast;

import dev.nthings.adf4j.internal.Strings;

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
}
