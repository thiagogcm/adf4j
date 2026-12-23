package dev.nthings.adf4j.ast;

import java.util.List;

/// A block-level embedded smart link: an iframe-style preview of a URL, read through
/// {@link AdfCard}. It renders as a Markdown link when it has a `url` or a title, and as a
/// placeholder label otherwise. Markdown has no live embed. The other forms are {@link BlockCard}
/// and {@link InlineCard}.
public record EmbedCard(Attributes attrs, List<AdfMark> marks)
    implements AdfBlock,
        AdfInline,
        AdfCard,
        BodiedExtensionContent,
        BodiedSyncBlockContent,
        DocContent,
        ExpandContent,
        LayoutColumnContent,
        TableCellContent {

  public EmbedCard {
    marks = List.copyOf(marks);
  }

  @Override
  public String type() {
    return "embedCard";
  }
}
