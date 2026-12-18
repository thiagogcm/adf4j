package dev.nthings.adf4j.ast;

import org.jspecify.annotations.Nullable;

/// Text-alignment (`alignment`) mark. `align` is the alignment (e.g. `center`, `end`). Dropped
/// unless `ConversionOptions.htmlVisualMarks()` is enabled. A `center` or `end` value then wraps
/// the block in `<div align>`.
public record Alignment(Attributes attrs) implements ParagraphMark, HeadingMark {

  @Override
  public String type() {
    return "alignment";
  }

  public @Nullable String align() {
    return attrs.text("align");
  }
}
