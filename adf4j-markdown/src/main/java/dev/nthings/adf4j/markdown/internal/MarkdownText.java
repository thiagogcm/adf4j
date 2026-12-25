package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.internal.Strings;
import dev.nthings.adf4j.internal.UrlSafety;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/// Markdown constructs that no option changes. {@link MarkdownWriter} escapes literal text.
final class MarkdownText {

  private static final Pattern LINE_BREAK_PATTERN = Pattern.compile("\\R");

  private static final Pattern BLANK_LINES = Pattern.compile("\n(?:[ \t]*\n)+");

  private static final Pattern ENTITY_START = Pattern.compile("&(?=#?\\w+;)");

  // At the end it would escape what closes the destination.
  private static final Pattern ESCAPING_BACKSLASH = Pattern.compile("\\\\(?=\\p{Punct}|$)");

  // Markdown permits web destinations and the library's inert resource placeholders.
  static final Set<String> URL_SCHEMES =
      Set.of("http", "https", "mailto", "tel", "ftp", "ftps", "media", "attachment");

  private MarkdownText() {}

  static List<String> splitLines(String value) {
    return Arrays.asList(LINE_BREAK_PATTERN.split(value, -1));
  }

  /// Whether text appended to `text` opens a line: only whitespace after the last break, or no
  /// break and `startedAtLineStart`.
  static boolean endsAtLineStart(CharSequence text, boolean startedAtLineStart) {
    for (var i = text.length() - 1; i >= 0; i--) {
      var c = text.charAt(i);
      if (c == '\n') {
        return true;
      }
      if (!Character.isWhitespace(c)) {
        return false;
      }
    }
    return startedAtLineStart;
  }

  /// `markdown` without its blank lines, one of which would end the construct that holds it.
  static String withoutBlankLines(String markdown) {
    return BLANK_LINES.matcher(markdown).replaceAll("\n");
  }

  /// What CommonMark calls Unicode whitespace. Unlike {@link Character#isWhitespace(int)}, it
  /// includes the no-break spaces.
  static boolean isWhitespace(int codePoint) {
    return switch (codePoint) {
      case '\t', '\n', '\f', '\r' -> true;
      default -> Character.getType(codePoint) == Character.SPACE_SEPARATOR;
    };
  }

  /// Punctuation in every version of CommonMark: Unicode punctuation, and the ASCII symbols.
  static boolean isPunctuation(int codePoint) {
    return switch (Character.getType(codePoint)) {
      case Character.CONNECTOR_PUNCTUATION,
          Character.DASH_PUNCTUATION,
          Character.START_PUNCTUATION,
          Character.END_PUNCTUATION,
          Character.INITIAL_QUOTE_PUNCTUATION,
          Character.FINAL_QUOTE_PUNCTUATION,
          Character.OTHER_PUNCTUATION ->
          true;
      default -> codePoint < 0x80 && isSymbol(codePoint);
    };
  }

  /// A Unicode symbol, such as `→` or an emoji. It is punctuation only since CommonMark 0.31, and
  /// GitHub reads an older version.
  static boolean isSymbol(int codePoint) {
    return switch (Character.getType(codePoint)) {
      case Character.MATH_SYMBOL,
          Character.CURRENCY_SYMBOL,
          Character.MODIFIER_SYMBOL,
          Character.OTHER_SYMBOL ->
          true;
      default -> false;
    };
  }

  /// For each bare URL in the literal text `markdown`, where a backslash stops GitHub from linking
  /// it: before the `://` of a scheme, or the first dot of `www.`.
  static List<Integer> bareUrlBreaks(String markdown) {
    var breaks = new ArrayList<Integer>();
    // All text passes through here, so this is a plain loop instead of a regular expression.
    for (var i = 0; i < markdown.length(); i++) {
      var c = markdown.charAt(i);
      if (c == '.' && endsWithWord(markdown, i, "www")
          || c == ':'
              && markdown.startsWith("://", i)
              && (endsWithWord(markdown, i, "https")
                  || endsWithWord(markdown, i, "http")
                  || endsWithWord(markdown, i, "ftp"))) {
        breaks.add(i);
      }
    }
    return breaks;
  }

  // Whether `word`, in any letter case and with no letter before it, ends at `end`. Letters are
  // those of ASCII.
  private static boolean endsWithWord(String text, int end, String word) {
    var start = end - word.length();
    if (start < 0 || start > 0 && isAsciiLetter(text.charAt(start - 1))) {
      return false;
    }
    for (var i = 0; i < word.length(); i++) {
      if (toAsciiLowerCase(text.charAt(start + i)) != word.charAt(i)) {
        return false;
      }
    }
    return true;
  }

  private static boolean isAsciiLetter(char c) {
    var lower = toAsciiLowerCase(c);
    return lower >= 'a' && lower <= 'z';
  }

  private static char toAsciiLowerCase(char c) {
    return c >= 'A' && c <= 'Z' ? (char) (c + ('a' - 'A')) : c;
  }

