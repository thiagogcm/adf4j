package dev.nthings.adf4j.options;

import org.jspecify.annotations.Nullable;

/// Resolves a Confluence page to the destination that links, cards, and page-tree entries use.
///
/// The answer replaces the whole URL, including its query and fragment. Append
/// {@link PageLinkRequest#fragment} to keep pointing at the same section:
///
/// ```java
/// link -> "pages/" + link.pageId() + ".md" + link.fragment()
/// ```
///
/// Null, blank, or a thrown exception keeps the original URL. A thrown exception emits a
/// diagnostic.
@FunctionalInterface
public interface PageLinkResolver {
  @Nullable String resolve(PageLinkRequest request);
}
