package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.markdown.MarkdownResult;
import dev.nthings.adf4j.metadata.ContentMetadata;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.UnresolvedResource;
import java.util.List;

/// The only {@link MarkdownResult}.
public record MarkdownOutput(
    String body,
    ContentMetadata metadata,
    List<Diagnostic> diagnostics,
    List<UnresolvedResource> unresolved)
    implements MarkdownResult {

  public MarkdownOutput {
    diagnostics = List.copyOf(diagnostics);
    unresolved = List.copyOf(unresolved);
  }

  /// A failure before any content is read: empty body and metadata.
  public static MarkdownOutput failed(List<Diagnostic> diagnostics) {
    return new MarkdownOutput("", ContentMetadata.empty(), diagnostics, List.of());
  }
}
