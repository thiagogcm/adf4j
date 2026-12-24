package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.markdown.MarkdownOptions;
import dev.nthings.adf4j.markdown.TableFallback;
import java.util.Objects;

/// The only {@link MarkdownOptions}.
public record MarkdownOptionsRecord(
    boolean imageSizeAttributes,
    TableFallback tableFallback,
    boolean htmlVisualMarks,
    boolean collapseHardBreaks,
    boolean escapeParentheses)
    implements MarkdownOptions {

  public static final MarkdownOptionsRecord DEFAULTS =
      new MarkdownOptionsRecord(false, TableFallback.GFM_EMPTY_HEADER, false, false, false);

  public MarkdownOptionsRecord {
    Objects.requireNonNull(tableFallback, "tableFallback");
  }

  public MarkdownOptionsRecord withImageSizeAttributes(boolean value) {
    return new MarkdownOptionsRecord(
        value, tableFallback, htmlVisualMarks, collapseHardBreaks, escapeParentheses);
  }

  public MarkdownOptionsRecord withTableFallback(TableFallback value) {
    return new MarkdownOptionsRecord(
        imageSizeAttributes, value, htmlVisualMarks, collapseHardBreaks, escapeParentheses);
  }

  public MarkdownOptionsRecord withHtmlVisualMarks(boolean value) {
    return new MarkdownOptionsRecord(
        imageSizeAttributes, tableFallback, value, collapseHardBreaks, escapeParentheses);
  }

  public MarkdownOptionsRecord withCollapseHardBreaks(boolean value) {
    return new MarkdownOptionsRecord(
        imageSizeAttributes, tableFallback, htmlVisualMarks, value, escapeParentheses);
  }

  public MarkdownOptionsRecord withEscapeParentheses(boolean value) {
    return new MarkdownOptionsRecord(
        imageSizeAttributes, tableFallback, htmlVisualMarks, collapseHardBreaks, value);
  }
}
