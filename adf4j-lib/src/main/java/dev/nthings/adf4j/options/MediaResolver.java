package dev.nthings.adf4j.options;

import dev.nthings.adf4j.ast.AdfMedia;
import org.jspecify.annotations.Nullable;

/// Resolves file media to a URL.
///
/// Null or blank declines to the shared {@link FileResolver}, then the normal fallback. A thrown
/// exception emits a diagnostic.
@FunctionalInterface
public interface MediaResolver {
  @Nullable String resolve(AdfMedia media);
}
