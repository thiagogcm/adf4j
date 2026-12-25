package dev.nthings.adf4j.result;

import dev.nthings.adf4j.internal.DiagnosticRecord;
import java.util.List;
import org.jspecify.annotations.Nullable;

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
    var message = errorMessage(diagnostics);
    if (message == null) {
      throw new IllegalArgumentException("An AdfException needs an ERROR diagnostic");
    }
    super(message);
    this.diagnostics = List.copyOf(diagnostics);
  }

  public List<Diagnostic> diagnostics() {
    return diagnostics;
  }

  static @Nullable String errorMessage(List<Diagnostic> diagnostics) {
    var errors =
        diagnostics.stream().filter(d -> d.severity() == Diagnostic.Severity.ERROR).toList();
    if (errors.isEmpty()) {
      return null;
    }
    var first =
        switch (errors.getFirst()) {
          case DiagnosticRecord error -> error.summary();
        };
    return errors.size() == 1 ? first : first + " (first of " + errors.size() + " errors)";
  }
}
