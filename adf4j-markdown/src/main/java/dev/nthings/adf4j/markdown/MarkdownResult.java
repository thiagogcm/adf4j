package dev.nthings.adf4j.markdown;

import dev.nthings.adf4j.markdown.internal.MarkdownOutput;
import dev.nthings.adf4j.result.ConversionResult;

/// Outcome of converting to Markdown. Only the library creates it.
public sealed interface MarkdownResult extends ConversionResult permits MarkdownOutput {
  @Override
  default MarkdownResult requireSuccess() {
    ConversionResult.super.requireSuccess();
    return this;
  }
}
