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
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// Renders blocks: dispatches each to its renderer and renders simple containers itself. All state
/// is in the {@link RenderContext}, so renderers are static and call each other to recurse.
final class BlockRenderer {

  private BlockRenderer() {}

  /// Every block renders through here, so each is observed once. `context` sits at the block.
  /// Right-trimmed so a custom renderer's trailing newline adds no blank lines to a parent.
  static String renderBlock(AdfBlock block, RenderContext context) {
    context.observeMarks(block);
    return dispatchBlock(block, context).stripTrailing();
  }

  private static String dispatchBlock(AdfBlock block, RenderContext context) {
    return switch (block) {
      case Paragraph paragraph -> renderParagraph(paragraph, context).before();
      case Heading heading -> renderHeading(heading, context);
      case Blockquote blockquote -> renderBlockQuote(blockquote, context);
      case Rule _ -> "---";
      case CodeBlock codeBlock -> renderCodeBlock(codeBlock, context);
      case Panel panel -> renderPanel(panel, context);
      case TaskList taskList -> ListRenderer.renderTaskList(taskList, context);
      case TaskItem taskItem -> ListRenderer.renderTaskItem(taskItem, context);
      case BlockTaskItem blockTaskItem -> ListRenderer.renderBlockTaskItem(blockTaskItem, context);
      case BulletList bulletList -> ListRenderer.renderBulletList(bulletList, context);
      case OrderedList orderedList -> ListRenderer.renderOrderedList(orderedList, context);
      case DecisionList decisionList -> ListRenderer.renderDecisionList(decisionList, context);
      case DecisionItem decisionItem -> ListRenderer.renderDecisionItem(decisionItem, context);
      case ListItem listItem -> renderBlocks(listItem, context);
      case Table table -> TableRenderer.renderTable(table, context);
      // Outside a table, only the content of a row or a cell is Markdown.
      case TableRow row -> MarkdownBlocks.join(renderEach(row, TableCell.class, context));
      case TableCell cell -> renderBlocks(cell, context);
      case Expand expand -> renderExpand(expand.title(), expand, context);
      case NestedExpand expand -> renderExpand(expand.title(), expand, context);
      case LayoutSection layout -> renderLayoutSection(layout, context);
      case LayoutColumn column -> renderBlocks(column, context);
      case MediaSingle mediaSingle -> MediaRenderer.renderMediaSingle(mediaSingle, context);
      case MediaGroup mediaGroup -> MediaRenderer.renderMediaGroup(mediaGroup, context);
      case Media media -> MediaRenderer.renderMedia(media, context);
      case Caption caption -> renderCaption(caption, context);
      case AdfExtension extension -> MacroRenderer.renderExtension(extension, context);
      case ExtensionFrame frame -> renderBlocks(frame, context);
      case SyncBlock sync -> MacroRenderer.renderSyncBlock(sync, context);
      case BodiedSyncBlock sync -> MacroRenderer.renderBodiedSyncBlock(sync, context);
      case BlockCard blockCard -> CardRenderer.renderBlockCard(blockCard, context);
      case EmbedCard embedCard -> CardRenderer.renderEmbedCard(embedCard, context);
      case UnknownBlock unknown -> InlineRenderer.renderUnknown(unknown, context);
    };
  }

  /// Block children of `parent` (which `context` sits at), joined.
  static String renderBlocks(AdfNode parent, RenderContext context) {
    var content = parent.content();
    if (content.size() == 1 && content.getFirst() instanceof AdfBlock block) {
      return renderBlock(block, context.atChild(0));
    }
    return joinAt(context.site(), renderEach(parent, AdfBlock.class, context));
  }

  /// What the inline content of one block rendered to.
  static String join(List<InlineFragment> paragraphs, RenderContext context) {
    return joinAt(context.site(), paragraphs.stream().map(InlineFragment::before).toList());
  }

  private static String joinAt(InlineSite site, List<String> blocks) {
    return site == InlineSite.GFM_CELL
        ? MarkdownBlocks.joinWithoutLists(blocks)
        : MarkdownBlocks.join(blocks);
  }

  private static List<String> renderEach(
      AdfNode parent, Class<? extends AdfBlock> type, RenderContext context) {
    var blocks = new ArrayList<String>();
    for (var block : context.children(parent, type)) {
      blocks.add(renderBlock(block.node(), context.at(block)));
    }
    return blocks;
  }

  static String renderCaption(Caption node, RenderContext context) {
    return InlineRenderer.renderInlineNodes(context.children(node, AdfInline.class), context);
  }

  /// `paragraph` as a part of the paragraph that includes it.
  static InlineFragment renderInlineParagraph(Paragraph paragraph, RenderContext context) {
    context.observeMarks(paragraph);
    return renderParagraph(paragraph, context);
  }

