package dev.nthings.adf4j.options;

import dev.nthings.adf4j.internal.Requests;
import dev.nthings.adf4j.metadata.ExcerptIncludeReference;

/// An `excerpt-include` macro that the output needs the excerpt for. Only the library creates it.
///
/// A conversion asks once for each distinct reference and reuses the answer.
public sealed interface ExcerptRequest permits Requests.Excerpt {

  /// The source page and the excerpt name, as in `ContentMetadata.excerptIncludes()`.
  ExcerptIncludeReference reference();

  /// JSON Pointer to the first macro with this reference.
  String path();

  /// The document being converted, as passed to the converter.
  DocumentContext document();
}
