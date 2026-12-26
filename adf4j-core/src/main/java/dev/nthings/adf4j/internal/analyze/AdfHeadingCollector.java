package dev.nthings.adf4j.internal.analyze;

import dev.nthings.adf4j.ast.AdfCard;
import dev.nthings.adf4j.ast.AdfExtension;
import dev.nthings.adf4j.ast.AdfInline;
import dev.nthings.adf4j.ast.AdfNode;
import dev.nthings.adf4j.ast.Date;
import dev.nthings.adf4j.ast.Emoji;
import dev.nthings.adf4j.ast.Extension;
import dev.nthings.adf4j.ast.HardBreak;
import dev.nthings.adf4j.ast.Heading;
import dev.nthings.adf4j.ast.InlineExtension;
import dev.nthings.adf4j.ast.MediaInline;
import dev.nthings.adf4j.ast.Mention;
import dev.nthings.adf4j.ast.Placeholder;
import dev.nthings.adf4j.ast.Status;
import dev.nthings.adf4j.ast.Text;
import dev.nthings.adf4j.ast.UnknownInline;
import dev.nthings.adf4j.internal.AdfText;
import dev.nthings.adf4j.internal.Located;
import dev.nthings.adf4j.internal.Strings;
import dev.nthings.adf4j.internal.analyze.ConfluenceMacro.Anchor;
import dev.nthings.adf4j.internal.analyze.ConfluenceMacro.Chart;
import dev.nthings.adf4j.internal.analyze.ConfluenceMacro.ExcerptInclude;
import dev.nthings.adf4j.internal.analyze.ConfluenceMacro.Iframe;
import dev.nthings.adf4j.internal.analyze.ConfluenceMacro.InlineMediaImage;
import dev.nthings.adf4j.internal.analyze.ConfluenceMacro.LegacyChart;
import dev.nthings.adf4j.internal.analyze.ConfluenceMacro.Toc;
import dev.nthings.adf4j.internal.analyze.ConfluenceMacro.ViewPdf;
import dev.nthings.adf4j.metadata.OutlineHeading;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import org.jspecify.annotations.Nullable;

/// Collects headings, source occurrence paths, toc level ranges, and explicit anchors during the
/// {@link AdfNodeWalker} pass. {@link #build()} derives each slug. One instance per document.
final class AdfHeadingCollector {

  private final UnknownNodePolicy unknownNodePolicy;
  private final BiFunction<AdfCard, String, @Nullable String> cardTitle;
  private final Set<String> reservedAnchors;
  private final List<Located<Heading>> headings = new ArrayList<>();
  private final List<TocLevelRange> tocRanges = new ArrayList<>();
  private final Set<String> explicitAnchors = new HashSet<>();
  private final Map<String, String> anchorsByLegacyId = new LinkedHashMap<>();

  AdfHeadingCollector(
      UnknownNodePolicy unknownNodePolicy,
      BiFunction<AdfCard, String, @Nullable String> cardTitle,
      Set<String> reservedAnchors) {
    this.unknownNodePolicy = unknownNodePolicy;
    this.cardTitle = cardTitle;
    this.reservedAnchors = reservedAnchors;
  }

  void visit(AdfNode node, String path) {
    switch (node) {
      case Heading heading -> headings.add(new Located<>(heading, path));
      case Extension extension -> recordMacro(extension);
      case InlineExtension extension -> recordMacro(extension);
      default -> {}
    }
  }

