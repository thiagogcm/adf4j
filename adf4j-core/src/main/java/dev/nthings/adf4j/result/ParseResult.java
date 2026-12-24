package dev.nthings.adf4j.result;

import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.internal.Results;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// Parsed ADF JSON. Only the library creates it.
///
/// Warnings alongside a document are `UNSUPPORTED_VERSION` (parsed best-effort) or
/// `UNPRESERVED_JSON` (lost on write).
public sealed interface ParseResult extends OperationResult permits Results.Parsed {

  /// The document, present exactly when {@link #isSuccess}. `null` means that the input is blank or
  /// not a valid ADF root, and {@link #diagnostics} holds the error.
  @Nullable AdfDocument document();

  /// The document; throws AdfException on failure.
  default AdfDocument requireDocument() {
    return Objects.requireNonNull(requireSuccess().document());
  }

  @Override
  default ParseResult requireSuccess() {
    OperationResult.super.requireSuccess();
    return this;
  }
}
