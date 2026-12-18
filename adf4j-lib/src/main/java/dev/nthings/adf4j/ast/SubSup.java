package dev.nthings.adf4j.ast;

import org.jspecify.annotations.Nullable;

/// Subscript or superscript text mark. `subSupType` (`sub` or `sup`) selects the HTML tag; any
/// other value, including absence, leaves the text unwrapped.
public record SubSup(Attributes attrs) implements TextMark {

  @Override
  public String type() {
    return "subsup";
  }

  public @Nullable String subSupType() {
    return attrs.text("type");
  }
}
