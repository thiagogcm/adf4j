package dev.nthings.adf4j.ast;

import java.util.List;

/// {@link Expand} variant allowed in blocks that reject a top-level `expand`, such as a table cell.
/// `title()` is empty when unset.
public record NestedExpand(Attributes attrs, List<AdfBlock> content, List<AdfMark> marks)
    implements AdfBlock, ExpandContent, TableCellContent {

  public NestedExpand {
    content = List.copyOf(content);
    marks = List.copyOf(marks);
  }

  @Override
  public String type() {
    return "nestedExpand";
  }

  public String title() {
    return attrs.text("title", "");
  }
}
