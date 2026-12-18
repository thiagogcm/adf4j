package dev.nthings.adf4j.ast;

import org.jspecify.annotations.Nullable;

/// Border (`border`) mark on text or media. `color` is a CSS colour and `size` a pixel width
/// (e.g. `2`). Visual-only. Dropped unless `ConversionOptions.htmlVisualMarks()` is enabled and
/// both `color` and `size` are present in a safe CSS shape, in which case it emits
/// `<span style="border:…">`.
public record Border(Attributes attrs) implements MediaMark {

  @Override
  public String type() {
    return "border";
  }

  public @Nullable String color() {
    return attrs.text("color");
  }

  public @Nullable String size() {
    return attrs.text("size");
  }
}