  // Slugs avoid the reserved anchors, and every explicit one, wherever it sits.
  HeadingOutline build() {
    var slugger = new HeadingSlugger(explicitAnchors, reservedAnchors);
    var ownSlugger =
        reservedAnchors.isEmpty() ? null : new HeadingSlugger(explicitAnchors, Set.of());
    var renamed = new HashSet<String>();
    var headingsByPath = new LinkedHashMap<String, OutlineHeading>();
    for (var occurrence : headings) {
      var heading = occurrence.node();
      var text = plainText(Located.children(heading, occurrence.path(), AdfInline.class));
      if (text.isBlank()) {
        continue;
      }
      var anchor = HeadingContent.extractAnchorId(heading.content());
      if (anchor == null) {
        var base = HeadingSlugger.baseSlug(text);
        anchor = slugger.uniqueSlug(base);
        if (ownSlugger != null && !anchor.equals(ownSlugger.uniqueSlug(base))) {
          renamed.add(anchor);
        }
      }
      headingsByPath.put(
          occurrence.path(),
          new OutlineHeading(AdfText.clampHeadingLevel(heading.level()), text, anchor));
    }
    return new HeadingOutline(
        headingsByPath, tocRanges, explicitAnchors, anchorsByLegacyId, renamed);
  }

  private void recordMacro(AdfExtension extension) {
    switch (ConfluenceMacro.of(extension)) {
      case Toc(var range) -> tocRanges.add(range);
      case Anchor(var id, var legacyId) when id != null -> {
        explicitAnchors.add(id);
        if (legacyId != null) {
          anchorsByLegacyId.putIfAbsent(legacyId, id);
        }
      }
      default -> {}
    }
  }

  private String plainText(List<Located<AdfInline>> content) {
    var builder = new StringBuilder();
    var afterImage = false;
    for (var located : content) {
      var node = located.node();
      var fragment = plainText(node, located.path());
      if (fragment.isEmpty()) {
        continue;
      }
      var image = HeadingContent.isImage(node);
      // As rendered, an image never touches the text beside it.
      if ((image || afterImage)
          && !builder.isEmpty()
          && !Character.isWhitespace(builder.charAt(builder.length() - 1))
          && !Character.isWhitespace(fragment.charAt(0))) {
        builder.append(' ');
      }
      builder.append(fragment);
      afterImage = image;
    }
    return Strings.collapseLineBreaks(builder.toString()).strip();
  }

  // Macros count with their fallback label; a custom renderer's answer is unknown here.
  private String plainText(AdfInline node, String path) {
    return switch (node) {
      case Text text -> text.text();
      case HardBreak _ -> " ";
      case Emoji emoji -> AdfText.emojiLabel(emoji);
      case Mention mention -> AdfText.mentionLabel(mention);
      case Status status -> "[" + AdfText.statusLabel(status) + "]";
      case AdfCard card ->
          Objects.requireNonNullElse(
              Strings.firstNonBlank(cardTitle.apply(card, path), card.url()),
              "[" + AdfText.INLINE_CARD_LABEL + "]");
      case MediaInline media -> AdfText.mediaAlt(media);
      case Date date -> AdfText.dateFromTimestamp(date.timestamp());
      case Placeholder _ -> "";
      case InlineExtension extension -> extensionText(extension);
      case UnknownInline unknown ->
          switch (unknownNodePolicy) {
            case PLACEHOLDER -> "[" + AdfText.unsupportedLabel(unknown) + "]";
            case PRESERVE_RAW -> unknown.rawJson();
            case SKIP, FAIL -> "";
          };
    };
  }

  private static String extensionText(InlineExtension extension) {
    return switch (ConfluenceMacro.of(extension)) {
      case InlineMediaImage(var media) -> AdfText.mediaAlt(media);
      case Anchor _ -> "";
      case Chart chart -> chart.label();
      case Iframe _ -> Iframe.LABEL;
      case ViewPdf pdf -> pdf.label();
      case ExcerptInclude include -> "[" + include.label() + "]";
      case LegacyChart chart -> authoredTextOr(chart.label(), extension);
      default -> authoredTextOr(AdfText.extensionPlaceholder(extension), extension);
    };
  }

  private static String authoredTextOr(String label, InlineExtension extension) {
    var text = Strings.firstNonBlank(extension.text());
    return text != null ? text : "[" + label + "]";
  }
}
