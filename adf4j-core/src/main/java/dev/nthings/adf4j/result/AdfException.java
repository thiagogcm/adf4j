package dev.nthings.adf4j.result;

import java.util.List;

/// A failed operation, thrown by the methods that return a value instead of a result. It carries
/// the diagnostics that the result would hold.
///
/// It reports bad data. A misused API, such as a heading level out of range, throws
/// `IllegalArgumentException` instead.
public final class AdfException extends RuntimeException {
  private final List<Diagnostic> diagnostics;

  public AdfException(List<Diagnostic> diagnostics) {
    super(firstErrorMessage(diagnostics));
    this.diagnostics = List.copyOf(diagnostics);
  }

  public List<Diagnostic> diagnostics() {
    return diagnostics;
  }

  static String firstErrorMessage(List<Diagnostic> diagnostics) {
    return diagnostics.stream()
        .filter(d -> d.severity() == Diagnostic.Severity.ERROR)
        .map(Diagnostic::message)
        .findFirst()
        .orElse("ADF operation failed");
  }
}
