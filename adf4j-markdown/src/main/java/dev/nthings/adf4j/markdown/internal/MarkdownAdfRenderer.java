package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.ast.Adf;
import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.internal.render.AdfDocumentRenderer;
import java.util.List;

/// Turns a document into a Markdown body; diagnostics and unresolved lookups go to the events.
/// Stateless: each call gets a fresh {@link RenderSession}.
public final class MarkdownAdfRenderer {

  private final BlockRenderer blockRenderer;

  private MarkdownAdfRenderer(BlockRenderer blockRenderer) {
    this.blockRenderer = blockRenderer;
  }

  public static MarkdownAdfRenderer createDefault() {
    return new MarkdownAdfRenderer(new BlockRenderer());
  }

  /// Returns an {@link AdfDocumentRenderer} bound to these options.
  public AdfDocumentRenderer forOptions(MarkdownOptions markdown, ExtensionRenderers extensions) {
    var renderers = extensions.all();
    return (document, environment) ->
        render(document, new RenderSession(environment, markdown, renderers));
  }

  private String render(AdfDocument document, RenderSession session) {
    var context = new RenderContext(session);
    var body = blockRenderer.renderBlocks(document, context);
    var title = session.environment().title();
    return title == null
        ? body
        : MarkdownBlocks.join(
            List.of(blockRenderer.renderBlock(Adf.heading(1, title), context), body));
  }
}
