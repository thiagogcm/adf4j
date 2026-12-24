package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.markdown.internal.InlineFragment.Delimited;
import dev.nthings.adf4j.markdown.internal.InlineFragment.Kind;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// Joins the inline fragments of one block, and gives each delimited text a form that reads back.
/// Fragments that are whole blocks split it.
///
/// CommonMark reads `**`, `*`, and `~~` as markup only beside certain characters. The closing `**`
/// of `**Note:**text` follows punctuation and precedes a letter, so it is literal. Such text takes
/// HTML tags instead: `<strong>Note:</strong>text`.
///
/// GitHub also links a bare URL, and takes all up to the next space for the URL: the closing `**`,
/// or the backslash of an escape. Such a URL gets a backslash of its own, `https\\://`, so that it
/// stays text.
final class InlineJoiner {

  private final List<InlineFragment> finished = new ArrayList<>();
  private final StringBuilder joined = new StringBuilder();

  // Its form depends on the character after it, so it waits for the next fragment.
  private @Nullable Delimited pending;
  private boolean pendingLiteral;

  // The delimiters that `joined` ends with. Those of the next text would merge with them.
  private int closingStars;
  private boolean closingTildes;

  // Where to break each bare URL in `joined`. What follows a URL decides whether to.
  private final List<Integer> bareUrls = new ArrayList<>();

  InlineJoiner append(InlineFragment fragment) {
    if (fragment.isBlocks()) {
      endParagraph();
      finished.add(fragment);
      return this;
    }
    var literal = fragment.kind() == Kind.LITERAL;
    append(fragment.before(), literal);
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
      pendingLiteral = literal;
    }
    append(fragment.after(), literal);
    return this;
  }

  private void append(String markdown, boolean literal) {
    if (markdown.isEmpty()) {
      return;
    }
    settle(markdown.codePointAt(0), 0);
    write(markdown, literal);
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
    return pending == null
        && MarkdownText.endsAtLineStart(joined, startedAtLineStart || !finished.isEmpty());
  }

  /// The joined Markdown, at the end of its block: one paragraph, or more around whole blocks.
  List<InlineFragment> finish() {
    endParagraph();
    return finished;
  }

  private void endParagraph() {
    settle('\n', 0);
    for (int breakAt : bareUrls.reversed()) {
      if (MarkdownText.bareUrlHidesMarkup(joined, breakAt)) {
        joined.insert(breakAt, "\\");
      }
    }
    var paragraph = joined.toString();
    if (!paragraph.isBlank()) {
      finished.add(InlineFragment.of(finished.isEmpty() ? paragraph : paragraph.stripLeading()));
    }
    joined.setLength(0);
    bareUrls.clear();
    closingStars = 0;
    closingTildes = false;
  }

  private void write(String markdown, boolean literal) {
    if (literal) {
      MarkdownText.bareUrlBreaks(markdown).forEach(at -> bareUrls.add(joined.length() + at));
    }
    joined.append(markdown);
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
    write(markdown ? starred(delimited) : tagged(delimited), pendingLiteral);
    closingStars = markdown ? stars : 0;
    closingTildes = false;
  }

  private void strike(Delimited delimited, int next) {
    // Between tildes or tags, stars always work.
    var text = delimited.stars() == 0 ? delimited.text() : starred(delimited);
    closingTildes = !closingTildes && delimits(before(joined.length()), text, next);
    write(closingTildes ? "~~" + text + "~~" : "<del>" + text + "</del>", pendingLiteral);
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
