package dev.nthings.adf4j.internal.analyze;

import dev.nthings.adf4j.internal.OrderedMaps;
import dev.nthings.adf4j.metadata.OutlineHeading;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// Backend-neutral heading facts: the headings by JSON Pointer, in document order, and the levels
/// that each toc macro covers. Markdown anchor injection is a render policy and is not part of this
/// model.
public record HeadingOutline(
    Map<String, OutlineHeading> headingsByPath, List<TocLevelRange> tocRanges) {

  public HeadingOutline {
    headingsByPath = OrderedMaps.copy(headingsByPath);
    tocRanges = List.copyOf(tocRanges);
  }

  public List<OutlineHeading> headings() {
    return List.copyOf(headingsByPath.values());
  }

  /// The heading collected at `path`, a JSON Pointer such as `/content/1/content/0`, or `null`
  /// when that occurrence produced no outline entry. Lookup follows source occurrence: a node in
  /// two places has one heading per path.
  public @Nullable OutlineHeading headingAt(String path) {
    return headingsByPath.get(path);
  }

  /// Whether a toc macro covers `heading`.
  public boolean isTocReferenced(OutlineHeading heading) {
    return tocRanges.stream().anyMatch(range -> range.includes(heading.level()));
  }
}
