package dev.nthings.adf4j.result;

import dev.nthings.adf4j.internal.Results;

/// Conformance to the bundled ADF schema, not acceptance by a particular Atlassian product. Only
/// the library creates it.
public sealed interface ValidationResult extends OperationResult permits Results.Validated {
  @Override
  default ValidationResult requireSuccess() {
    OperationResult.super.requireSuccess();
    return this;
  }
}
