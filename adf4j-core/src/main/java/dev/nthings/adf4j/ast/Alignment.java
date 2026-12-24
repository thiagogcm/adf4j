package dev.nthings.adf4j.ast;

import org.jspecify.annotations.Nullable;

/// Text-alignment (`alignment`) mark. Markdown drops it unless the `htmlVisualMarks` option is on,
/// which wraps the block in `<div align>`.
public record Alignment(Attributes attrs) implements ParagraphMark, HeadingMark {

  @Override
  public String type() {
    return "alignment";
  }

  /// `null` when unset or not a schema value; `attrs` holds the original text.
  public @Nullable TextAlign align() {
    return AttributeValues.find(TextAlign.values(), attrs.text("align"));
  }
}
