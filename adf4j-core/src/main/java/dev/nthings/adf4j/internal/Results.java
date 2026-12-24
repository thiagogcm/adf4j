package dev.nthings.adf4j.internal;

import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.metadata.ContentMetadata;
import dev.nthings.adf4j.result.AnalysisResult;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.ParseResult;
import dev.nthings.adf4j.result.ValidationResult;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// The only implementations of the renderer-neutral operation results.
public final class Results {

  private Results() {}

  /// A document without errors, or errors without a document.
  public record Parsed(@Nullable AdfDocument document, List<Diagnostic> diagnostics)
      implements ParseResult {
    public Parsed {
      diagnostics = List.copyOf(diagnostics);
      var failed = diagnostics.stream().anyMatch(d -> d.severity() == Diagnostic.Severity.ERROR);
      if (failed == (document != null)) {
        throw new IllegalStateException("A parse yields either a document or an error");
      }
    }
  }

  public record Analyzed(ContentMetadata metadata, List<Diagnostic> diagnostics)
      implements AnalysisResult {
    public Analyzed {
      diagnostics = List.copyOf(diagnostics);
    }

    /// A failure before any content is read: empty metadata.
    public static Analyzed failed(List<Diagnostic> diagnostics) {
      return new Analyzed(ContentMetadata.empty(), diagnostics);
    }
  }

  public record Validated(List<Diagnostic> diagnostics) implements ValidationResult {
    public Validated {
      diagnostics = List.copyOf(diagnostics);
    }
  }
}
