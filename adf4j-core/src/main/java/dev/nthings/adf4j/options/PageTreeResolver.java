package dev.nthings.adf4j.options;

import dev.nthings.adf4j.metadata.PageTreeReference;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// Expands a page-tree or children macro into a flat, depth-tagged list.
///
/// An empty list renders nothing. Null, or a thrown exception, leaves a placeholder. A thrown
/// exception emits a diagnostic.
@FunctionalInterface
public interface PageTreeResolver {
  @Nullable List<PageTreeEntry> resolve(PageTreeReference reference);
}
