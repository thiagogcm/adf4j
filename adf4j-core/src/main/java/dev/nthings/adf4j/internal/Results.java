package dev.nthings.adf4j.internal;

import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.internal.analyze.HeadingOutline;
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

  /// `title` is that of the document, which fragments of the old Confluence editor start with.
  public record Analyzed(
      ContentMetadata metadata,
      HeadingOutline outline,
      @Nullable String title,
      List<Diagnostic> diagnostics)
      implements AnalysisResult {
    public Analyzed {
      diagnostics = List.copyOf(diagnostics);
    }

    /// A failure before any content is read: empty metadata.
    public static Analyzed failed(List<Diagnostic> diagnostics) {
      return new Analyzed(ContentMetadata.empty(), HeadingOutline.empty(), null, diagnostics);
    }

    @Override
    public @Nullable String anchorOf(String fragment) {
      return outline.anchorOf(fragment.startsWith("#") ? fragment.substring(1) : fragment, title);
    }
  }

  public record Validated(List<Diagnostic> diagnostics) implements ValidationResult {
    public Validated {
      diagnostics = List.copyOf(diagnostics);
    }
  }
}
