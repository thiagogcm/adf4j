package dev.nthings.adf4j.result;

import java.util.List;

/// An operation's outcome. Expected input failures are diagnostics. Programming errors still throw.
public sealed interface OperationResult
    permits AnalysisResult, ConversionResult, ParseResult, ValidationResult {
  List<Diagnostic> diagnostics();

  default boolean isSuccess() {
    return !hasErrors();
  }

  default boolean hasErrors() {
    return diagnostics().stream().anyMatch(d -> d.severity() == Diagnostic.Severity.ERROR);
  }

  default boolean hasWarnings() {
    return diagnostics().stream().anyMatch(d -> d.severity() == Diagnostic.Severity.WARNING);
  }

  /// The first error's message, or a generic one. {@link #requireSuccess} throws this message.
  default String errorMessage() {
    return AdfException.firstErrorMessage(diagnostics());
  }

  default void requireSuccess() {
    if (!isSuccess()) {
      throw new AdfException(diagnostics());
    }
  }
}
