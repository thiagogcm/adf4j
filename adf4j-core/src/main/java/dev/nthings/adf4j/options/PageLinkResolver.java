package dev.nthings.adf4j.options;

import org.jspecify.annotations.Nullable;

/// Resolves a Confluence page to the {@link PageLink} that links, cards, and page-tree entries use.
///
/// The URL of the answer replaces the whole original URL. Append {@link PageLinkRequest#fragment}
/// to keep pointing at the same section:
///
/// ```java
/// link -> PageLink.of("pages/" + link.pageId() + ".md" + link.fragment())
/// ```
///
/// Null or a thrown exception keeps what the document has. A thrown exception emits a diagnostic.
@FunctionalInterface
public interface PageLinkResolver {
  @Nullable PageLink resolve(PageLinkRequest request);
}