  private static InlineFragment renderParagraph(Paragraph paragraph, RenderContext context) {
    var content = paragraph.content();
    if (paragraph.marks().isEmpty()
        && content.size() == 1
        && content.getFirst() instanceof Text text
        && text.marks().isEmpty()) {
      var rendered = InlineRenderer.renderPlainText(text.text(), context);
      return InlineFragment.of(stripLeadingSpaces(rendered).stripTrailing());
    }
    var parts =
        InlineRenderer.renderParagraphs(context.children(paragraph, AdfInline.class), context);
    // The prefix follows escaping, so the nbsp indent is not neutralised.
    var indent = TextMarkRenderer.indentationPrefix(paragraph.marks());
    var indented = new ArrayList<InlineFragment>(parts.size());
    var hasBlocks = false;
    for (var part : parts) {
      // Markdown ignores up to three of these spaces, but after a list marker they widen the indent
      // that the rest of the item needs. Four or more make a code block.
      if (part.isBlocks()) {
        hasBlocks = true;
        indented.add(part);
      } else {
        indented.add(InlineFragment.of(indent + stripLeadingSpaces(part.before())));
      }
    }
    var styled = TextMarkRenderer.applyMarks(join(indented, context), paragraph.marks(), context);
    var aligned = TextMarkRenderer.alignmentWrap(styled, paragraph.marks(), context);
    return hasBlocks ? InlineFragment.blocks(aligned) : InlineFragment.of(aligned);
  }

  // Drops leading ASCII spaces unless they precede a line break, which would leave an empty line.
  private static String stripLeadingSpaces(String text) {
    var length = text.length();
    if (length == 0 || text.charAt(0) != ' ') {
      return text;
    }
    var i = 1;
    while (i < length && text.charAt(i) == ' ') {
      i++;
    }
    return i < length && text.charAt(i) == '\n' ? text : text.substring(i);
  }

  private static String renderHeading(Heading heading, RenderContext context) {
    var parts = renderHeadingParts(heading, context);
    // An explicit anchor stays even when the heading rendered blank.
    var anchor = HeadingContent.extractAnchorId(heading.content());
    if (parts.isEmpty()) {
      return HtmlFragments.anchor(anchor);
    }
    if (anchor == null) {
      anchor = generatedAnchor(context);
    }

    var level = AdfText.clampHeadingLevel(heading.level());
    var indent = TextMarkRenderer.indentationPrefix(heading.marks());
    var blocks = new ArrayList<String>();
    for (var part : parts) {
      blocks.add(
          part.isBlocks()
              ? part.before()
              : ("#".repeat(level) + " " + indent + part.before()).trim());
    }
    if (anchor != null) {
      var first = parts.getFirst().isBlocks() ? "\n\n" : "\n";
      blocks.set(0, HtmlFragments.anchor(anchor) + first + blocks.getFirst());
    }
    return TextMarkRenderer.alignmentWrap(MarkdownBlocks.join(blocks), heading.marks(), context);
  }

  /// The generated anchor of a heading that a toc macro covers, so toc links do not depend on the
  /// slugger of whatever displays the Markdown, or of one that the slugger would name otherwise.
  /// The outline has no heading of an included excerpt.
  private static @Nullable String generatedAnchor(RenderContext context) {
    var outline = context.session().headingOutline();
    var heading = outline.headingAt(context.pointer());
    return heading != null && (outline.isTocReferenced(heading) || outline.isRenamed(heading))
        ? heading.anchor()
        : null;
  }

  /// The heading, and the whole blocks that an excerpt in it holds, which a heading cannot.
  private static List<InlineFragment> renderHeadingParts(Heading heading, RenderContext context) {
    var headingNodes =
        context.children(heading, AdfInline.class).stream()
            .filter(child -> !HeadingContent.isAnchor(child.node()))
            .toList();
    var headingContext = context.withSite(InlineSite.HEADING);
    return InlineRenderer.renderParagraphs(headingNodes, headingContext).stream()
        .map(
            part ->
                // An ATX heading is one line, so breaks collapse.
                part.isBlocks()
                    ? part
                    : InlineFragment.of(Strings.collapseLineBreaks(part.before()).strip()))
        .filter(part -> !part.before().isBlank())
        .toList();
  }

  private static String renderBlockQuote(Blockquote blockquote, RenderContext context) {
    return toBlockQuote(renderBlocks(blockquote, context));
  }

  private static String renderPanel(Panel panel, RenderContext context) {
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

  private static String renderCodeBlock(CodeBlock codeBlock, RenderContext context) {
    var code = new StringBuilder();
    context.children(codeBlock, Text.class).forEach(text -> code.append(text.node().text()));
    return MarkdownText.fencedCodeBlock(code.toString(), codeBlock.language());
  }

  private static String renderLayoutSection(LayoutSection layout, RenderContext context) {
    // A single column is already sequential.
    var columns = layout.columns().size();
    if (columns > 1) {
      context.session().events().layoutFlattened(context.path(), columns);
    }
    return MarkdownBlocks.join(renderEach(layout, LayoutColumn.class, context));
  }

  private static String renderExpand(String title, AdfBlock expand, RenderContext context) {
    var body = renderBlocks(expand, context);
    var summary = "<summary>" + HtmlFragments.escape(title.strip()) + "</summary>";
    if (body.isBlank()) {
      return "<details>" + summary + "</details>";
    }
    return "<details>" + summary + "\n\n" + body + "\n\n</details>";
  }
}
