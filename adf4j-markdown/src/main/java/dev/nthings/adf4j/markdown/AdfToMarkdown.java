package dev.nthings.adf4j.markdown;

import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.internal.Results;
import dev.nthings.adf4j.internal.engine.AdfPipeline;
import dev.nthings.adf4j.internal.render.AdfDocumentRenderer;
import dev.nthings.adf4j.markdown.internal.MarkdownAdfRenderer;
import dev.nthings.adf4j.markdown.internal.MarkdownOutput;
import dev.nthings.adf4j.metadata.ExcerptDefinition;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.result.AnalysisResult;
import dev.nthings.adf4j.result.ParseResult;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// Converts ADF to Markdown and analyzes its metadata. Immutable and cheap to create.
///
/// Bad input never throws. A failed result holds the error diagnostics, and its
/// {@link MarkdownResult#requireSuccess} throws them:
///
/// ```java
/// String markdown = AdfToMarkdown.create().convert(json).requireSuccess().body();
/// ```
///
/// The caller keeps callbacks thread-safe.
public final class AdfToMarkdown {
  private static final AdfPipeline PIPELINE = AdfPipeline.createDefault();
  private static final MarkdownAdfRenderer RENDERER = MarkdownAdfRenderer.createDefault();

  private final ConversionOptions options;
  // Bound once. DocumentContext supplies the title per call, so excerpts share this renderer.
  private final AdfDocumentRenderer renderer;

  private AdfToMarkdown(ConversionOptions options) {
    this.options = Objects.requireNonNull(options, "options");
    this.renderer = RENDERER.forOptions(options);
  }

  public static AdfToMarkdown create() {
    return with(ConversionOptions.defaults());
  }

  public static AdfToMarkdown with(ConversionOptions options) {
    return new AdfToMarkdown(options);
  }

  /// Null, blank, or invalid input yields an empty body and an error diagnostic.
  public MarkdownResult convert(@Nullable String json) {
    return convert(AdfJson.parse(json));
  }

  /// Keeps the parse diagnostics in the result.
  public MarkdownResult convert(ParseResult parsed) {
    return render(Objects.requireNonNull(parsed), options.context());
  }

  public MarkdownResult convert(AdfDocument document) {
    return render(
        new Results.Parsed(Objects.requireNonNull(document), List.of()), options.context());
  }

  /// Renders excerpt content without the document title.
  public MarkdownResult convert(ExcerptDefinition excerpt) {
    var document = new AdfDocument(1, excerpt.content());
    return render(
        new Results.Parsed(document, List.of()), options.withDocumentTitle(null).context());
  }

  private MarkdownResult render(ParseResult parsed, DocumentContext context) {
    return PIPELINE.render(
        parsed,
        context,
        options.unknownNodePolicy(),
        options.resourceResolvers(),
        renderer,
        MarkdownOutput::new);
  }

  /// Extracts metadata without invoking render callbacks. Null, blank, or invalid input yields
  /// empty metadata and an error diagnostic.
  public AnalysisResult analyze(@Nullable String json) {
    return analyze(AdfJson.parse(json));
  }

  public AnalysisResult analyze(ParseResult parsed) {
    return PIPELINE.analyze(
        Objects.requireNonNull(parsed), options.context(), options.unknownNodePolicy());
  }

  public AnalysisResult analyze(AdfDocument document) {
    return PIPELINE.analyze(
        Objects.requireNonNull(document), options.context(), options.unknownNodePolicy());
  }
}
