package dev.nthings.adf4j.result;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/// An operation's outcome. Expected input failures are diagnostics. Programming errors still throw.
public sealed interface OperationResult
    permits AnalysisResult, ConversionResult, ParseResult, ValidationResult {

  /// Every occurrence of every issue, in the order the operation met them.
  List<Diagnostic> diagnostics();

  /// {@link #diagnostics} grouped by cause, in the order each cause first occurred. The size of a
  /// group is its occurrence count, so a report can print one line per cause.
  default Map<Diagnostic.Code, List<Diagnostic>> diagnosticsByCode() {
    var groups = new LinkedHashMap<Diagnostic.Code, List<Diagnostic>>();
    for (var diagnostic : diagnostics()) {
      groups.computeIfAbsent(diagnostic.code(), _ -> new ArrayList<>()).add(diagnostic);
    }
    groups.replaceAll((_, occurrences) -> List.copyOf(occurrences));
    return Collections.unmodifiableMap(groups);
  }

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

  /// This result, for chaining; throws AdfException with the diagnostics on failure.
  default OperationResult requireSuccess() {
    if (!isSuccess()) {
      throw new AdfException(diagnostics());
    }
    return this;
  }
}
