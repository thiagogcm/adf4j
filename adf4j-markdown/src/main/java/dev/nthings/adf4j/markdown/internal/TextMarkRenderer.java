package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.ast.AdfMark;
import dev.nthings.adf4j.ast.Alignment;
import dev.nthings.adf4j.ast.Annotation;
import dev.nthings.adf4j.ast.BackgroundColor;
import dev.nthings.adf4j.ast.Border;
import dev.nthings.adf4j.ast.Breakout;
import dev.nthings.adf4j.ast.Code;
import dev.nthings.adf4j.ast.DataConsumer;
import dev.nthings.adf4j.ast.Em;
import dev.nthings.adf4j.ast.FontSize;
import dev.nthings.adf4j.ast.Fragment;
import dev.nthings.adf4j.ast.Indentation;
import dev.nthings.adf4j.ast.Link;
import dev.nthings.adf4j.ast.Strike;
import dev.nthings.adf4j.ast.Strong;
import dev.nthings.adf4j.ast.SubSup;
import dev.nthings.adf4j.ast.TextColor;
import dev.nthings.adf4j.ast.Underline;
import dev.nthings.adf4j.ast.UnknownMark;
import dev.nthings.adf4j.internal.AdfText;
import dev.nthings.adf4j.internal.CssSafety;
import dev.nthings.adf4j.internal.LinkedPage;
import dev.nthings.adf4j.internal.Strings;
import dev.nthings.adf4j.internal.analyze.HeadingOutline;
import dev.nthings.adf4j.markdown.internal.InlineFragment.Delimited;
import dev.nthings.adf4j.markdown.internal.InlineFragment.Kind;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/// Applies inline marks to text, and block marks (indentation, alignment) to whole blocks.
final class TextMarkRenderer {

  // One NBSP per indent step: 4+ leading ASCII spaces open an indented code block.
  private static final String INDENT_UNIT = "    ";

  /// A mark's effect on text, applied in `rank` order.
  sealed interface MarkEffect {

    int rank();
  }

  /// Marks that Markdown has delimiters for. {@link InlineJoiner} writes them.
  private enum Delimiter implements MarkEffect {
    STRONG,
    EM,
    STRIKE;

    @Override
    public int rank() {
      return ordinal();
    }
  }

  private record Tag(int rank, String name) implements MarkEffect {}

  private record Css(int rank, String declaration) implements MarkEffect {}

  /// `page` is what the resolvers look up. Links that can resolve differently differ here without a
  /// resolver call.
  record LinkTarget(String href, @Nullable String title, @Nullable LinkedPage page) {}

  /// Effective style: `effects` by rank, where a later mark replaces an earlier one of the same
  /// rank. A code mark makes the text literal and drops the effects. Equal styles render
  /// identically. Finding it calls no resolver, so different hrefs stay apart even when a
  /// `PageLinkResolver` maps them to one page.
  record Style(boolean code, Map<Integer, MarkEffect> effects, @Nullable LinkTarget link) {
    private static final Style PLAIN = new Style(false, Map.of(), null);
  }

  private TextMarkRenderer() {}

  /// {@link #mark} for content with nothing beside it.
  static String applyMarks(String value, List<AdfMark> marks, RenderContext context) {
    return marks.isEmpty()
        ? value
        : BlockRenderer.join(
            new InlineJoiner().append(mark(value, marks, context)).finish(), context);
  }

  // Inside-out: format marks (canonical order), visual <span>, then the link outermost.
  // `context` sits at the node carrying `marks`.
  static InlineFragment mark(String value, List<AdfMark> marks, RenderContext context) {
    return mark(value, marks, style(marks, context.session()), context);
  }

  static InlineFragment mark(
      String value, List<AdfMark> marks, Style style, RenderContext context) {
    var link = style.link();
    if (!style.code() && (link != null || !style.effects().isEmpty())) {
      value = MarkdownText.withoutBlankLines(value);
    }
    var rendered =
        style.code()
            ? InlineFragment.of(MarkdownText.inlineCodeSpan(value))
            : applyEffects(value, style.effects());
    if (link == null) {
      return rendered;
    }
    // The effective (last) link mark is the one a resolver call reports.
    var linkPath = context.markPath(AdfText.effectiveLinkIndex(marks));
    // One space keeps a link over blank text a link, with nothing more to read than in ADF.
    var label = !style.code() && value.isBlank() ? InlineFragment.of(" ") : rendered;
    return applyLink(label, link, linkPath, context);
  }

