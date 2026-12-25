package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.ast.Adf;
import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.internal.render.AdfDocumentRenderer;
import java.util.List;

/// Turns a document into a Markdown body; diagnostics and unresolved lookups go to the events.
public final class MarkdownAdfRenderer {

  private MarkdownAdfRenderer() {}

  /// An {@link AdfDocumentRenderer} bound to these options. Each call gets a fresh
  /// {@link RenderSession}.
  public static AdfDocumentRenderer forOptions(
      MarkdownOptions markdown, ExtensionRenderers extensions) {
    return (document, environment) ->
        render(document, new RenderSession(environment, markdown, extensions));
  }

  private static String render(AdfDocument document, RenderSession session) {
    var context = new RenderContext(session);
    var body = BlockRenderer.renderBlocks(document, context);
    var title = session.environment().document().title();
    return title == null
        ? body
        : MarkdownBlocks.join(
            List.of(BlockRenderer.renderBlock(Adf.heading(1, title), context), body));
  }
}
