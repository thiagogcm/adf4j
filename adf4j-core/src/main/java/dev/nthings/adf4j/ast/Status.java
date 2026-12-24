package dev.nthings.adf4j.ast;

import java.util.List;
import org.jspecify.annotations.Nullable;

/// A status lozenge. `text` is the label and the only rendered part; a blank label renders as
/// `"status"`. `color` and `style` are visual only and drop from Markdown.
public record Status(Attributes attrs, List<AdfMark> marks)
    implements AdfInline, CaptionContent, InlineContent {

  public Status {
    marks = List.copyOf(marks);
  }

  @Override
  public String type() {
    return "status";
  }

  public @Nullable String text() {
    return attrs.text("text");
  }

  /// `null` when unset or not a schema value; `attrs` holds the original text.
  public @Nullable StatusColor color() {
    return StatusColor.fromValue(attrs.text("color"));
  }

  public @Nullable String style() {
    return attrs.text("style");
  }

  public @Nullable String localId() {
    return attrs.text("localId");
  }
}
