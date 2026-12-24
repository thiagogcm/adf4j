package dev.nthings.adf4j.ast;

import dev.nthings.adf4j.internal.Strings;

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
}
