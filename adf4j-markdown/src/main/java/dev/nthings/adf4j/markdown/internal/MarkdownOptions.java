package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.markdown.TableFallback;

/// How Markdown is written. The section `AdfToMarkdown.Markdown` describes each option.
public record MarkdownOptions(
    boolean imageSizeAttributes,
    TableFallback tableFallback,
    boolean htmlVisualMarks,
    boolean collapseHardBreaks,
    boolean escapeParentheses) {

  public static final MarkdownOptions DEFAULTS =
      new MarkdownOptions(false, TableFallback.GFM_EMPTY_HEADER, false, false, false);
}
