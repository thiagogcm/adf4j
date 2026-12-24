package dev.nthings.adf4j.ast;

import java.util.List;
import org.jspecify.annotations.Nullable;

/// Wraps exactly one {@link Media} and an optional {@link Caption}, laid out alone.
/// `layout`, `width` and `widthType` are editor hints Markdown ignores. `marks` decorate the whole
/// embed; a {@link Link} makes it clickable.
public record MediaSingle(Attributes attrs, List<AdfBlock> content, List<AdfMark> marks)
    implements AdfBlock,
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

  public MediaSingle {
    content = List.copyOf(content);
    marks = List.copyOf(marks);
  }

  @Override
  public String type() {
    return "mediaSingle";
  }

  /// The {@link Media} children: exactly one in schema-shaped ADF; off-schema input can hold more.
  public List<Media> media() {
    return ChildNodes.ofType(content, Media.class);
  }

  /// The {@link Caption} children: at most one in schema-shaped ADF; off-schema input can hold
  /// more.
  public List<Caption> captions() {
    return ChildNodes.ofType(content, Caption.class);
  }

  /// `null` when unset or not a schema value; `attrs` holds the original text.
  public @Nullable MediaLayout layout() {
    return AttributeValues.find(MediaLayout.values(), attrs.text("layout"));
  }

  public @Nullable String widthType() {
    return attrs.text("widthType");
  }

  public @Nullable String width() {
    return attrs.text("width");
  }

  public MediaSingle withLayout(MediaLayout layout) {
    return new MediaSingle(attrs.with("layout", layout.value()), content, marks);
  }

  /// `width` is a percentage of the page.
  public MediaSingle withWidth(double width) {
    return new MediaSingle(
        attrs.with("width", width).with("widthType", "percentage"), content, marks);
  }

  public MediaSingle withPixelWidth(int width) {
    return new MediaSingle(attrs.with("width", width).with("widthType", "pixel"), content, marks);
  }

  public MediaSingle withLink(Link link) {
    return new MediaSingle(attrs, content, List.of(link));
  }
}
