package dev.nthings.adf4j.markdown.internal;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

final class MarkdownBlocks {

  static final String LIST_INDENT = "  ";

  /// Invisible comment that keeps adjacent same-kind lists apart; a blank line merges them.
  static final String LIST_SEPARATOR = "<!-- -->";

  private static final Pattern ORDERED_MARKER = Pattern.compile("\\d+\\.(?: |$)");

  private static final Pattern HTML_BLOCK_END = Pattern.compile("</(?:details|div|table)>$");

  private enum ListKind {
    NONE,
    ORDERED,
    BULLET;

    // Outside pipe cells, literal markers are escaped, so a column-0 marker is a real list.
    static ListKind ofLine(String line) {
      if (line.equals("-") || line.startsWith("- ")) {
        return BULLET;
      }
      return ORDERED_MARKER.matcher(line).lookingAt() ? ORDERED : NONE;
    }
  }

  private MarkdownBlocks() {}

  /// Non-blank blocks, right-trimmed and separated by a blank line. A {@link #LIST_SEPARATOR}
  /// sits between same-kind lists that a blank line merges.
  static String join(List<String> source) {
    if (source.isEmpty()) {
      return "";
    }
    if (source.size() == 1) {
      return source.getFirst().stripTrailing();
    }
    var blocks = new ArrayList<String>(source.size());
    @Nullable String previous = null;
    for (var block : source) {
      var stripped = block.stripTrailing();
      if (stripped.isEmpty()) {
        continue;
      }
      if (previous != null && needsListSeparator(previous, stripped)) {
        blocks.add(LIST_SEPARATOR);
      }
      blocks.add(stripped);
      previous = stripped;
    }
    return String.join("\n\n", blocks);
  }

  /// Like {@link #join} for a pipe cell: one line, so no lists to separate.
  static String joinWithoutLists(List<String> source) {
    return String.join(
        "\n\n",
        source.stream().map(String::stripTrailing).filter(block -> !block.isEmpty()).toList());
  }

  /// Whether a blank line between two blocks merges them into one list. Reads the Markdown, so it
  /// sees through a transparent container or a list-producing macro.
  static boolean needsListSeparator(String previous, String next) {
    var newline = next.indexOf('\n');
    var kind = ListKind.ofLine(newline < 0 ? next : next.substring(0, newline));
    return kind != ListKind.NONE && kind == closingListKind(previous);
  }

  // Nested content is indented, so column 0 of the last line gives the closing kind.
  private static ListKind closingListKind(String block) {
    var end = block.length();
    while (end > 0) {
      var start = block.lastIndexOf('\n', end - 1) + 1;
      if (start < end && block.charAt(start) != ' ') {
        return ListKind.ofLine(block.substring(start, end));
      }
      end = start - 1;
    }
    return ListKind.NONE;
  }

  /// An item of a {@link #nestedList}. Only its order with the depths of other items matters.
  record NestedItem(int depth, String label) {}

  /// A bullet list with each item under the closest one before it of a smaller depth. An indent for
  /// each level that the depths skip would make the item text of the one before it.
  static String nestedList(List<NestedItem> items) {
    var lines = new ArrayList<String>(items.size());
    var parents = new ArrayDeque<Integer>();
    for (var item : items) {
      while (!parents.isEmpty() && parents.getLast() >= item.depth()) {
        parents.removeLast();
      }
      lines.add(LIST_INDENT.repeat(parents.size()) + "- " + item.label());
      parents.addLast(item.depth());
    }
    return String.join("\n", lines);
  }

  /// What joins `next` to `previous` in a list item: nothing but a line break when `next` is a list
  /// that can interrupt a paragraph, else a blank line. CommonMark lets a list do so when its first
  /// item is not empty and has no number but 1. Only a blank line ends an HTML block.
  static String itemSeparator(String previous, String next) {
    if (needsListSeparator(previous, next)) {
      return "\n\n" + LIST_SEPARATOR + "\n\n";
    }
    var interrupts = next.startsWith("- ") || next.startsWith("1. ");
    return interrupts && !HTML_BLOCK_END.matcher(previous).find() ? "\n" : "\n\n";
  }

  /// Every line of `value` under `indent`; a blank line gets no trailing spaces.
  static String indent(String value, String indent) {
    var blankIndent = indent.stripTrailing();
    var out =
        new StringBuilder(value.length() + Math.max(indent.length() * 8, value.length() >> 3));
    var separator = "";
    for (var line : MarkdownText.splitLines(value)) {
      out.append(separator);
      if (line.isBlank()) {
        out.append(blankIndent);
      } else {
        out.append(indent).append(line);
      }
      separator = "\n";
    }
    return out.toString();
  }
}
