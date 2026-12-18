package dev.nthings.adf4j.ast;

import org.jspecify.annotations.Nullable;

/// Highlight (`backgroundColor`) mark. `color` is a CSS colour (e.g. `#fff0b3`). Visual-only.
/// Dropped unless `ConversionOptions.htmlVisualMarks()` is enabled and `color` has a safe CSS
/// shape, in which case it emits `<span style="background-color:…">`.
public record BackgroundColor(Attributes attrs) implements TextMark {

  @Override
  public String type() {
    return "backgroundColor";
  }

  public @Nullable String color() {
    return attrs.text("color");
  }
}
