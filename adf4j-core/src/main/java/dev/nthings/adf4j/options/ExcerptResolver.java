package dev.nthings.adf4j.options;

import dev.nthings.adf4j.metadata.ExcerptDefinition;
import org.jspecify.annotations.Nullable;

/// Resolves an `excerpt-include` macro to the excerpt it embeds, typically from the
/// `ContentMetadata.excerpts()` of the source page. Its blocks render like the rest of the
/// document.
///
/// An excerpt with empty content renders nothing. Null, or a thrown exception, leaves a
/// placeholder. A thrown exception emits a diagnostic.
@FunctionalInterface
public interface ExcerptResolver {
  @Nullable ExcerptDefinition resolve(ExcerptRequest request);
}
