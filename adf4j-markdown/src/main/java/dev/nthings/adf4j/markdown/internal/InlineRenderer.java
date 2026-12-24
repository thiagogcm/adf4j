package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.ast.AdfCard;
import dev.nthings.adf4j.ast.AdfInline;
import dev.nthings.adf4j.ast.AdfUnknown;
import dev.nthings.adf4j.ast.Date;
import dev.nthings.adf4j.ast.Emoji;
import dev.nthings.adf4j.ast.HardBreak;
import dev.nthings.adf4j.ast.InlineExtension;
import dev.nthings.adf4j.ast.MediaInline;
import dev.nthings.adf4j.ast.Mention;
import dev.nthings.adf4j.ast.Placeholder;
import dev.nthings.adf4j.ast.Status;
import dev.nthings.adf4j.ast.Text;
import dev.nthings.adf4j.ast.UnknownBlock;
import dev.nthings.adf4j.ast.UnknownInline;
import dev.nthings.adf4j.internal.AdfText;
import dev.nthings.adf4j.internal.Located;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// Renders inline nodes to one string, tracking line starts and spacing images in headings.
final class InlineRenderer {

  private final TextMarkRenderer markRenderer;
  private final MediaRenderer mediaRenderer;
  private final MacroRenderer macroRenderer;
  private final CardRenderer cardRenderer;

  InlineRenderer(
      TextMarkRenderer markRenderer,
      MediaRenderer mediaRenderer,
      MacroRenderer macroRenderer,
      CardRenderer cardRenderer) {
    this.markRenderer = markRenderer;
    this.mediaRenderer = mediaRenderer;
    this.macroRenderer = macroRenderer;
    this.cardRenderer = cardRenderer;
  }

  /// `startAtLineStart` applies leading-block escaping at column 0 (paragraphs, captions), not
  /// mid-line (headings, task items). Later nodes use their real column, whitespace-only inlines
  /// included. HEADING and GFM_CELL are one line, so nothing in them starts a line. In a heading
  /// an image takes a space from adjacent text (`![icon](src) Title`).
  String renderInlineNodes(
      List<Located<AdfInline>> nodes, RenderContext context, boolean startAtLineStart) {
    var inHeading = context.site() == InlineSite.HEADING;
    var hasLines = !inHeading && context.site() != InlineSite.GFM_CELL;
    var builder = new StringBuilder();
    var atLineStart = hasLines && startAtLineStart;
    @Nullable AdfInline previous = null;
    for (var run : runs(nodes, context.session())) {
      for (var source : run) {
        context.at(source).observeMarks(source.node());
      }
      var node = merged(run);
      var rendered = renderInline(node, context.at(run.getFirst()), atLineStart);
      if (rendered.isEmpty()) {
        continue;
      }
      if (inHeading && needsImageSeparator(previous, node, builder, rendered)) {
        builder.append(' ');
      }
      builder.append(rendered);
      previous = node;
      atLineStart = hasLines && MarkdownText.endsAtLineStart(builder, startAtLineStart);
    }
    return builder.toString();
  }

  /// Groups adjacent {@link Text} nodes that render alike, so they share one set of delimiters.
  /// Every other node is a run of its own.
  private List<List<Located<AdfInline>>> runs(
      List<Located<AdfInline>> nodes, RenderSession session) {
    var runs = new ArrayList<List<Located<AdfInline>>>(nodes.size());
    for (var located : nodes) {
      if (located.node() instanceof Text text
          && !runs.isEmpty()
          && runs.getLast().getFirst().node() instanceof Text first
          && markRenderer.rendersAlike(first.marks(), text.marks(), session)) {
        runs.getLast().add(located);
      } else {
        var run = new ArrayList<Located<AdfInline>>();
        run.add(located);
        runs.add(run);
      }
    }
    return runs;
  }

  /// The one node a run renders as.
  private static AdfInline merged(List<Located<AdfInline>> run) {
    var first = run.getFirst().node();
    if (run.size() == 1) {
      return first;
    }
    var text = new StringBuilder();
    for (var located : run) {
      text.append(((Text) located.node()).text());
    }
    return new Text(text.toString(), first.marks());
  }

  private String renderInline(AdfInline node, RenderContext context, boolean atLineStart) {
    var writer = context.session().writer();
    return switch (node) {
      case Text text -> renderText(text, context, atLineStart);
      case HardBreak _ -> hardBreakMarker(context);
      case AdfCard card -> cardRenderer.renderInlineCard(card, context);
      case MediaInline media -> mediaRenderer.renderMedia(media, context);
      // Attribute text escapes like literal text.
      case Date date -> writer.text(AdfText.dateFromTimestamp(date.timestamp()), atLineStart);
      case Emoji emoji -> writer.text(AdfText.emojiLabel(emoji), atLineStart);
      case Mention mention -> writer.text(AdfText.mentionLabel(mention), atLineStart);
      case Placeholder placeholder -> writer.text(placeholder.text(), atLineStart);
      case Status status -> writer.label(AdfText.statusLabel(status));
      case InlineExtension extension ->
          macroRenderer.renderExtension(extension, context, atLineStart);
      case UnknownInline unknown -> renderUnknown(unknown, context);
    };
  }

  private static boolean needsImageSeparator(
      @Nullable AdfInline previous, AdfInline current, StringBuilder builder, String rendered) {
    if (!(previous instanceof MediaInline) && !(current instanceof MediaInline)) {
      return false;
    }
    if (builder.isEmpty()) {
      return false;
    }
    return !Character.isWhitespace(builder.charAt(builder.length() - 1))
        && !Character.isWhitespace(rendered.charAt(0));
  }

  private String renderText(Text text, RenderContext context, boolean atLineStart) {
    var value =
        TextMarkRenderer.hasCode(text.marks())
            ? text.text()
            : context.session().writer().text(text.text(), atLineStart);
    return markRenderer.applyMarks(value, text.marks(), context);
  }

  private String hardBreakMarker(RenderContext context) {
    return switch (context.site()) {
      // A break ends the ATX heading.
      case HEADING -> " ";
      // Cells: one "\n" (a <br> after unwrap), not the two-space form.
      case GFM_CELL, HTML_CELL -> "\n";
      // collapseHardBreaks turns the two-space break into a plain newline.
      case BODY -> context.session().markdown().collapseHardBreaks() ? "\n" : "  \n";
    };
  }

  // Block and inline unknowns share one policy; only wording and raw form differ.
  String renderUnknown(AdfUnknown node, RenderContext context) {
    var policy = context.session().unknownNodePolicy();
    context.session().events().unknownNode(node, context.path(), policy);
    return switch (policy) {
      // Recording the node under FAIL has already stopped the rendering.
      case SKIP, FAIL -> "";
      case PRESERVE_RAW -> {
        var rawJson = node.rawJson();
        if (rawJson.isBlank()) {
          yield "";
        }
        yield node instanceof UnknownBlock
            ? MarkdownText.fencedCodeBlock(rawJson, "json")
            : MarkdownText.inlineCodeSpan(rawJson);
      }
      case PLACEHOLDER -> context.session().writer().label(AdfText.unsupportedLabel(node));
    };
  }
}
