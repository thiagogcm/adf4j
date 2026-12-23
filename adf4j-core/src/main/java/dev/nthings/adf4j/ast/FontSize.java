package dev.nthings.adf4j.ast;

import org.jspecify.annotations.Nullable;

/// Font-size (`fontSize`) mark. `fontSize` is a CSS size (e.g. `20px`). Visual-only. Dropped unless
/// `ConversionOptions.htmlVisualMarks()` is enabled and the value has a safe CSS shape, in which
/// case it emits `<span style="font-size:…">`.
public record FontSize(Attributes attrs) implements ParagraphMark {

  @Override
  public String type() {
    return "fontSize";
  }

  public @Nullable String fontSize() {
    return attrs.text("fontSize");
  }
}
