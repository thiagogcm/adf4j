package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.internal.Strings;
import dev.nthings.adf4j.internal.UrlSafety;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/// Markdown constructs that no option changes. {@link MarkdownWriter} escapes literal text.
final class MarkdownText {

  private static final Pattern ENTITY_START = Pattern.compile("&(?=#?\\w+;)");

  // At the end it would escape what closes the destination.
  private static final Pattern ESCAPING_BACKSLASH = Pattern.compile("\\\\(?=\\p{Punct}|$)");

  // Markdown permits web destinations and the library's inert resource placeholders.
  static final Set<String> URL_SCHEMES =
      Set.of("http", "https", "mailto", "tel", "ftp", "ftps", "media", "attachment");

  private MarkdownText() {}

  /// The lines of `value`, at least one, between the line breaks that the regex `\R` matches.
  static List<String> splitLines(String value) {
    var lines = new ArrayList<String>();
    var start = 0;
    for (var i = 0; i < value.length(); i++) {
      if (!isLineBreak(value.charAt(i))) {
        continue;
      }
      lines.add(value.substring(start, i));
      if (value.startsWith("\r\n", i)) {
        i++;
      }
      start = i + 1;
    }
    lines.add(value.substring(start));
    return lines;
  }

  private static boolean isLineBreak(char c) {
    return c >= '\n' && c <= '\r' || c == '\u0085' || c == '\u2028' || c == '\u2029';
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
  /// Iterative so thousands of consecutive newlines cannot overflow the regex stack.
  static String withoutBlankLines(String markdown) {
    var firstNewline = markdown.indexOf('\n');
    if (firstNewline < 0) {
      return markdown;
    }
    StringBuilder out = null;
    var copied = 0;
    var length = markdown.length();
    for (var i = firstNewline; i < length; i++) {
      if (markdown.charAt(i) != '\n') {
        continue;
      }
      var scan = i + 1;
      var lastNewline = i;
      while (scan < length) {
        var c = markdown.charAt(scan);
        if (c == ' ' || c == '\t') {
          scan++;
        } else if (c == '\n') {
          lastNewline = scan;
          scan++;
        } else {
          break;
        }
      }
      if (lastNewline > i) {
        if (out == null) {
          out = new StringBuilder(length);
        }
        out.append(markdown, copied, i + 1);
        copied = lastNewline + 1;
        i = lastNewline;
      } else {
        i = scan - 1;
      }
    }
    return out == null ? markdown : out.append(markdown, copied, length).toString();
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

  /// Appends into `out` each bare-URL break offset (shifted by `offset`) in literal `markdown`:
  /// before the `://` of a scheme, or the first dot of `www.`.
  static void appendBareUrlBreaks(String markdown, int offset, List<Integer> out) {
    // All text passes through here, so this is a plain loop instead of a regular expression.
    for (var i = 0; i < markdown.length(); i++) {
      var c = markdown.charAt(i);
      if (c == '.' && endsWithWord(markdown, i, "www")
          || c == ':'
              && markdown.startsWith("://", i)
              && (endsWithWord(markdown, i, "https")
                  || endsWithWord(markdown, i, "http")
                  || endsWithWord(markdown, i, "ftp"))) {
        out.add(offset + i);
      }
    }
  }

  /// Inserts `\` at every sorted position in `bareUrls` where GitHub's autolinker would swallow
  /// Markdown syntax. Runs in linear time in `markdown.length()`, even when many URLs share one
  /// whitespace-free run.
  static String breakBareUrls(CharSequence markdown, List<Integer> bareUrls) {
    if (bareUrls.isEmpty()) {
      return markdown.toString();
    }
    var count = bareUrls.size();
    var breakPositions = new int[count];
    var breakCount = 0;
    var length = markdown.length();

    var u = 0;
    while (u < count) {
      int runEnd = bareUrls.get(u);
      while (runEnd < length && !isBareUrlTerminator(markdown.charAt(runEnd))) {
        runEnd++;
      }
      var uEnd = u + 1;
      while (uEnd < count && bareUrls.get(uEnd) < runEnd) {
        uEnd++;
      }
      breakCount =
          collectRunBreaks(markdown, bareUrls, u, uEnd, runEnd, breakPositions, breakCount);
      u = uEnd;
    }

    if (breakCount == 0) {
      return markdown.toString();
    }
    var out = new StringBuilder(length + breakCount);
    var copied = 0;
    for (var i = 0; i < breakCount; i++) {
      var at = breakPositions[i];
      out.append(markdown, copied, at).append('\\');
      copied = at;
    }
    return out.append(markdown, copied, length).toString();
  }

  // Evaluates all bare URLs sharing one terminator-free run in O(runLen + k log(trailingParens)).
  // Any break accepted at index `b` places `\` at `b`, which is never stripped and always hides
  // markup for every earlier URL in the same run, so every earlier index in [u, j] breaks too.
  private static int collectRunBreaks(
      CharSequence markdown,
      List<Integer> bareUrls,
      int u,
      int uEnd,
      int runEnd,
      int[] out,
      int outCount) {
    var runStart = bareUrls.get(u);
    var runLen = runEnd - runStart;
    var bal = new int[runLen + 1];
    var lastMarkupBefore = new int[runLen + 1];
    var lastMarkup = -1;
    var sufStart = runStart;

    for (var i = 0; i < runLen; i++) {
      var pos = runStart + i;
      var c = markdown.charAt(pos);
      bal[i + 1] = bal[i] + parenthesis(c);
      if (isMarkupChar(c)) {
        lastMarkup = pos;
      }
      lastMarkupBefore[i + 1] = lastMarkup;
      if (c != ')' && !isTrailingUrlPunctuation(c)) {
        sufStart = pos + 1;
      }
    }
    // No markup char anywhere in the run: no URL here can hide markup.
    if (lastMarkup < 0) {
      return outCount;
    }

    // Positions of `)` in `[sufStart, runEnd)`. Since no `(` exists in that suffix, `bal[p+1]`
    // strictly decreases as `p` increases, letting binary search find the trim stop in O(log P).
    var closingParens = new int[runEnd - sufStart];
    var parenCount = 0;
    for (var pos = sufStart; pos < runEnd; pos++) {
      if (markdown.charAt(pos) == ')') {
        closingParens[parenCount++] = pos;
      }
    }

    for (var j = uEnd - 1; j >= u; j--) {
      var breakAt = bareUrls.get(j);
      var targetBal = bal[breakAt - runStart];
      var end = Math.max(breakAt, sufStart);
      var lo = 0;
      var hi = parenCount - 1;
      var best = -1;
      while (lo <= hi) {
        var mid = (lo + hi) >>> 1;
        var pos = closingParens[mid];
        if (bal[pos + 1 - runStart] >= targetBal) {
          best = pos;
          lo = mid + 1;
        } else {
          hi = mid - 1;
        }
      }
      if (best >= breakAt) {
        end = best + 1;
      }
      if (lastMarkupBefore[end - runStart] >= breakAt) {
        for (var k = u; k <= j; k++) {
          out[outCount++] = bareUrls.get(k);
        }
        return outCount;
      }
    }
    return outCount;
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

  private static boolean isBareUrlTerminator(char c) {
    return c == ' ' || c == '\t' || c == '\n' || c == '\f' || c == '\r' || c == '<';
  }

  private static boolean isMarkupChar(char c) {
    return c == '\\' || c == '*' || c == '~' || c == '`' || c == '[';
  }

  private static boolean isTrailingUrlPunctuation(char c) {
    return switch (c) {
      case '?', '!', '.', ',', ':', '*', '_', '~', '\'', '"' -> true;
      default -> false;
    };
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
    return value.indexOf('&') < 0 ? value : ENTITY_START.matcher(value).replaceAll("&amp;");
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
    if (url.indexOf('\\') >= 0) {
      url = ESCAPING_BACKSLASH.matcher(url).replaceAll("\\\\\\\\");
    }
    url = escapeEntities(url);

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
