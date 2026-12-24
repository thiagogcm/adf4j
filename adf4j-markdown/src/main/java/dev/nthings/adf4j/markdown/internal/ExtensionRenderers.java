package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.markdown.ExtensionRenderer;
import dev.nthings.adf4j.metadata.ExcerptIncludeReference;
import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// What gives a converter ready Markdown: its extension renderers, and the excerpts of the portable
/// configuration. The excerpts are apart from an `ExcerptResolver` because that answers with ADF.
public record ExtensionRenderers(
    List<ExtensionRenderer> renderers,
    @Nullable Function<ExcerptIncludeReference, @Nullable String> configuredExcerpts) {

  public ExtensionRenderers {
    renderers = List.copyOf(renderers);
  }

  public ExtensionRenderers withRenderers(List<ExtensionRenderer> replacement) {
    return new ExtensionRenderers(replacement, configuredExcerpts);
  }

  public ExtensionRenderers withoutConfiguredExcerpts() {
    return new ExtensionRenderers(renderers, null);
  }

  /// The configured Markdown of an excerpt, or `null`.
  @Nullable String excerpt(ExcerptIncludeReference reference) {
    return configuredExcerpts == null ? null : configuredExcerpts.apply(reference);
  }
}