  /// Which of a node's `marks` change how content looks but leave no trace in the output. Code is
  /// literal, so beside a code mark every such mark is lost. Otherwise a mark is lost when Markdown
  /// has no form for it: without `htmlVisualMarks`, or when its value is unsafe. Alignment is a
  /// block mark, lost only without `htmlVisualMarks`.
  static Predicate<AdfMark> omittedFrom(List<AdfMark> marks, boolean htmlVisualMarks) {
    var code = hasCode(marks);
    return mark ->
        switch (mark) {
          case Strong _,
              Em _,
              Strike _,
              Underline _,
              SubSup _,
              TextColor _,
              BackgroundColor _,
              FontSize _,
              Border _ ->
              code || effect(mark, htmlVisualMarks) == null;
          case Alignment _ -> !htmlVisualMarks;
          default -> false;
        };
  }

  /// Whether text with these marks is literal, so it is not escaped.
  private static boolean hasCode(List<AdfMark> marks) {
    for (var mark : marks) {
      if (mark instanceof Code) {
        return true;
      }
    }
    return false;
  }

  static Style style(List<AdfMark> marks, RenderSession session) {
    if (marks.isEmpty()) {
      return Style.PLAIN;
    }
    var code = hasCode(marks);
    var effects = new TreeMap<Integer, MarkEffect>();
    if (!code) {
      var visual = session.markdown().htmlVisualMarks();
      for (var mark : marks) {
        var effect = effect(mark, visual);
        if (effect != null) {
          effects.put(effect.rank(), effect);
        }
      }
    }
    return new Style(code, effects, linkTarget(marks, session));
  }

  private static @Nullable MarkEffect effect(AdfMark mark, boolean visual) {
    return switch (mark) {
      case Strong _ -> Delimiter.STRONG;
      case Em _ -> Delimiter.EM;
      case Strike _ -> Delimiter.STRIKE;
      case SubSup s when "sup".equalsIgnoreCase(s.subSupType()) -> new Tag(3, "sup");
      case SubSup s when "sub".equalsIgnoreCase(s.subSupType()) -> new Tag(3, "sub");
      case Underline _ -> new Tag(4, "u");
      case FontSize size when visual -> css(5, "font-size", size.fontSize());
      case TextColor color when visual -> css(6, "color", color.color());
      case BackgroundColor color when visual -> css(7, "background-color", color.color());
      case Border border when visual -> border(8, border);
      // An unknown subsup type stays unwrapped, not guessed. Code and links are not formatting
      // (see style); every other mark here leaves the text unchanged.
      case SubSup _,
          FontSize _,
          TextColor _,
          BackgroundColor _,
          Border _,
          Code _,
          Link _,
          Alignment _,
          Indentation _,
          UnknownMark _,
          Annotation _,
          Breakout _,
          DataConsumer _,
          Fragment _ ->
          null;
    };
  }

  private static @Nullable LinkTarget linkTarget(List<AdfMark> marks, RenderSession session) {
    var link = AdfText.effectiveLink(marks);
    if (link == null) {
      return null;
    }
    var href = Strings.firstNonBlank(link.href());
    if (href == null) {
      return null;
    }
    return new LinkTarget(
        href,
        Strings.firstNonBlank(link.title()),
        session.resources().linkedPage(href, link.attrs()));
  }

