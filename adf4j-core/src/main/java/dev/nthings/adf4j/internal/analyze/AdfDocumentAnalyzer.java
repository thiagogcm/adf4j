package dev.nthings.adf4j.internal.analyze;

import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.internal.AttachmentInventory;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import java.util.List;

/// Stateless, thread-safe analyze phase. One {@link AdfNodeWalker} pass feeds the heading and
/// metadata collectors. It reports no diagnostics, because only a renderer knows what its output
/// loses.
public final class AdfDocumentAnalyzer {

  private AdfDocumentAnalyzer() {}

  public static AdfDocumentAnalyzer createDefault() {
    return new AdfDocumentAnalyzer();
  }

  public DocumentFacts analyze(
      AdfDocument document, UnknownNodePolicy unknownNodePolicy, AttachmentInventory attachments) {
    var headingCollector = new AdfHeadingCollector(unknownNodePolicy);
    var metadataExtractor = new AdfContentMetadataExtractor(attachments);
    AdfNodeWalker.walk(document, List.of(headingCollector, metadataExtractor));

    var outline = headingCollector.build();
    return new DocumentFacts(outline, metadataExtractor.build(outline.headings()));
  }
}
