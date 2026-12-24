package dev.nthings.adf4j.internal.render;

import dev.nthings.adf4j.result.Diagnostic;

/// Stops a rendering that `UnknownNodePolicy.FAIL` rejects. The pipeline turns it into a failed
/// result, so it never reaches a caller.
public final class RenderRejected extends RuntimeException {
  private final transient Diagnostic diagnostic;

  RenderRejected(Diagnostic diagnostic) {
    // A signal, not a fault: no stack trace.
    super(diagnostic.message(), null, false, false);
    this.diagnostic = diagnostic;
  }

  public Diagnostic diagnostic() {
    return diagnostic;
  }
}
