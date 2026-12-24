package dev.nthings.adf4j.internal.analyze;

import dev.nthings.adf4j.ast.AdfInline;
import dev.nthings.adf4j.ast.InlineExtension;
import dev.nthings.adf4j.ast.MediaInline;
import dev.nthings.adf4j.internal.analyze.ConfluenceMacro.Anchor;
import dev.nthings.adf4j.internal.analyze.ConfluenceMacro.InlineMediaImage;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// Heading text and explicit anchor shared by analyze (slugging) and render (emission).
public final class HeadingContent {

  private HeadingContent() {}

  /// Id of the first `anchor` macro that carries one, or `null`.
  public static @Nullable String extractAnchorId(List<AdfInline> content) {
    for (var node : content) {
      if (node instanceof InlineExtension extension
          && ConfluenceMacro.of(extension) instanceof Anchor(var id, _)
          && id != null) {
        return id;
      }
    }
    return null;
  }

  /// Whether `node` is an `anchor` macro, which gives the heading its id and shows nothing.
  public static boolean isAnchor(AdfInline node) {
    return node instanceof InlineExtension extension
        && ConfluenceMacro.of(extension) instanceof Anchor;
  }

  /// Whether `node` shows an image, which a heading keeps apart from the text beside it.
  public static boolean isImage(@Nullable AdfInline node) {
    return node instanceof MediaInline
        || node instanceof InlineExtension extension
            && ConfluenceMacro.of(extension) instanceof InlineMediaImage;
  }
}
