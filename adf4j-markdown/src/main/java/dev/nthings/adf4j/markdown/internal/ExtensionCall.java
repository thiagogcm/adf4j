package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.ast.AdfExtension;
import dev.nthings.adf4j.internal.render.RenderRejected;
import dev.nthings.adf4j.markdown.ExtensionContext;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// One extension being rendered. Its custom renderers and the built-in output share the body, so
/// a renderer that asks for it and then declines reports nothing twice.
public final class ExtensionCall implements ExtensionContext {
  private final AdfExtension node;
  private final RenderContext context;
  private final BlockRenderer blockRenderer;
  private @Nullable String body;
  private @Nullable RenderRejected rejection;

  ExtensionCall(AdfExtension node, RenderContext context, BlockRenderer blockRenderer) {
    this.node = node;
    this.context = context;
    this.blockRenderer = blockRenderer;
  }

  @Override
  public String renderBody() {
    rethrowRejection();
    var rendered = body;
    if (rendered == null) {
      try {
        rendered = blockRenderer.renderBlocks(node, context);
      } catch (RenderRejected rejected) {
        rejection = rejected;
        throw rejected;
      }
      body = rendered;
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

  /// First answer of the custom renderers; `null` leaves the extension to the built-in output.
  @Nullable String customOutput() {
    var session = context.session();
    for (var renderer : session.extensionRenderers()) {
      var rendered =
          session
              .events()
              .callbacks()
              .call("ExtensionRenderer", path(), () -> renderer.render(node, this));
      // The rejection of an unknown node in the body stops the conversion. It is not a failure of
      // the callback it passed through, which may even have caught it.
      rethrowRejection();
      if (rendered != null) {
        return rendered;
      }
    }
    return null;
  }

  private void rethrowRejection() {
    if (rejection != null) {
      throw rejection;
    }
  }
}
