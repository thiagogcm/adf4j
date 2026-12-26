package dev.nthings.adf4j.internal.analyze;

import dev.nthings.adf4j.ast.AdfCard;
import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.internal.AttachmentInventory;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import java.util.Set;
import java.util.function.BiFunction;
import org.jspecify.annotations.Nullable;

/// The analyze phase. One {@link AdfNodeWalker} pass feeds the heading and
/// metadata collectors. It reports no diagnostics, because only a renderer knows what its output
/// loses.
public final class AdfDocumentAnalyzer {

  private AdfDocumentAnalyzer() {}

  /// `cardTitle` gives the title that the output shows for the card at a JSON Pointer, or `null`
  /// for none. No generated heading anchor is one of `reservedAnchors`.
  public static DocumentFacts analyze(
      AdfDocument document,
      UnknownNodePolicy unknownNodePolicy,
      AttachmentInventory attachments,
      BiFunction<AdfCard, String, @Nullable String> cardTitle,
      Set<String> reservedAnchors) {
    var headingCollector = new AdfHeadingCollector(unknownNodePolicy, cardTitle, reservedAnchors);
    var metadataExtractor = new AdfContentMetadataExtractor(attachments);
    AdfNodeWalker.walk(
        document,
        (node, path) -> {
          headingCollector.visit(node, path);
          metadataExtractor.visit(node);
        });

    var outline = headingCollector.build();
    return new DocumentFacts(outline, metadataExtractor.build(outline.headings()));
  }

  /// Heading outline only, skipping metadata extraction (for included documents whose metadata is
  /// discarded).
  public static HeadingOutline outline(
      AdfDocument document,
      UnknownNodePolicy unknownNodePolicy,
      BiFunction<AdfCard, String, @Nullable String> cardTitle,
      Set<String> reservedAnchors) {
    var headingCollector = new AdfHeadingCollector(unknownNodePolicy, cardTitle, reservedAnchors);
    AdfNodeWalker.walk(document, headingCollector::visit);
    return headingCollector.build();
  }
}
