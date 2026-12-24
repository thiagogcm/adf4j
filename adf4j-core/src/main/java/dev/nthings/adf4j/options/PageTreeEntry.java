package dev.nthings.adf4j.options;

import dev.nthings.adf4j.internal.PageTreeEntryRecord;
import org.jspecify.annotations.Nullable;

/// One descendant page in an expanded `pagetree` or `children` macro, returned by a
/// {@link PageTreeResolver}. Iteration order and `depth` describe the page hierarchy.
///
/// ```java
/// PageTreeEntry.of(0, "Getting started").withPageId("12345")
/// ```
///
/// Markdown renders entries as an indented bullet list.
public sealed interface PageTreeEntry permits PageTreeEntryRecord {

  /// An entry at a 0-based `depth`; a negative one counts as 0. `title` is plain text for the
  /// renderer to escape; null means empty.
  static PageTreeEntry of(int depth, @Nullable String title) {
    return new PageTreeEntryRecord(depth, title == null ? "" : title, null);
  }

  int depth();

  String title();

  /// The page node id that a {@link PageLinkResolver} receives. Without an id or an answer, the
  /// entry stays a plain label.
  @Nullable String pageId();

  PageTreeEntry withPageId(@Nullable String pageId);
}
