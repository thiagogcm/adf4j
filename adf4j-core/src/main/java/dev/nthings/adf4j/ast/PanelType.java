package dev.nthings.adf4j.ast;

import dev.nthings.adf4j.internal.Strings;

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
}
