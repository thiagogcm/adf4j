package dev.nthings.adf4j.options;

import org.jspecify.annotations.Nullable;

/// Finds the id of a Confluence page that a link names only by its title, as in
/// `/wiki/display/DOCS/Release+notes`. The {@link PageLinkResolver} then receives the link with
/// that id. It is not asked when the converter has no `PageLinkResolver`.
///
/// ```java
/// page -> idsByTitle.get(page.title())
/// ```
///
/// Null, blank, or a thrown exception keeps what the document has. A thrown exception emits a
/// diagnostic.
@FunctionalInterface
public interface PageIdResolver {
  @Nullable String resolve(PageIdRequest request);
}
