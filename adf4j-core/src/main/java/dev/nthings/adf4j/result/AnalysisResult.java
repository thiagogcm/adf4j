package dev.nthings.adf4j.result;

import dev.nthings.adf4j.internal.Results;
import dev.nthings.adf4j.metadata.ContentMetadata;

/// Source metadata, and the diagnostics of the parse. Only a conversion reports what its output
/// loses. Custom renderer output is not analyzed. Only the library creates it.
public sealed interface AnalysisResult extends OperationResult permits Results.Analyzed {

  /// What the source contains; empty when the analysis failed.
  ContentMetadata metadata();

  @Override
  default AnalysisResult requireSuccess() {
    OperationResult.super.requireSuccess();
    return this;
  }
}
