package dev.nthings.adf4j.options;

import dev.nthings.adf4j.internal.PageLinkRecord;
import org.jspecify.annotations.Nullable;

/// Where links to a Confluence page go and what the page is called, returned by a
/// {@link PageLinkResolver}.
///
/// ```java
/// PageLink.of("pages/12345.md").withTitle("Rollout plan")
/// ```
///
/// Each part stands on its own: where one is null, the output keeps what the document has.
public sealed interface PageLink permits PageLinkRecord {

  /// A link to `url`, which replaces the whole original URL, including its query and fragment. Null
  /// or blank keeps the original.
  static PageLink of(@Nullable String url) {
    return new PageLinkRecord(url, null);
  }

  @Nullable String url();

  /// The label of a smart card, as plain text for the renderer to escape. Text links and page-tree
  /// entries have a label of their own and do not use it.
  @Nullable String title();

  /// Null or blank keeps the label that the card has without an answer: the title in its own data,
  /// or its URL.
  PageLink withTitle(@Nullable String title);
}
