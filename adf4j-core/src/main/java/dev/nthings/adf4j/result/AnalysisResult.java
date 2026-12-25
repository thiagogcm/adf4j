package dev.nthings.adf4j.result;

import dev.nthings.adf4j.internal.Results;
import dev.nthings.adf4j.metadata.ContentMetadata;
import org.jspecify.annotations.Nullable;

/// Source metadata, and the diagnostics of the parse. Only a conversion reports what its output
/// loses. Custom renderer output is not analyzed. Only the library creates it.
public sealed interface AnalysisResult extends OperationResult permits Results.Analyzed {

  /// The result of a failure that came as an exception, such as invalid options, so that it can
  /// be reported like any other result. It holds the diagnostics of `failure` and no content.
  static AnalysisResult failed(AdfException failure) {
    return Results.Analyzed.failed(failure.diagnostics());
  }

  /// What the source contains; empty when the analysis failed.
  ContentMetadata metadata();

  /// The anchor of the section that a link to this document names, or `null` when the document has
  /// no such section. Use it to answer a link from another page:
  ///
  /// ```java
  /// var anchor = analyses.get(link.pageId()).anchorOf(link.fragment());
  /// ```
  ///
  /// `fragment` is what the link has after its URL, with or without the `#`, in any form that
  /// Confluence writes: `#Known-issues`, or `#ReleaseNotes-KnownIssues` from the old editor. The
  /// second one needs the title of this document in the `DocumentContext` of the analysis. The
  /// answer has no `#`, like {@link dev.nthings.adf4j.metadata.OutlineHeading#anchor}.
  @Nullable String anchorOf(String fragment);

  @Override
  default AnalysisResult requireSuccess() {
    OperationResult.super.requireSuccess();
    return this;
  }
}
