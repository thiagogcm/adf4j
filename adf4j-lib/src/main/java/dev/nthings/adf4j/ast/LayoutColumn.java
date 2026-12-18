package dev.nthings.adf4j.ast;

import java.util.List;

/// Column of a {@link LayoutSection}. `width` is the intended percentage of the row.
/// Markdown ignores it.
public record LayoutColumn(Attributes attrs, List<AdfBlock> content, List<AdfMark> marks)
    implements AdfBlock {

  public LayoutColumn {
    content = List.copyOf(content);
    marks = List.copyOf(marks);
  }

  @Override
  public String type() {
    return "layoutColumn";
  }

  public double width() {
    return attrs.number("width", 0);
  }
}
