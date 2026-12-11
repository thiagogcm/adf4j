package dev.nthings.adf4j.ast;

import java.util.List;
import org.jspecify.annotations.Nullable;

/// An inline emoji. `text` is the rendered glyph (e.g. the Unicode character) and `shortName` its
/// colon code (e.g. `:smile:`). Rendering uses `text`, then `shortName`. `id` is the provider's
/// identifier.
public record Emoji(Attributes attrs, List<AdfMark> marks)
    implements AdfInline, CaptionContent, InlineContent {

  public Emoji {
    marks = List.copyOf(marks);
  }

  @Override
  public String type() {
    return "emoji";
  }

  public @Nullable String id() {
    return attrs.text("id");
  }

  public @Nullable String text() {
    return attrs.text("text");
  }

  public @Nullable String shortName() {
    return attrs.text("shortName");
  }
}
