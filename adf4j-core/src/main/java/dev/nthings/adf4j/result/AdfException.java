package dev.nthings.adf4j.result;

import java.util.List;

/// A failed operation. {@link OperationResult#requireSuccess()} throws it, and so do the methods
/// that return a value instead of a result, such as `AdfValidation.requireValid`. It carries the
/// diagnostics of the failure.
///
/// It reports bad data. A misused API, such as a heading level out of range, throws
/// `IllegalArgumentException` instead.
public final class AdfException extends RuntimeException {
  private final List<Diagnostic> diagnostics;

  /// Throws `IllegalArgumentException` when no diagnostic is an `ERROR`.
  public AdfException(List<Diagnostic> diagnostics) {
    if (diagnostics.stream().noneMatch(d -> d.severity() == Diagnostic.Severity.ERROR)) {
      throw new IllegalArgumentException("An AdfException needs an ERROR diagnostic");
    }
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
