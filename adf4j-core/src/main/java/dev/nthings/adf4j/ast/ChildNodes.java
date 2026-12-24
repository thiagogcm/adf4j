package dev.nthings.adf4j.ast;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// Reads and replaces the children of a node.
final class ChildNodes {

  private ChildNodes() {}

  /// Children of the kind the schema expects. Accessors hide off-schema children here without
  /// removing them from `content`, which is immutable, so the all-matching case shares that list.
  @SuppressWarnings("unchecked")
  static <T> List<T> ofType(List<? extends AdfNode> content, Class<T> type) {
    for (var child : content) {
      if (!type.isInstance(child)) {
        return content.stream().filter(type::isInstance).map(type::cast).toList();
      }
    }
    return (List<T>) content;
  }

  /// `node` with each child replaced by its `mapper` answer, or removed when the answer is `null`.
  /// Returns `node` itself when no child changes.
  static AdfNode map(AdfNode node, Function<? super AdfNode, ? extends @Nullable AdfNode> mapper) {
    var content = new ArrayList<AdfNode>(node.content().size());
    var changed = false;
    for (var child : node.content()) {
      var mapped = mapper.apply(child);
      changed |= mapped != child;
      if (mapped != null) {
        content.add(mapped);
      }
    }
    return changed ? withContent(node, content) : node;
  }

  // Exhaustive (no default): a new container type must be rebuilt here.
  private static AdfNode withContent(AdfNode node, List<AdfNode> content) {
    return switch (node) {
      case AdfDocument n -> new AdfDocument(n.version(), blocks(n, content));
      case BlockTaskItem n -> new BlockTaskItem(n.attrs(), blocks(n, content), n.marks());
      case Blockquote n -> new Blockquote(n.attrs(), blocks(n, content), n.marks());
      case BodiedExtension n -> new BodiedExtension(n.attrs(), blocks(n, content), n.marks());
      case BodiedSyncBlock n -> new BodiedSyncBlock(n.attrs(), blocks(n, content), n.marks());
      case BulletList n -> new BulletList(n.attrs(), blocks(n, content), n.marks());
      case Caption n -> new Caption(n.attrs(), inlines(n, content), n.marks());
      case CodeBlock n -> new CodeBlock(n.attrs(), inlines(n, content), n.marks());
      case DecisionItem n -> new DecisionItem(n.attrs(), inlines(n, content), n.marks());
      case DecisionList n -> new DecisionList(n.attrs(), blocks(n, content), n.marks());
      case Expand n -> new Expand(n.attrs(), blocks(n, content), n.marks());
      case ExtensionFrame n -> new ExtensionFrame(n.attrs(), blocks(n, content), n.marks());
      case Heading n -> new Heading(n.attrs(), inlines(n, content), n.marks());
      case LayoutColumn n -> new LayoutColumn(n.attrs(), blocks(n, content), n.marks());
      case LayoutSection n -> new LayoutSection(n.attrs(), blocks(n, content), n.marks());
      case ListItem n -> new ListItem(n.attrs(), blocks(n, content), n.marks());
      case MediaGroup n -> new MediaGroup(n.attrs(), blocks(n, content), n.marks());
      case MediaSingle n -> new MediaSingle(n.attrs(), blocks(n, content), n.marks());
      case MultiBodiedExtension n ->
          new MultiBodiedExtension(n.attrs(), blocks(n, content), n.marks());
      case NestedExpand n -> new NestedExpand(n.attrs(), blocks(n, content), n.marks());
      case OrderedList n -> new OrderedList(n.attrs(), blocks(n, content), n.marks());
      case Panel n -> new Panel(n.attrs(), blocks(n, content), n.marks());
      case Paragraph n -> new Paragraph(n.attrs(), inlines(n, content), n.marks());
      case Table n -> new Table(n.attrs(), blocks(n, content), n.marks());
      case TableCell n -> new TableCell(n.header(), n.attrs(), blocks(n, content), n.marks());
      case TableRow n -> new TableRow(n.attrs(), blocks(n, content), n.marks());
      case TaskItem n -> new TaskItem(n.attrs(), inlines(n, content), n.marks());
      case TaskList n -> new TaskList(n.attrs(), blocks(n, content), n.marks());
      case BlockCard _,
          Date _,
          EmbedCard _,
          Emoji _,
          Extension _,
          HardBreak _,
          InlineCard _,
          InlineExtension _,
          Media _,
          MediaInline _,
          Mention _,
          Placeholder _,
          Rule _,
          Status _,
          SyncBlock _,
          Text _,
          UnknownBlock _,
          UnknownInline _ ->
          node;
    };
  }

  private static List<AdfBlock> blocks(AdfNode parent, List<AdfNode> content) {
    return content.stream().map(child -> require(parent, child, AdfBlock.class)).toList();
  }

  private static List<AdfInline> inlines(AdfNode parent, List<AdfNode> content) {
    return content.stream().map(child -> require(parent, child, AdfInline.class)).toList();
  }

  private static <T extends AdfNode> T require(AdfNode parent, AdfNode child, Class<T> kind) {
    if (!kind.isInstance(child)) {
      var expected = kind == AdfBlock.class ? "blocks" : "inlines";
      throw new IllegalArgumentException(
          parent.type() + " holds " + expected + ", so it cannot hold " + child.type());
    }
    return kind.cast(child);
  }
}
