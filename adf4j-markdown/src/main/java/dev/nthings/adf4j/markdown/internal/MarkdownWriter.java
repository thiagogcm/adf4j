package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.internal.Strings;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/// Writes literal text as Markdown that reads as that text, under one render's `escapeParentheses`.
/// {@link MarkdownText} holds what no option changes.
record MarkdownWriter(boolean escapeParentheses) {

  // Both ordered-list delimiters; ")" reaches here only when parentheses are not escaped.
  private static final Pattern LEADING_ORDERED_MARKER = Pattern.compile("^(\\d+)([.)])");

  // Under a line of text, such a line makes that text a heading.
  private static final Pattern SETEXT_UNDERLINE = Pattern.compile("=+[ \t]*");

  // Under a line of text, such a line makes that text the header of a table.
  private static final Pattern TABLE_DELIMITERS = Pattern.compile("[|: \t]+-[|: \t-]*");

  /// Backslash-escapes CommonMark inline punctuation. Neutralises a leading block marker on the
  /// first line when `atLineStart`, and on every later line. An intra-word `_` stays literal:
  /// CommonMark never treats it as emphasis. Escapes `(`/`)` only when `escapeParentheses`, and
  /// neutralises a leading "1)" regardless. Null is empty.
  String text(@Nullable String value, boolean atLineStart) {
    if (value == null || value.isEmpty()) {
      return "";
    }

    var escaped = escapeInlinePunctuation(value);
    if (escaped.indexOf('\n') < 0 && escaped.indexOf('\r') < 0) {
      return atLineStart ? neutralizeLeadingBlock(escaped) : escaped;
    }

    // Each line after a break starts at column 0 and is neutralised; endings become \n.
    var lines = MarkdownText.splitLines(escaped);
    var result = new StringBuilder(escaped.length() + 8);
    for (var i = 0; i < lines.size(); i++) {
      if (i > 0) {
        result.append('\n');
      }
      result.append(i == 0 && !atLineStart ? lines.get(i) : neutralizeLeadingBlock(lines.get(i)));
    }
    return result.toString();
  }

  /// A literal `[inner]` label token, so it can't parse as a link.
  String label(String inner) {
    return oneLine("[" + inner + "]");
  }

  /// A Markdown inline link `[label](url)`; a null label is empty.
  String link(@Nullable String label, String url) {
    return "[" + (label == null ? "" : oneLine(label)) + MarkdownText.linkEnd(url, null);
  }

  /// Image alt text.
  String alt(String alt) {
    return oneLine(alt);
  }

  // A blank line would end the construct that holds the text.
  private String oneLine(String value) {
    return text(Strings.collapseLineBreaks(value), false);
  }

  // One pass; allocates only when something is escaped. An intra-word '_' stays literal.
  private String escapeInlinePunctuation(String value) {
    StringBuilder escaped = null;
    for (var i = 0; i < value.length(); i++) {
      var c = value.charAt(i);
      var escape = c == '_' ? !isIntraWordUnderscore(value, i) : isInlinePunctuation(c);
      if (escape) {
        if (escaped == null) {
          escaped = new StringBuilder(value.length() + 8).append(value, 0, i);
        }
        escaped.append('\\');
      }
      if (escaped != null) {
        escaped.append(c);
      }
    }
    return escaped == null ? value : escaped.toString();
  }

  // An '_' between word characters neither opens nor closes emphasis.
  private static boolean isIntraWordUnderscore(String value, int i) {
    return i > 0
        && Character.isLetterOrDigit(value.charAt(i - 1))
        && i + 1 < value.length()
        && Character.isLetterOrDigit(value.charAt(i + 1));
  }

  private boolean isInlinePunctuation(char c) {
    return switch (c) {
      case '\\', '`', '*', '[', ']', '~', '<', '&', '!' -> true;
      // Parentheses parse specially only in link destinations, so escaping is opt-in.
      case '(', ')' -> escapeParentheses;
      default -> false;
    };
  }

  // Input is already inline-escaped; at most one leading construct applies.
  private static String neutralizeLeadingBlock(String s) {
    if (s.isEmpty()) {
      return s;
    }

    // A leading tab or 4+ spaces is indented code; &#32; breaks that run.
    if (s.charAt(0) == '\t') {
      return "&#32;" + s.substring(1);
    }
    var lead = countLeadingSpaces(s);
    if (lead >= 4) {
      return "&#32;" + s.substring(1);
    }

    // Up to 3 leading spaces precede a block marker; the check starts at the first non-space.
    var prefix = s.substring(0, lead);
    var rest = s.substring(lead);
    if (rest.isEmpty()) {
      return s;
    }

    // '*' is already inline-escaped; only '-' and '+' remain.
    var first = rest.charAt(0);
    if (first == '#' || first == '>' || first == '-' || first == '+') {
      return prefix + "\\" + rest;
    }
    if (first == '=' && SETEXT_UNDERLINE.matcher(rest).matches()) {
      return prefix + "\\" + rest;
    }
    // A table cell escapes its pipes later, so the dash takes the backslash.
    if ((first == '|' || first == ':' || first == '\t')
        && TABLE_DELIMITERS.matcher(rest).matches()) {
      var dash = rest.indexOf('-');
      return prefix + rest.substring(0, dash) + "\\" + rest.substring(dash);
    }
    if (first < '0' || first > '9') {
      return s;
    }
    // The matched delimiter is escaped, so the digits do not open a list.
    var ordered = LEADING_ORDERED_MARKER.matcher(rest);
    if (ordered.find()) {
      var digits = ordered.group(1);
      var delimiter = ordered.group(2);
      return prefix + digits + "\\" + delimiter + rest.substring(ordered.end());
    }

    return s;
  }

  private static int countLeadingSpaces(String s) {
    var count = 0;
    while (count < s.length() && s.charAt(count) == ' ') {
      count++;
    }
    return count;
  }
}
