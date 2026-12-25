package dev.nthings.adf4j.options;

import dev.nthings.adf4j.internal.Requests;
import dev.nthings.adf4j.metadata.PageTreeReference;

/// A `pagetree` or `children` macro that the output needs the page hierarchy for. Only the library
/// creates it.
public sealed interface PageTreeRequest permits Requests.PageTree {

  /// The macro, its root page, and its parameters, as in `ContentMetadata.pageTrees()`.
  PageTreeReference reference();

  /// JSON Pointer to the macro.
  String path();

  /// The document being converted, as passed to the converter.
  DocumentContext document();
}
