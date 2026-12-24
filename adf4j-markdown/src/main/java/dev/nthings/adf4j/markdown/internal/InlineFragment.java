package dev.nthings.adf4j.markdown.internal;

import org.jspecify.annotations.Nullable;

/// Rendered inline content: Markdown around at most one {@link Delimited} text. Without one, all of
/// it is in `before`. `literal` content is text outside a link, where GitHub links a bare URL.
record InlineFragment(String before, @Nullable Delimited delimited, String after, boolean literal) {

  /// Text to mark as bold, italic, or strikethrough, in the form that {@link InlineJoiner} chooses.
  /// `text` is not empty, and has no whitespace at either end.
  record Delimited(String text, boolean strong, boolean em, boolean strike) {

    /// How many `*` the text takes on each side.
    int stars() {
      return (strong ? 2 : 0) + (em ? 1 : 0);
    }
  }

  static InlineFragment of(String markdown) {
    return new InlineFragment(markdown, null, "", false);
  }

  InlineFragment asLiteral() {
    return new InlineFragment(before, delimited, after, true);
  }

  InlineFragment wrap(String open, String close) {
    return delimited == null
        ? of(open + before + close)
        : new InlineFragment(open + before, delimited, after + close, literal);
  }

  boolean isEmpty() {
    return before.isEmpty() && delimited == null;
  }

  boolean startsWithWhitespace() {
    return !before.isEmpty() && Character.isWhitespace(before.charAt(0));
  }
}
