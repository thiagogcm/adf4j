package dev.nthings.adf4j;

import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.internal.AttachmentInventory;
import dev.nthings.adf4j.internal.Results;
import dev.nthings.adf4j.internal.analyze.AdfDocumentAnalyzer;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import dev.nthings.adf4j.result.AnalysisResult;
import dev.nthings.adf4j.result.ParseResult;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/// Lists what a document contains and refers to, such as its files, links, and headings, without
/// rendering it. Thread-safe.
///
/// ```java
/// var fileIds = AdfAnalysis.analyze(json).requireSuccess().metadata().referencedFileIds();
/// ```
///
/// Bad input never throws. The diagnostics are those of the parse. To learn what an output format
/// loses, convert the document and read the diagnostics of that result.
///
/// The text and anchors of headings match a conversion with the default
/// {@link UnknownNodePolicy#PLACEHOLDER}. A conversion with another policy returns its own
/// headings.
public final class AdfAnalysis {

  private AdfAnalysis() {}

  /// Analyzes a document that needs no {@link DocumentContext}.
  public static AnalysisResult analyze(@Nullable String json) {
    return analyze(json, DocumentContext.empty());
  }

  /// Null, blank, or invalid input yields empty metadata and an error diagnostic.
  public static AnalysisResult analyze(@Nullable String json, DocumentContext context) {
    return analyze(AdfJson.parse(json), context);
  }

  /// Analyzes a parsed document that needs no {@link DocumentContext}.
  public static AnalysisResult analyze(ParseResult parsed) {
    return analyze(parsed, DocumentContext.empty());
  }

  /// Keeps the parse diagnostics in the result. The attachments of `context` complete what the
  /// document says about its files. Its title is not part of the metadata, and only
  /// {@link AnalysisResult#anchorOf} reads it.
  public static AnalysisResult analyze(ParseResult parsed, DocumentContext context) {
    Objects.requireNonNull(context);
    var document = parsed.document();
    if (document == null) {
      return Results.Analyzed.failed(parsed.diagnostics());
    }
    var attachments = AttachmentInventory.from(context.attachments());
    var facts =
        AdfDocumentAnalyzer.analyze(
            document,
            UnknownNodePolicy.PLACEHOLDER,
            attachments,
            (card, _) -> card.title(),
            Set.of());
    return new Results.Analyzed(
        facts.metadata(), facts.outline(), context.title(), parsed.diagnostics());
  }

  /// Analyzes a document that needs no {@link DocumentContext}.
  public static AnalysisResult analyze(AdfDocument document) {
    return analyze(document, DocumentContext.empty());
  }

  public static AnalysisResult analyze(AdfDocument document, DocumentContext context) {
    return analyze(new Results.Parsed(Objects.requireNonNull(document), List.of()), context);
  }
}
