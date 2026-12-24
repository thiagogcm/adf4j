package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.ast.AdfBlock;
import dev.nthings.adf4j.ast.AdfInline;
import dev.nthings.adf4j.ast.AdfNode;
import dev.nthings.adf4j.ast.BlockTaskItem;
import dev.nthings.adf4j.ast.BulletList;
import dev.nthings.adf4j.ast.DecisionItem;
import dev.nthings.adf4j.ast.DecisionList;
import dev.nthings.adf4j.ast.ListItem;
import dev.nthings.adf4j.ast.OrderedList;
import dev.nthings.adf4j.ast.Paragraph;
import dev.nthings.adf4j.ast.TaskItem;
import dev.nthings.adf4j.ast.TaskList;
import dev.nthings.adf4j.ast.TaskListContent;
import dev.nthings.adf4j.ast.TaskState;
import java.util.ArrayList;
import java.util.function.IntFunction;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

final class ListRenderer {

  private final BlockRenderer blockRenderer;
  private final InlineRenderer inlineRenderer;

  ListRenderer(BlockRenderer blockRenderer, InlineRenderer inlineRenderer) {
    this.blockRenderer = blockRenderer;
    this.inlineRenderer = inlineRenderer;
  }

  String renderTaskList(TaskList node, RenderContext context) {
    var items = new ArrayList<String>();
    var previousWasNested = false;
    for (var item : context.children(node, TaskListContent.class)) {
      var rendered = blockRenderer.renderBlock(item.node(), context.at(item));
      if (rendered.isEmpty()) {
        continue;
      }
      var nested = item.node() instanceof TaskList;
      if (nested && previousWasNested) {
        items.add("\n" + MarkdownBlocks.LIST_INDENT + MarkdownBlocks.LIST_SEPARATOR + "\n");
      }
      items.add(nested ? MarkdownBlocks.indent(rendered, MarkdownBlocks.LIST_INDENT) : rendered);
      previousWasNested = nested;
    }
    return String.join("\n", items);
  }

  String renderTaskItem(TaskItem node, RenderContext context) {
    return textItem(checkbox(node.state()), node, context);
  }

  String renderBlockTaskItem(BlockTaskItem node, RenderContext context) {
    return blockItem("-", checkbox(node.state()), node, context);
  }

  String renderBulletList(BulletList node, RenderContext context) {
    return renderListItems(node, context, _ -> "-");
  }

  String renderOrderedList(OrderedList node, RenderContext context) {
    var start = node.order();
    return renderListItems(node, context, index -> (start + index) + ".");
  }

  private String renderListItems(AdfNode list, RenderContext context, IntFunction<String> marker) {
    var rendered = new ArrayList<String>();
    for (var item : context.children(list, ListItem.class)) {
      rendered.add(blockItem(marker.apply(rendered.size()), "", item.node(), context.at(item)));
    }
    return String.join("\n", rendered);
  }

  String renderDecisionList(DecisionList node, RenderContext context) {
    return context.children(node, DecisionItem.class).stream()
        .map(item -> renderDecisionItem(item.node(), context.at(item)))
        .collect(Collectors.joining("\n"));
  }

  String renderDecisionItem(DecisionItem node, RenderContext context) {
    var state = node.state();
    var label = state == null || state.isBlank() ? "decision" : "decision:" + state;
    return textItem(context.session().writer().label(label), node, context);
  }

  private static String checkbox(@Nullable TaskState state) {
    return state == TaskState.DONE ? "[x]" : "[ ]";
  }

  // `lead` precedes the inline content of `item`, which `context` sits at, on its first line.
  private String textItem(String lead, AdfNode item, RenderContext context) {
    var content =
        inlineRenderer.renderInlineNodes(
            context.children(item, AdfInline.class), context.withLineStart(false));
    return withMarker("-", content.isBlank() ? lead : lead + " " + content);
  }

  // `lead` is a checkbox or nothing. An opening paragraph shares its line. Any other opening block
  // goes below, because `- ---` is a thematic break.
  private String blockItem(String marker, String lead, AdfNode item, RenderContext context) {
    var content = new StringBuilder(lead);
    var previous = lead;
    var opening = true;
    for (var block : context.children(item, AdfBlock.class)) {
      var onLeadLine = opening && block.node() instanceof Paragraph;
      var rendered =
          blockRenderer.renderBlock(
              block.node(), context.at(block).withLineStart(!onLeadLine || lead.isEmpty()));
      if (rendered.isEmpty()) {
        continue;
      }
      if (onLeadLine) {
        content.append(lead.isEmpty() ? "" : " ");
      } else {
        // After a bare marker a blank line ends the item.
        content.append(
            previous.isEmpty() ? "\n" : MarkdownBlocks.itemSeparator(previous, rendered));
      }
      content.append(rendered);
      previous = rendered;
      opening = false;
    }
    return withMarker(marker, content.toString());
  }

  // Subtrees render at column 0, so the width of the marker is added once, here.
  private static String withMarker(String marker, String content) {
    var indented = MarkdownBlocks.indent(content, " ".repeat(marker.length() + 1));
    // The first line is empty when its block goes below the marker.
    return marker + (indented.startsWith(" ") ? indented.substring(marker.length()) : indented);
  }
}
