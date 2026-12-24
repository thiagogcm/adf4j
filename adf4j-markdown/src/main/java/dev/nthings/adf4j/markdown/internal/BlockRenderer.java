package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.ast.AdfBlock;
import dev.nthings.adf4j.ast.AdfExtension;
import dev.nthings.adf4j.ast.AdfInline;
import dev.nthings.adf4j.ast.AdfNode;
import dev.nthings.adf4j.ast.BlockCard;
import dev.nthings.adf4j.ast.BlockTaskItem;
import dev.nthings.adf4j.ast.Blockquote;
import dev.nthings.adf4j.ast.BodiedSyncBlock;
import dev.nthings.adf4j.ast.BulletList;
import dev.nthings.adf4j.ast.Caption;
import dev.nthings.adf4j.ast.CodeBlock;
import dev.nthings.adf4j.ast.DecisionItem;
import dev.nthings.adf4j.ast.DecisionList;
import dev.nthings.adf4j.ast.EmbedCard;
import dev.nthings.adf4j.ast.Expand;
import dev.nthings.adf4j.ast.ExtensionFrame;
import dev.nthings.adf4j.ast.Heading;
import dev.nthings.adf4j.ast.LayoutColumn;
import dev.nthings.adf4j.ast.LayoutSection;
import dev.nthings.adf4j.ast.ListItem;
import dev.nthings.adf4j.ast.Media;
import dev.nthings.adf4j.ast.MediaGroup;
import dev.nthings.adf4j.ast.MediaSingle;
import dev.nthings.adf4j.ast.NestedExpand;
import dev.nthings.adf4j.ast.OrderedList;
import dev.nthings.adf4j.ast.Panel;
import dev.nthings.adf4j.ast.PanelType;
import dev.nthings.adf4j.ast.Paragraph;
import dev.nthings.adf4j.ast.Rule;
import dev.nthings.adf4j.ast.SyncBlock;
import dev.nthings.adf4j.ast.Table;
import dev.nthings.adf4j.ast.TableCell;
import dev.nthings.adf4j.ast.TableRow;
import dev.nthings.adf4j.ast.TaskItem;
import dev.nthings.adf4j.ast.TaskList;
import dev.nthings.adf4j.ast.Text;
import dev.nthings.adf4j.ast.UnknownBlock;
import dev.nthings.adf4j.internal.AdfText;
import dev.nthings.adf4j.internal.Strings;
import dev.nthings.adf4j.internal.analyze.HeadingContent;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// Renders blocks: dispatches each to its delegate and renders simple containers itself.
/// The constructor builds those delegates with `this`, so nested blocks recurse.
final class BlockRenderer {

  private final TextMarkRenderer markRenderer;
  private final InlineRenderer inlineRenderer;
  private final ListRenderer listRenderer;
  private final TableRenderer tableRenderer;
  private final MediaRenderer mediaRenderer;
  private final MacroRenderer macroRenderer;
  private final CardRenderer cardRenderer;

  BlockRenderer() {
    this.markRenderer = new TextMarkRenderer();
    this.cardRenderer = new CardRenderer();
    this.mediaRenderer = new MediaRenderer(markRenderer, this);
    this.macroRenderer = new MacroRenderer(mediaRenderer, this);
    this.inlineRenderer =
        new InlineRenderer(markRenderer, mediaRenderer, macroRenderer, cardRenderer);
    this.listRenderer = new ListRenderer(this, inlineRenderer);
    this.tableRenderer = new TableRenderer(this);
  }

  /// Every block renders through here, so each is observed once. `context` sits at the block.
  /// Right-trimmed so a custom renderer's trailing newline adds no blank lines to a parent.
  String renderBlock(AdfBlock block, RenderContext context) {
    context.observeMarks(block);
    return dispatchBlock(block, context).stripTrailing();
  }

  private String dispatchBlock(AdfBlock block, RenderContext context) {
    return switch (block) {
      case Paragraph paragraph -> renderParagraph(paragraph, context);
      case Heading heading -> renderHeading(heading, context);
      case Blockquote blockquote -> renderBlockQuote(blockquote, context);
      case Rule _ -> "---";
      case CodeBlock codeBlock -> renderCodeBlock(codeBlock, context);
      case Panel panel -> renderPanel(panel, context);
      case TaskList taskList -> listRenderer.renderTaskList(taskList, context);
      case TaskItem taskItem -> listRenderer.renderTaskItem(taskItem, context);
      case BlockTaskItem blockTaskItem -> listRenderer.renderBlockTaskItem(blockTaskItem, context);
      case BulletList bulletList -> listRenderer.renderBulletList(bulletList, context);
      case OrderedList orderedList -> listRenderer.renderOrderedList(orderedList, context);
      case DecisionList decisionList -> listRenderer.renderDecisionList(decisionList, context);
      case DecisionItem decisionItem -> listRenderer.renderDecisionItem(decisionItem, context);
      case ListItem listItem -> renderBlocks(listItem, context);
      case Table table -> tableRenderer.renderTable(table, context);
      // Outside a table, only the content of a row or a cell is Markdown.
      case TableRow row -> MarkdownBlocks.join(renderEach(row, TableCell.class, context));
      case TableCell cell -> renderBlocks(cell, context);
      case Expand expand -> renderExpand(expand.title(), expand, context);
      case NestedExpand expand -> renderExpand(expand.title(), expand, context);
      case LayoutSection layout -> renderLayoutSection(layout, context);
      case LayoutColumn column -> renderBlocks(column, context);
      case MediaSingle mediaSingle -> mediaRenderer.renderMediaSingle(mediaSingle, context);
      case MediaGroup mediaGroup -> mediaRenderer.renderMediaGroup(mediaGroup, context);
      case Media media -> mediaRenderer.renderMedia(media, context);
      case Caption caption -> renderCaption(caption, context);
      case AdfExtension extension -> macroRenderer.renderExtension(extension, context, true);
      case ExtensionFrame frame -> renderBlocks(frame, context);
      case SyncBlock sync -> macroRenderer.renderSyncBlock(sync, context);
      case BodiedSyncBlock sync -> macroRenderer.renderBodiedSyncBlock(sync, context);
      case BlockCard blockCard -> cardRenderer.renderBlockCard(blockCard, context);
      case EmbedCard embedCard -> cardRenderer.renderEmbedCard(embedCard, context);
      case UnknownBlock unknown -> inlineRenderer.renderUnknown(unknown, context);
    };
  }

