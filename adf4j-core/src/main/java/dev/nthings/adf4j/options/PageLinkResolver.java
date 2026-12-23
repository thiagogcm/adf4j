package dev.nthings.adf4j.options;

import org.jspecify.annotations.Nullable;

/// Rewrites a page link from its Confluence page node ID.
///
/// Null, blank, or a thrown exception keeps the original URL. A thrown exception emits a
/// diagnostic. The same hook rewrites page cards and page-tree entries.
@FunctionalInterface
public interface PageLinkResolver {
  @Nullable String resolve(String pageNodeId);
}
