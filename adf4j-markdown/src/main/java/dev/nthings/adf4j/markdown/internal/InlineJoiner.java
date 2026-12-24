package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.markdown.internal.InlineFragment.Delimited;
import org.jspecify.annotations.Nullable;

/// Joins the inline fragments of one block, and gives each delimited text a form that reads back.
///
/// CommonMark reads `**`, `*`, and `~~` as markup only beside certain characters. The closing `**`
/// of `**Note:**text` follows punctuation and precedes a letter, so it is literal. Such text takes
/// HTML tags instead: `<strong>Note:</strong>text`.
final class InlineJoiner {

  private final StringBuilder joined = new StringBuilder();

  // Its form depends on the character after it, so it waits for the next fragment.
  private @Nullable Delimited pending;

  // The delimiters that `joined` ends with. Those of the next text would merge with them.
  private int closingStars;
  private boolean closingTildes;

  InlineJoiner append(InlineFragment fragment) {
    append(fragment.before());
    var next = fragment.delimited();
    if (next != null) {
      if (pending != null && pending.strike()) {
        settle(next.strike() ? '~' : '*', 0);
      } else if (next.strike()) {
        // GitHub looks past the tildes beside a `*`.
        settle(next.stars() == 0 ? next.text().codePointAt(0) : '*', 0);
      } else {
        settle(next.text().codePointAt(0), next.stars());
      }
      pending = next;
    }
    append(fragment.after());
    return this;
  }

  private void append(String markdown) {
    if (markdown.isEmpty()) {
      return;
    }
    settle(markdown.codePointAt(0), 0);
    joined.append(markdown);
    closingStars = 0;
    closingTildes = false;
  }

  boolean isEmpty() {
    return joined.isEmpty() && pending == null;
  }

  boolean endsWithWhitespace() {
    return pending == null
        && !joined.isEmpty()
        && Character.isWhitespace(joined.charAt(joined.length() - 1));
  }

  /// {@link MarkdownText#endsAtLineStart} of what is joined so far.
  boolean endsAtLineStart(boolean startedAtLineStart) {
    return pending == null && MarkdownText.endsAtLineStart(joined, startedAtLineStart);
  }

  /// The joined Markdown, at the end of its block.
  String finish() {
    settle('\n', 0);
    return joined.toString();
  }

  /// Writes the pending text, now that `next` follows it, past the `nextStars` that touch its own.
  private void settle(int next, int nextStars) {
    if (pending == null) {
      return;
    }
    var delimited = pending;
    pending = null;
    if (delimited.strike()) {
      strike(delimited, next);
      return;
    }
    var stars = delimited.stars();
    var opening = closingStars + stars;
    var closing = stars + nextStars;
    // Two runs of `*` that touch others do not pair when their lengths add up to a multiple of 3,
    // unless each length is a multiple of 3.
    var pairs = (opening + closing) % 3 != 0 || opening % 3 == 0;
    var previous = before(joined.length() - (closingTildes ? 2 : closingStars));
    var markdown = pairs && delimits(previous, delimited.text(), next);
    joined.append(markdown ? starred(delimited) : tagged(delimited));
    closingStars = markdown ? stars : 0;
    closingTildes = false;
  }

  private void strike(Delimited delimited, int next) {
    // Between tildes or tags, stars always work.
    var text = delimited.stars() == 0 ? delimited.text() : starred(delimited);
    closingTildes = !closingTildes && delimits(before(joined.length()), text, next);
    joined.append(closingTildes ? "~~" + text + "~~" : "<del>" + text + "</del>");
    closingStars = 0;
  }

  private static String starred(Delimited delimited) {
    var stars = "*".repeat(delimited.stars());
    return stars + delimited.text() + stars;
  }

  private static String tagged(Delimited delimited) {
    var text = delimited.strong() ? "<strong>" + delimited.text() + "</strong>" : delimited.text();
    return delimited.em() ? "<em>" + text + "</em>" : text;
  }

  // The start of a block counts as whitespace.
  private int before(int index) {
    return index == 0 ? '\n' : joined.codePointBefore(index);
  }

  /// Whether delimiters around `text` open and close, between `previous` and `next`.
  private static boolean delimits(int previous, String text, int next) {
    return flanks(text.codePointAt(0), previous)
        && flanks(text.codePointBefore(text.length()), next);
  }

  /// Whether a delimiter between `inner`, in the marked text, and `outer` works. Beside punctuation
  /// it needs whitespace or punctuation on its other side.
  private static boolean flanks(int inner, int outer) {
    return !(MarkdownText.isPunctuation(inner) || MarkdownText.isSymbol(inner))
        || MarkdownText.isWhitespace(outer)
        || MarkdownText.isPunctuation(outer);
  }
}
