package dev.nthings.adf4j.ast;

import dev.nthings.adf4j.internal.Strings;

/// The `layout` of a {@link MediaSingle} or {@link EmbedCard}.
public enum MediaLayout {
  WIDE,
  FULL_WIDTH,
  CENTER,
  WRAP_RIGHT,
  WRAP_LEFT,
  ALIGN_END,
  ALIGN_START;

  /// The spelling in ADF JSON.
  public String value() {
    return Strings.kebabCase(this);
  }
}
