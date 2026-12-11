package dev.nthings.adf4j.ast;

import java.util.List;

/// A block-level smart link, rendered as its own block. Its data is read through {@link AdfCard}.
/// A `url` card links out; a `datasourceId` card references a datasource. The other forms are
/// {@link InlineCard} and {@link EmbedCard}.
public record BlockCard(Attributes attrs, List<AdfMark> marks)
    implements AdfBlock,
        AdfInline,
        AdfCard,
        BodiedExtensionContent,
        BodiedSyncBlockContent,
        DocContent,
        ExpandContent,
        LayoutColumnContent,
        PanelContent,
        TableCellContent {

  public BlockCard {
    marks = List.copyOf(marks);
  }

  @Override
  public String type() {
    return "blockCard";
  }
}
