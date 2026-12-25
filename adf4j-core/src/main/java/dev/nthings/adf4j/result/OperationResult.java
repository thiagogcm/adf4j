package dev.nthings.adf4j.result;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/// An operation's outcome. Expected input failures are diagnostics. Programming errors still throw.
public sealed interface OperationResult
    permits AnalysisResult, ConversionResult, ParseResult, ValidationResult {

  /// Every occurrence of every issue, in the order the operation met them.
  List<Diagnostic> diagnostics();

  /// {@link #diagnostics} grouped by cause, in the order each cause first occurred. The size of a
  /// group is its occurrence count, so a report can print one line per cause.
  default Map<Diagnostic.Code, List<Diagnostic>> diagnosticsByCode() {
    return Collections.unmodifiableMap(
        diagnostics().stream()
            .collect(
                Collectors.groupingBy(
                    Diagnostic::code, LinkedHashMap::new, Collectors.toUnmodifiableList())));
  }

  /// Whether no diagnostic is an `ERROR`.
  default boolean isSuccess() {
    return diagnostics().stream().noneMatch(d -> d.severity() == Diagnostic.Severity.ERROR);
  }

  default boolean hasWarnings() {
    return diagnostics().stream().anyMatch(d -> d.severity() == Diagnostic.Severity.WARNING);
  }

  /// The first error with its code and place, and how many errors there are. `null` on success. It
  /// is the message of the exception that {@link #requireSuccess} throws.
  default @Nullable String errorMessage() {
    return AdfException.errorMessage(diagnostics());
  }

  /// This result, for chaining; throws AdfException with the diagnostics on failure.
  default OperationResult requireSuccess() {
    if (!isSuccess()) {
      throw new AdfException(diagnostics());
    }
    return this;
  }
}