  /// Whether GitHub, which links the bare URL around `index` up to the next whitespace, takes
  /// Markdown for a part of it. Punctuation at the end stays out of the link.
  static boolean bareUrlHidesMarkup(CharSequence markdown, int index) {
    var end = index;
    var openParentheses = 0;
    // GitHub counts only ASCII whitespace here.
    while (end < markdown.length() && " \t\n\f\r<".indexOf(markdown.charAt(end)) < 0) {
      openParentheses += parenthesis(markdown.charAt(end));
      end++;
    }
    while (end > index && endsBareUrl(markdown.charAt(end - 1), openParentheses)) {
      end--;
      openParentheses -= parenthesis(markdown.charAt(end));
    }
    return markdown.subSequence(index, end).chars().anyMatch(c -> "\\*~`[".indexOf(c) >= 0);
  }

  private static boolean endsBareUrl(char c, int openParentheses) {
    return c == ')' ? openParentheses < 0 : "?!.,:*_~'\"".indexOf(c) >= 0;
  }

  private static int parenthesis(char c) {
    return c == '(' ? 1 : c == ')' ? -1 : 0;
  }

  /// The `](url "title")` that ends a link after its label, with a sanitized destination and a
  /// one-line title, if any.
  static String linkEnd(String url, @Nullable String title) {
    var suffix = title == null ? "" : " \"" + escapeLinkTitle(title) + "\"";
    return "](" + escapeUrlDestination(url) + suffix + ")";
  }

  // A newline in the title breaks the link parse.
  private static String escapeLinkTitle(String title) {
    return escapeEntities(
        Strings.collapseLineBreaks(title).replace("\\", "\\\\").replace("\"", "\\\""));
  }

  // GitHub decodes entities in destinations and titles even after a backslash.
  private static String escapeEntities(String value) {
    return ENTITY_START.matcher(value).replaceAll("&amp;");
  }

  /// Fenced code block; the fence outlasts any backtick run in `content` (minimum three).
  static String fencedCodeBlock(String content, @Nullable String language) {
    var ticks = "`".repeat(Math.max(3, longestBacktickRun(content) + 1));
    // One clean token: a backtick or a newline breaks the fence.
    var info =
        language == null ? "" : Strings.collapseLineBreaks(language.replace("`", "")).strip();
    var openingFence = (ticks + info).stripTrailing();
    return (openingFence + "\n" + content + "\n" + ticks).stripTrailing();
  }

  /// Inline code span whose fence outlasts the longest backtick run, with a space on each side
  /// when the content borders a backtick (CommonMark strips one). One line: CommonMark reads a
  /// line break in it as a space, and a blank line would end the span.
  static String inlineCodeSpan(String code) {
    var content = Strings.collapseLineBreaks(code);
    var fence = "`".repeat(longestBacktickRun(content) + 1);
    var needsPadding =
        !content.isEmpty()
            && (content.charAt(0) == '`' || content.charAt(content.length() - 1) == '`');
    return needsPadding ? fence + " " + content + " " + fence : fence + content + fence;
  }

  private static int longestBacktickRun(String value) {
    var longest = 0;
    var current = 0;
    for (var i = 0; i < value.length(); i++) {
      if (value.charAt(i) == '`') {
        current++;
        longest = Math.max(longest, current);
      } else {
        current = 0;
      }
    }
    return longest;
  }

  /// Makes a URL safe in a `(...)` destination. An unsafe scheme (`javascript:`, `data:`, …) is
  /// defused first. A clean URL is kept; a space, control char, or unbalanced parens wrap it as
  /// `<url>`; `<`, `>`, or a newline percent-encodes it instead. An entity or a
  /// backslash escape in it is escaped. Blank is unchanged.
  static String escapeUrlDestination(String url) {
    if (url.isBlank()) {
      return url;
    }

    url = UrlSafety.sanitizeScheme(url, URL_SCHEMES);
    url = escapeEntities(ESCAPING_BACKSLASH.matcher(url).replaceAll("\\\\\\\\"));

    var hasAngleOrNewline =
        url.indexOf('<') >= 0
            || url.indexOf('>') >= 0
            || url.indexOf('\n') >= 0
            || url.indexOf('\r') >= 0;

    if (!hasAngleOrNewline) {
      if (hasSpaceOrControl(url) || hasUnbalancedParens(url)) {
        return "<" + url + ">";
      }
      return url;
    }

    // `<`, `>`, or a newline rules out `<url>` wrapping, so the breakers are percent-encoded.
    return url.replace(" ", "%20")
        .replace("(", "%28")
        .replace(")", "%29")
        .replace("<", "%3C")
        .replace(">", "%3E")
        .replace("\n", "%0A")
        .replace("\r", "%0D");
  }

  private static boolean hasUnbalancedParens(String url) {
    var depth = 0;
    for (var i = 0; i < url.length(); i++) {
      var c = url.charAt(i);
      if (c == '(') {
        depth++;
      } else if (c == ')') {
        depth--;
        if (depth < 0) {
          return true;
        }
      }
    }
    return depth != 0;
  }

  private static boolean hasSpaceOrControl(String url) {
    for (var i = 0; i < url.length(); i++) {
      var c = url.charAt(i);
      if (c == ' ' || Character.isISOControl(c)) {
        return true;
      }
    }
    return false;
  }
}
