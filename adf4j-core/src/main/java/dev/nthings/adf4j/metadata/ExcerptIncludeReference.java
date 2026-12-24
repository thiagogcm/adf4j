package dev.nthings.adf4j.metadata;

import dev.nthings.adf4j.internal.OrderedMaps;
import dev.nthings.adf4j.internal.Strings;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// A Confluence `excerpt-include` macro occurrence: a metadata fact, and what an
/// `ExcerptResolver` resolves.
///
/// `page` is the macro's unnamed parameter: the source page's *title*, optionally
/// `SPACEKEY:`-prefixed. It is not a page node ID, so it is absent from `ContentMetadata.pages()`.
/// `parameters` holds the named parameters.
public record ExcerptIncludeReference(String page, Map<String, String> parameters) {

  public ExcerptIncludeReference {
    parameters = parameters == null ? Map.of() : OrderedMaps.copy(parameters);
  }

  /// The trimmed `name` parameter, or `null` for the unnamed excerpt.
  public @Nullable String excerptName() {
    return Strings.trimToNull(parameters.get("name"));
  }
}
