package dev.nthings.adf4j.options;

import dev.nthings.adf4j.internal.Requests;

/// A Confluence page that a link names by its title. Only the library creates it.
public sealed interface PageIdRequest permits Requests.PageId {

  /// The key of the space, as the URL has it. Confluence ignores its case.
  String spaceKey();

  /// The title of the page, decoded from the URL. Confluence ignores its case.
  String title();

  /// The URL that the document has for the page.
  String href();

  /// JSON Pointer to the link mark or card.
  String path();

  /// The document being converted, as passed to the converter.
  DocumentContext document();
}
