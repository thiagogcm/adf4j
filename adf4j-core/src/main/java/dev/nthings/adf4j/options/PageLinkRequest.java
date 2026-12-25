package dev.nthings.adf4j.options;

import dev.nthings.adf4j.internal.Requests;
import org.jspecify.annotations.Nullable;

/// A Confluence page or folder that the output links to. Only the library creates it.
public sealed interface PageLinkRequest permits Requests.PageLink {

  /// The Confluence node id of the page or folder, as in `ContentMetadata.pages()`.
  String pageId();

  /// The URL that the document has for the page, or `null` for a page-tree entry, which has none.
  @Nullable String href();

  /// The fragment of {@link #href} with its `#`, such as `#Rollout-plan`, or an empty string. It
  /// can follow the new destination as it is. For the anchor that the section has in the Markdown
  /// of its page, ask {@link dev.nthings.adf4j.result.AnalysisResult#anchorOf}.
  String fragment();

  /// JSON Pointer to the link mark, card, or page-tree macro.
  String path();

  /// The document being converted, as passed to the converter.
  DocumentContext document();
}
