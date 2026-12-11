package dev.nthings.adf4j.ast;

import java.util.List;

/// Paragraph of inline `content`. Block marks such as `alignment` and `indentation` apply to the
/// whole paragraph. Inline marks sit on each {@link Text}.
public record Paragraph(Attributes attrs, List<AdfInline> content, List<AdfMark> marks)
    implements AdfBlock,
        BlockTaskItemContent,
        BlockquoteContent,
        BodiedExtensionContent,
        BodiedSyncBlockContent,
        DocContent,
        ExpandContent,
        LayoutColumnContent,
        ListItemContent,
        NestedExpandContent,
        PanelContent,
        TableCellContent {

  public Paragraph {
    content = List.copyOf(content);
    marks = List.copyOf(marks);
  }

  @Override
  public String type() {
    return "paragraph";
  }

  /// Replaces this paragraph's `marks`. Alignment and indentation exclude each other, and most
  /// containers refuse both. Only a blockquote refuses `small`. See {@link ParagraphMark}.
  public Paragraph withMarks(ParagraphMark... marks) {
    return new Paragraph(attrs, content, List.<AdfMark>of(marks));
  }
}
