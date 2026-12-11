package dev.nthings.adf4j.options;

import dev.nthings.adf4j.metadata.ExcerptDefinition;
import dev.nthings.adf4j.metadata.ExcerptIncludeReference;
import org.jspecify.annotations.Nullable;

/// Resolves a Confluence `excerpt-include` into parsed ADF blocks, typically from the source
/// page's `ContentMetadata.excerpts()`.
///
/// Unlike {@link ExcerptResolver}, this hook is renderer-neutral. Each renderer formats the
/// returned AST in its own output format. An {@link ExcerptDefinition} with empty content
/// suppresses the macro. `null` declines. A thrown exception declines and emits `CALLBACK_FAILED`.
/// The renderer then falls back to {@link ExcerptResolver} or a placeholder.
@FunctionalInterface
public interface ExcerptContentResolver {
  @Nullable ExcerptDefinition resolve(ExcerptIncludeReference reference);
}
