package dev.nthings.adf4j.internal.resource;

import dev.nthings.adf4j.internal.DiagnosticRecord;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.UnresolvedResource;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/// Invokes caller callbacks and reports their failures, independent of any renderer.
public final class CallbackTracker {

  private final Consumer<Diagnostic> report;
  private int failures;

  /// `report` receives each failure when it happens.
  public CallbackTracker(Consumer<Diagnostic> report) {
    this.report = Objects.requireNonNull(report, "report");
  }

  /// Runs `callback`. A thrown runtime exception becomes a `CALLBACK_FAILED` diagnostic; the
  /// call returns `null` and the caller tries its next source.
  public <T> @Nullable T call(String hook, String path, Supplier<@Nullable T> callback) {
    try {
      return callback.get();
    } catch (RuntimeException failure) {
      failures++;
      var reason = Objects.requireNonNullElse(failure.getMessage(), failure.getClass().getName());
      report.accept(
          DiagnosticRecord.of(Diagnostic.Code.CALLBACK_FAILED, path, hook + " failed: " + reason)
              .withDetail("callback", hook)
              .withCause(failure));
      return null;
    }
  }

  public int failureCount() {
    return failures;
  }

  /// The reason for a still-missing dependency, given the failure count before it was sought.
  public UnresolvedResource.Reason reasonSince(int failuresBefore) {
    return failures > failuresBefore
        ? UnresolvedResource.Reason.CALLBACK_FAILED
        : UnresolvedResource.Reason.NO_ANSWER;
  }
}
