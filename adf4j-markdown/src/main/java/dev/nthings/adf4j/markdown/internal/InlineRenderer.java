package dev.nthings.adf4j.markdown.internal;

import static java.util.Objects.requireNonNull;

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
import dev.nthings.adf4j.internal.analyze.HeadingContent;
import dev.nthings.adf4j.markdown.internal.TextMarkRenderer.Style;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// Renders inline nodes to one string, tracking line starts and spacing images in headings.
final class InlineRenderer {

  private InlineRenderer() {}

  static String renderInlineNodes(List<Located<AdfInline>> nodes, RenderContext context) {
    return BlockRenderer.join(renderParagraphs(nodes, context), context);
  }

  /// Fast path for a single unmarked {@link Text} node: avoids `Run`, `InlineJoiner`, and
  /// `Located` allocations while preserving escaping and bare-URL protection.
  static String renderPlainText(String text, RenderContext context) {
    if (text.isEmpty()) {
      return "";
    }
    var escaped = context.session().writer().text(text, context.atLineStart());
    if (escaped.isBlank()) {
      return "";
    }
    var bareUrls = new ArrayList<Integer>();
    MarkdownText.appendBareUrlBreaks(escaped, 0, bareUrls);
    return MarkdownText.breakBareUrls(escaped, bareUrls);
  }

  /// One paragraph, unless an excerpt among `nodes` holds whole blocks: those stand between the
  /// paragraphs around them.
  ///
  /// The first node sits where `context` does, and each later one at its real column, past
  /// whitespace-only inlines. In a heading an image takes a space from adjacent text
  /// (`![icon](src) Title`).
  static List<InlineFragment> renderParagraphs(
      List<Located<AdfInline>> nodes, RenderContext context) {
    var inHeading = context.site() == InlineSite.HEADING;
    var joiner = new InlineJoiner();
    var lineStart = context.lineStart();
    @Nullable AdfInline previous = null;
    for (var run : runs(nodes, context.session())) {
      for (var source : run.nodes()) {
        context.at(source).observeMarks(source.node());
      }
      var node = run.merged();
      var rendered =
          renderInline(
              node, run.style(), context.at(run.nodes().getFirst()).withLineStart(lineStart));
      if (rendered.isEmpty()) {
        continue;
      }
      if (inHeading && needsImageSeparator(previous, node, joiner, rendered)) {
        joiner.append(InlineFragment.of(" "));
      }
      joiner.append(rendered);
      previous = node;
      lineStart = joiner.endsAtLineStart(context.lineStart());
    }
    return joiner.finish();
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
      if (located.node() instanceof Placeholder) {
        // It shows nothing, so the text on its two sides is one run.
        continue;
      }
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

  private static InlineFragment renderInline(
      AdfInline node, @Nullable Style style, RenderContext context) {
    return switch (node) {
      case Text text -> renderText(text, style, context);
      case HardBreak _ -> InlineFragment.of(hardBreakMarker(context));
      case AdfCard card -> InlineFragment.of(CardRenderer.renderInlineCard(card, context));
      case MediaInline media -> InlineFragment.of(MediaRenderer.renderMedia(media, context));
      case Date date -> literal(AdfText.dateFromTimestamp(date.timestamp()), context);
      case Emoji emoji -> literal(AdfText.emojiLabel(emoji), context);
      case Mention mention -> literal(AdfText.mentionLabel(mention), context);
      case Placeholder _ -> InlineFragment.of("");
      case Status status ->
          InlineFragment.of(context.session().writer().label(AdfText.statusLabel(status)));
      case InlineExtension extension -> MacroRenderer.renderInlineExtension(extension, context);
      case UnknownInline unknown -> InlineFragment.of(renderUnknown(unknown, context));
    };
  }

  // Attribute text escapes like literal text.
  private static InlineFragment literal(@Nullable String value, RenderContext context) {
    return InlineFragment.of(context.session().writer().text(value, context.atLineStart()))
        .asLiteral();
  }

  private static boolean needsImageSeparator(
      @Nullable AdfInline previous,
      AdfInline current,
      InlineJoiner joiner,
      InlineFragment rendered) {
    if (!HeadingContent.isImage(previous) && !HeadingContent.isImage(current)) {
      return false;
    }
    return !joiner.isEmpty() && !joiner.endsWithWhitespace() && !rendered.startsWithWhitespace();
  }

  private static InlineFragment renderText(
      Text text, @Nullable Style style, RenderContext context) {
    // `runs` gives every text a style.
    var resolvedStyle = requireNonNull(style);
    if (resolvedStyle.code()) {
      return TextMarkRenderer.mark(text.text(), text.marks(), resolvedStyle, context);
    }
    var value = context.session().writer().text(text.text(), context.atLineStart());
    var rendered = TextMarkRenderer.mark(value, text.marks(), resolvedStyle, context);
    return resolvedStyle.link() == null ? rendered.asLiteral() : rendered;
  }

  private static String hardBreakMarker(RenderContext context) {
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
  static String renderUnknown(AdfUnknown node, RenderContext context) {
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
