package dev.nthings.adf4j.ast;

import java.util.List;

/// An atomic (bodyless) custom extension. Most Confluence macros parse to this. `extensionType`
/// is the namespace (e.g. `com.atlassian.confluence.macro.core`) and `extensionKey` the name
/// (e.g. `toc`). `text` is the optional display fallback the editor stored. `macroParams` is the
/// flattened `parameters.macroParams` map most macros use. `parameters` is the full envelope;
/// data kept outside `macroParams` is visible only there. An `ExtensionRenderer` extends rendering
/// and receives this node. A body is a {@link BodiedExtension} or {@link MultiBodiedExtension};
/// the inline form is {@link InlineExtension}.
public record Extension(Attributes attrs, List<AdfMark> marks)
    implements AdfBlock,
        AdfExtension,
        BlockTaskItemContent,
        BlockquoteContent,
        BodiedExtensionContent,
        DocContent,
        ExpandContent,
        LayoutColumnContent,
        ListItemContent,
        NestedExpandContent,
        PanelContent,
        TableCellContent {

  public Extension {
    marks = List.copyOf(marks);
  }

  @Override
  public String type() {
    return "extension";
  }
}