  /// Block children of `parent` (which `context` sits at), joined.
  String renderBlocks(AdfNode parent, RenderContext context) {
    var rendered = renderEach(parent, AdfBlock.class, context);
    return context.site() == InlineSite.GFM_CELL
        ? MarkdownBlocks.joinWithoutLists(rendered)
        : MarkdownBlocks.join(rendered);
  }

  private List<String> renderEach(
      AdfNode parent, Class<? extends AdfBlock> type, RenderContext context) {
    return context.children(parent, type).stream()
        .map(block -> renderBlock(block.node(), context.at(block)))
        .toList();
  }

  String renderCaption(Caption node, RenderContext context) {
    return inlineRenderer.renderInlineNodes(context.children(node, AdfInline.class), context);
  }

  private String renderParagraph(Paragraph paragraph, RenderContext context) {
    var rendered =
        inlineRenderer.renderInlineNodes(context.children(paragraph, AdfInline.class), context);
    if (rendered.isBlank()) {
      return rendered;
    }
    // The prefix follows escaping, so the nbsp indent is not neutralised.
    var prefixed = markRenderer.indentationPrefix(paragraph.marks()) + rendered;
    var styled = markRenderer.applyMarks(prefixed, paragraph.marks(), context);
    return markRenderer.alignmentWrap(styled, paragraph.marks(), context);
  }

  private String renderHeading(Heading heading, RenderContext context) {
    var text = renderHeadingText(heading, context);
    // An explicit anchor stays even when the heading rendered blank.
    var anchor = HeadingContent.extractAnchorId(heading.content());
    if (text.isBlank()) {
      return HtmlFragments.anchor(anchor);
    }
    if (anchor == null) {
      anchor = tocAnchor(context);
    }

    var level = AdfText.clampHeadingLevel(heading.level());
    var indent = markRenderer.indentationPrefix(heading.marks());
    var markup = "%s %s%s".formatted("#".repeat(level), indent, text).trim();
    if (anchor != null) {
      markup = HtmlFragments.anchor(anchor) + "\n" + markup;
    }
    return markRenderer.alignmentWrap(markup, heading.marks(), context);
  }

  /// The generated anchor of a heading that a toc macro covers, so toc links do not depend on the
  /// slugger of whatever displays the Markdown. The outline has no heading of an included excerpt.
  private static @Nullable String tocAnchor(RenderContext context) {
    var outline = context.session().headingOutline();
    var heading = outline.headingAt(context.path());
    return heading != null && outline.isTocReferenced(heading) ? heading.anchor() : null;
  }

  private String renderHeadingText(Heading heading, RenderContext context) {
    var headingNodes =
        context.children(heading, AdfInline.class).stream()
            .filter(child -> !HeadingContent.isAnchor(child.node()))
            .toList();
    var headingContext = context.withSite(InlineSite.HEADING);
    var rendered = inlineRenderer.renderInlineNodes(headingNodes, headingContext);
    // An ATX heading is one line, so breaks collapse.
    return Strings.collapseLineBreaks(rendered).strip();
  }

  private String renderBlockQuote(Blockquote blockquote, RenderContext context) {
    return toBlockQuote(renderBlocks(blockquote, context));
  }

  private String renderPanel(Panel panel, RenderContext context) {
    var header = "> [!" + gfmAlert(panel.panelType()) + "]";
    var content = renderBlocks(panel, context);
    if (content.isBlank()) {
      return header;
    }
    return header + "\n" + toBlockQuote(content);
  }

  /// Panel type to GFM alert: warning -> WARNING, error -> CAUTION, tip/success -> TIP, else NOTE.
  private static String gfmAlert(@Nullable PanelType panelType) {
    return switch (panelType) {
      case WARNING -> "WARNING";
      case ERROR -> "CAUTION";
      case TIP, SUCCESS -> "TIP";
      case INFO, NOTE, CUSTOM -> "NOTE";
      case null -> "NOTE";
    };
  }

  private static String toBlockQuote(String value) {
    return value.isBlank() ? "" : MarkdownBlocks.indent(value, "> ");
  }

  private String renderCodeBlock(CodeBlock codeBlock, RenderContext context) {
    var code = new StringBuilder();
    context.children(codeBlock, Text.class).forEach(text -> code.append(text.node().text()));
    return MarkdownText.fencedCodeBlock(code.toString(), codeBlock.language());
  }

  private String renderLayoutSection(LayoutSection layout, RenderContext context) {
    // A single column is already sequential.
    var columns = layout.columns().size();
    if (columns > 1) {
      context.session().events().layoutFlattened(context.path(), columns);
    }
    return MarkdownBlocks.join(renderEach(layout, LayoutColumn.class, context));
  }

  private String renderExpand(String title, AdfBlock expand, RenderContext context) {
    var body = renderBlocks(expand, context);
    var summary = "<summary>" + HtmlFragments.escape(title.strip()) + "</summary>";
    if (body.isBlank()) {
      return "<details>" + summary + "</details>";
    }
    return "<details>" + summary + "\n\n" + body + "\n\n</details>";
  }
}
