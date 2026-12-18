package dev.nthings.adf4j.metadata;

import dev.nthings.adf4j.internal.OrderedMaps;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// A Confluence `excerpt-include` macro occurrence: a metadata fact and the request an
/// `ExcerptResolver` expands.
///
/// `page` is the source page's *title*, optionally `SPACEKEY:`-prefixed. It is not a page node ID,
/// so it is absent from `ContentMetadata.pageIds()`. `excerptName` is null for the unnamed excerpt.
/// `parameters` is the macro's full parameter map.
public record ExcerptIncludeReference(
    String page, @Nullable String excerptName, Map<String, String> parameters) {

  public ExcerptIncludeReference {
    parameters = parameters == null ? Map.of() : OrderedMaps.copy(parameters);
  }
}
