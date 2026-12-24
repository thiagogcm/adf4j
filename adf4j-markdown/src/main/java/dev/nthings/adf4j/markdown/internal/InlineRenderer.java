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
import dev.nthings.adf4j.markdown.internal.TextMarkRenderer.Style;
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

  /// The first node sits where `context` does, and each later one at its real column, past
  /// whitespace-only inlines. In a heading an image takes a space from adjacent text
  /// (`![icon](src) Title`).
  String renderInlineNodes(List<Located<AdfInline>> nodes, RenderContext context) {
    var inHeading = context.site() == InlineSite.HEADING;
    var builder = new StringBuilder();
    var lineStart = context.lineStart();
    @Nullable AdfInline previous = null;
    for (var run : runs(nodes, context.session())) {
      for (var source : run.nodes()) {
        context.at(source).observeMarks(source.node());
      }
      var node = run.merged();
      var rendered =
          renderInline(node, context.at(run.nodes().getFirst()).withLineStart(lineStart));
      if (rendered.isEmpty()) {
        continue;
      }
      if (inHeading && needsImageSeparator(previous, node, builder, rendered)) {
        builder.append(' ');
      }
      builder.append(rendered);
      previous = node;
      lineStart = MarkdownText.endsAtLineStart(builder, context.lineStart());
    }
    return builder.toString();
  }

  /// Nodes that render as one: any single node, or adjacent {@link Text} nodes of the same `style`,
  /// which share one set of delimiters.
  private record Run(List<Located<AdfInline>> nodes, @Nullable Style style) {

    AdfInline merged() {
      var first = nodes.getFirst().node();
      if (nodes.size() == 1) {
        return first;
      }
      var text = new StringBuilder();
      for (var located : nodes) {
        text.append(((Text) located.node()).text());
      }
      return new Text(text.toString(), first.marks());
    }
  }

  private static List<Run> runs(List<Located<AdfInline>> nodes, RenderSession session) {
    var runs = new ArrayList<Run>(nodes.size());
    for (var located : nodes) {
      var style =
          located.node() instanceof Text text
              ? TextMarkRenderer.style(text.marks(), session)
              : null;
      if (style != null && !runs.isEmpty() && style.equals(runs.getLast().style())) {
        runs.getLast().nodes().add(located);
      } else {
        var run = new ArrayList<Located<AdfInline>>();
        run.add(located);
        runs.add(new Run(run, style));
      }
    }
    return runs;
  }

  private String renderInline(AdfInline node, RenderContext context) {
    var writer = context.session().writer();
    var atLineStart = context.atLineStart();
    return switch (node) {
      case Text text -> renderText(text, context);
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

  private String renderText(Text text, RenderContext context) {
    var value =
        TextMarkRenderer.hasCode(text.marks())
            ? text.text()
            : context.session().writer().text(text.text(), context.atLineStart());
    return markRenderer.applyMarks(value, text.marks(), context);
  }

  private String hardBreakMarker(RenderContext context) {
    return switch (context.site()) {
      // A break ends the ATX heading.
      case HEADING -> " ";
      // The cell turns it into a <br>.
      case GFM_CELL -> "\n";
      // collapseHardBreaks turns the two-space break into a plain newline.
      case BODY -> context.session().markdown().collapseHardBreaks() ? "\n" : "  \n";
    };
  }

  // Block and inline unknowns share one policy; only wording and raw form differ.
  String renderUnknown(AdfUnknown node, RenderContext context) {
    var policy = context.session().unknownNodePolicy();
    context.session().events().unknownNode(node, context.path());
    return switch (policy) {
      // Recording the node under FAIL fails the conversion.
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
