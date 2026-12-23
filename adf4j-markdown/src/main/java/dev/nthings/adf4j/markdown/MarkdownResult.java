package dev.nthings.adf4j.markdown;

import dev.nthings.adf4j.metadata.ContentMetadata;
import dev.nthings.adf4j.result.ConversionEffect;
import dev.nthings.adf4j.result.ConversionResult;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.UnresolvedResource;
import java.util.List;

/// Conversion outcome. A failed result has no publishable body.
public record MarkdownResult(
    String body,
    ContentMetadata metadata,
    List<Diagnostic> diagnostics,
    List<UnresolvedResource> unresolved,
    List<ConversionEffect> effects)
    implements ConversionResult {
  public MarkdownResult {
    unresolved = List.copyOf(unresolved);
    diagnostics = List.copyOf(diagnostics);
    effects = List.copyOf(effects);
  }

  /// A failure before any content is read: empty body and metadata.
  public static MarkdownResult failed(List<Diagnostic> diagnostics) {
    return new MarkdownResult("", ContentMetadata.empty(), diagnostics, List.of(), List.of());
  }
}