  // Whitespace around the text stays outside the marks. Blank text takes none.
  private static InlineFragment applyEffects(String value, Map<Integer, MarkEffect> effects) {
    if (value.isBlank() || effects.isEmpty()) {
      return InlineFragment.of(value);
    }
    var start = value.length() - value.stripLeading().length();
    var end = value.stripTrailing().length();
    var rendered = delimit(value.substring(start, end), effects);
    var declarations = new ArrayList<String>();
    for (var effect : effects.values()) {
      switch (effect) {
        case Delimiter _ -> {}
        case Tag(_, var name) -> rendered = rendered.wrap("<" + name + ">", "</" + name + ">");
        case Css css -> declarations.add(css.declaration());
      }
    }
    // Opt-in: visual-only marks become one combined <span style>, not dropped.
    if (!declarations.isEmpty()) {
      rendered =
          rendered.wrap("<span style=\"" + String.join("; ", declarations) + "\">", "</span>");
    }
    return rendered.wrap(value.substring(0, start), value.substring(end));
  }

  // Delimiters do not work beside a no-break space either, so it stays outside them.
  private static InlineFragment delimit(String value, Map<Integer, MarkEffect> effects) {
    var strong = effects.containsKey(Delimiter.STRONG.rank());
    var em = effects.containsKey(Delimiter.EM.rank());
    var strike = effects.containsKey(Delimiter.STRIKE.rank());
    var start = 0;
    var end = value.length();
    while (start < end && MarkdownText.isWhitespace(value.charAt(start))) {
      start++;
    }
    while (start < end && MarkdownText.isWhitespace(value.charAt(end - 1))) {
      end--;
    }
    return start == end || !(strong || em || strike)
        ? InlineFragment.of(value)
        : new InlineFragment(
            value.substring(0, start),
            new Delimited(value.substring(start, end), strong, em, strike),
            value.substring(end),
            Kind.MARKUP);
  }

  // A PageLinkResolver rewrites the destination only; the visible label is untouched.
  private static InlineFragment applyLink(
      InlineFragment label, LinkTarget link, String linkPath, RenderContext context) {
    var session = context.session();
    var resolved = session.resources().pageUrl(link.page(), link.href(), linkPath);
    var destination = resolved == null ? withinDocument(link.href(), session) : resolved;
    return label.wrap("[", MarkdownText.linkEnd(destination, link.title()));
  }

  // Confluence names a section in its own way. Any other link stays as it is.
  private static String withinDocument(String href, RenderSession session) {
    if (!href.startsWith("#")) {
      return href;
    }
    var fragment = href.substring(1);
    var anchor =
        session.headingOutline().anchorOf(fragment, session.environment().document().title());
    // The encoded form of an anchor leads to it too.
    return anchor == null || anchor.equals(HeadingOutline.decoded(fragment)) ? href : "#" + anchor;
  }

  // Values are untrusted ADF JSON: anything outside a known-safe shape drops the declaration.
  private static @Nullable MarkEffect css(int rank, String property, @Nullable String value) {
    var safe = CssSafety.safeValue(value);
    return safe == null ? null : new Css(rank, property + ":" + safe);
  }

  private static @Nullable MarkEffect border(int rank, Border border) {
    var size = CssSafety.safeNumber(border.size());
    var color = CssSafety.safeValue(border.color());
    if (size == null || color == null) {
      return null;
    }
    return new Css(rank, "border:" + size + "px solid " + color);
  }

  // <div align> for center/end alignment, when htmlVisualMarks is on.
  static String alignmentWrap(String body, List<AdfMark> marks, RenderContext context) {
    if (!context.session().markdown().htmlVisualMarks() || body.isBlank()) {
      return body;
    }
    for (var mark : marks) {
      if (mark instanceof Alignment alignment) {
        var align =
            switch (alignment.align()) {
              case CENTER -> "center";
              case END -> "right";
              case null -> null;
            };
        if (align != null) {
          // The blank lines make CommonMark parse the body as Markdown, not as raw HTML. A pipe
          // cell is inline already.
          var gap = context.site() == InlineSite.GFM_CELL ? "" : "\n\n";
          return "<div align=\"" + align + "\">" + gap + body + gap + "</div>";
        }
      }
    }
    return body;
  }

  // NBSP run for the first indenting Indentation mark (level clamped to 6), else "".
  static String indentationPrefix(List<AdfMark> marks) {
    for (var mark : marks) {
      if (mark instanceof Indentation indentation && indentation.level() > 0) {
        return INDENT_UNIT.repeat(Math.min(indentation.level(), 6));
      }
    }
    return "";
  }
}
