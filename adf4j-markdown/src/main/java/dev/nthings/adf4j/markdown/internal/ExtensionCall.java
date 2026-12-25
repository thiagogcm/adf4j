package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.ast.AdfExtension;
import dev.nthings.adf4j.markdown.ExtensionContext;
import dev.nthings.adf4j.options.DocumentContext;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// One extension being rendered. Its custom renderers and the built-in output share the body, so
/// a renderer that asks for it and then declines reports nothing twice.
public final class ExtensionCall implements ExtensionContext {
  private final AdfExtension node;
  private final RenderContext context;
  private @Nullable String body;

  ExtensionCall(AdfExtension node, RenderContext context) {
    this.node = node;
    this.context = context;
  }

  @Override
  public String renderBody() {
    var rendered = body;
    if (rendered == null) {
      rendered = BlockRenderer.renderBlocks(node, context);
      body = rendered;
    }
    return rendered;
  }

  @Override
  public String renderDocument(AdfDocument document, DocumentContext description) {
    Objects.requireNonNull(document, "document");
    Objects.requireNonNull(description, "context");
    var rendered =
        context
            .session()
            .resources()
            .expandDocument(
                document,
                () ->
                    BlockRenderer.renderBlocks(
                        document, context.including(document, description).outsideHeading()));
    if (rendered == null) {
      throw new IllegalStateException("The document includes itself or is nested too deeply");
    }
    return rendered;
  }

  @Override
  public String escape(String text) {
    return context.session().writer().text(Objects.requireNonNull(text, "text"), true);
  }

  @Override
  public String path() {
    return context.path();
  }

  @Override
  public DocumentContext document() {
    return context.session().resources().context();
  }

  /// First answer of the custom renderers; `null` leaves the extension to the built-in output.
  @Nullable String customOutput() {
    var session = context.session();
    for (var renderer : session.extensions().renderers()) {
      var rendered =
          session
              .events()
              .callbacks()
              .call("ExtensionRenderer", path(), () -> renderer.render(node, this));
      if (rendered != null) {
        return rendered;
      }
    }
    return null;
  }
}
