package dev.nthings.adf4j.ast;

import java.util.List;

/// Inline smart link chip in text. Its data is read through {@link AdfCard}. Block forms are
/// {@link BlockCard} and {@link EmbedCard}.
public record InlineCard(Attributes attrs, List<AdfMark> marks)
    implements AdfInline, AdfCard, CaptionContent, InlineContent {

  public InlineCard {
    marks = List.copyOf(marks);
  }

  @Override
  public String type() {
    return "inlineCard";
  }
}
