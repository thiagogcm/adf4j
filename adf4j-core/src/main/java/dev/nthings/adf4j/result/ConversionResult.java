package dev.nthings.adf4j.result;

import dev.nthings.adf4j.metadata.ContentMetadata;
import java.util.List;

/// Outcome of converting an ADF document into a rendered representation, such as Markdown or HTML.
///
/// Non-sealed so separate renderer modules can implement typed conversion results that share JSON
/// serialization and quality-gate semantics.
public non-sealed interface ConversionResult extends OperationResult {

  /// The rendered document; empty when the conversion failed.
  String body();

  ContentMetadata metadata();

  /// Dependencies missing from the output. Each one also has a warning in {@link #diagnostics}.
  List<UnresolvedResource> unresolved();

  @Override
  default ConversionResult requireSuccess() {
    OperationResult.super.requireSuccess();
    return this;
  }
}
