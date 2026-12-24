package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.markdown.ExtensionRenderer;
import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/// The extension renderers of a converter. `configuredExcerpts` is apart from the others because it
/// belongs to the excerpts: an `ExcerptResolver` answers with ADF, and the portable configuration
/// holds Markdown.
public record ExtensionRenderers(
    List<ExtensionRenderer> renderers, @Nullable ExtensionRenderer configuredExcerpts) {

  public ExtensionRenderers {
    renderers = List.copyOf(renderers);
  }

  public ExtensionRenderers withRenderers(List<ExtensionRenderer> replacement) {
    return new ExtensionRenderers(replacement, configuredExcerpts);
  }

  public ExtensionRenderers withoutConfiguredExcerpts() {
    return new ExtensionRenderers(renderers, null);
  }

  /// In the order in which they are asked.
  List<ExtensionRenderer> all() {
    return Stream.concat(renderers.stream(), Stream.ofNullable(configuredExcerpts)).toList();
  }
}
