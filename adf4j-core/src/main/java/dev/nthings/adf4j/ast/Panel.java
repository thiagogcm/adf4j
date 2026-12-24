package dev.nthings.adf4j.ast;

import java.util.List;
import org.jspecify.annotations.Nullable;

/// Callout box around `content`.
public record Panel(Attributes attrs, List<AdfBlock> content, List<AdfMark> marks)
    implements AdfBlock,
        BodiedExtensionContent,
        BodiedSyncBlockContent,
        DocContent,
        ExpandContent,
        LayoutColumnContent,
        NestedExpandContent,
        TableCellContent {

  public Panel {
    content = List.copyOf(content);
    marks = List.copyOf(marks);
  }

  @Override
  public String type() {
    return "panel";
  }

  /// `null` when unset or not a schema value; `attrs` holds the original text.
  public @Nullable PanelType panelType() {
    return AttributeValues.find(PanelType.values(), attrs.text("panelType"));
  }
}
