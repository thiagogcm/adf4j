package dev.nthings.adf4j.markdown;

import dev.nthings.adf4j.markdown.internal.MarkdownOptionsRecord;

/// How Markdown is written. Set these options with {@link AdfToMarkdown.Builder#markdown}.
public sealed interface MarkdownOptions permits MarkdownOptionsRecord {

  /// Whether images carry their size as `{width=W height=H}`. Off by default.
  boolean imageSizeAttributes();

  /// How a table without a header row renders. Defaults to {@link TableFallback#GFM_EMPTY_HEADER}.
  TableFallback tableFallback();

  /// Whether marks that Markdown lacks, such as colors and underline, render as inline HTML. Off
  /// by default.
  boolean htmlVisualMarks();

  /// Whether hard breaks render as plain newlines instead of GFM hard breaks. Off by default.
  boolean collapseHardBreaks();

  /// Whether parentheses in text are escaped. Off by default.
  boolean escapeParentheses();

  /// The Markdown section of an {@link AdfToMarkdown.Builder}.
  final class Builder {
    private MarkdownOptionsRecord options;

    Builder(MarkdownOptionsRecord options) {
      this.options = options;
    }

    MarkdownOptionsRecord options() {
      return options;
    }

    public Builder imageSizeAttributes(boolean value) {
      options = options.withImageSizeAttributes(value);
      return this;
    }

    public Builder tableFallback(TableFallback value) {
      options = options.withTableFallback(value);
      return this;
    }

    public Builder htmlVisualMarks(boolean value) {
      options = options.withHtmlVisualMarks(value);
      return this;
    }

    public Builder collapseHardBreaks(boolean value) {
      options = options.withCollapseHardBreaks(value);
      return this;
    }

    public Builder escapeParentheses(boolean value) {
      options = options.withEscapeParentheses(value);
      return this;
    }
  }
}
