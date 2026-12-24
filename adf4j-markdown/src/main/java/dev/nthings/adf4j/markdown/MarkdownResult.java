package dev.nthings.adf4j.markdown;

import dev.nthings.adf4j.markdown.internal.MarkdownOutput;
import dev.nthings.adf4j.result.AdfException;
import dev.nthings.adf4j.result.ConversionResult;

/// Outcome of converting to Markdown. Only the library creates it.
public sealed interface MarkdownResult extends ConversionResult permits MarkdownOutput {

  /// The result of a failure that came as an exception, such as invalid options, so that it can
  /// be reported like any other result. It holds the diagnostics of `failure` and no content.
  static MarkdownResult failed(AdfException failure) {
    return MarkdownOutput.failed(failure.diagnostics());
  }

  @Override
  default MarkdownResult requireSuccess() {
    ConversionResult.super.requireSuccess();
    return this;
  }
}
