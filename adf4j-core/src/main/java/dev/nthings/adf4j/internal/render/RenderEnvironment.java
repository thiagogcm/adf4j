package dev.nthings.adf4j.internal.render;

import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.internal.AttachmentInventory;
import dev.nthings.adf4j.internal.analyze.AdfDocumentAnalyzer;
import dev.nthings.adf4j.internal.analyze.HeadingOutline;
import dev.nthings.adf4j.internal.resource.ResourceResolver;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import java.util.Set;

/// Renderer-neutral state of one document being rendered: heading outline, the caller's
/// description of the document, unknown-node policy, and indexed attachments. The
/// guarded resource resolver, the event sink, and the anchors in use belong to the whole call, so
/// {@link #including} shares them.
public record RenderEnvironment(
    HeadingOutline headingOutline,
    DocumentContext document,
    UnknownNodePolicy unknownNodePolicy,
    AttachmentInventory attachments,
    ResourceResolver resources,
    RenderEvents events,
    Set<String> anchorsInUse) {

  /// The state for `included`, which `context` describes, when it renders at `path` of this
  /// document. Its generated anchors differ from all those in use.
  public RenderEnvironment including(AdfDocument included, DocumentContext context, String path) {
    var inventory = AttachmentInventory.from(context.attachments());
    var outline =
        AdfDocumentAnalyzer.analyze(
                included,
                unknownNodePolicy,
                inventory,
                (card, _) -> resources.cardTitle(card, path),
                anchorsInUse)
            .outline();
    anchorsInUse.addAll(outline.anchors());
    return new RenderEnvironment(
        outline, context, unknownNodePolicy, inventory, resources, events, anchorsInUse);
  }
}
