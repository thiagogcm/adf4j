package dev.nthings.adf4j.internal.analyze;

import dev.nthings.adf4j.internal.OrderedMaps;
import dev.nthings.adf4j.metadata.OutlineHeading;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/// Backend-neutral heading facts: the headings by JSON Pointer, in document order, the levels that
/// each toc macro covers, and the ids of the `anchor` macros. Markdown anchor injection is a render
/// policy and is not part of this model.
public record HeadingOutline(
    Map<String, OutlineHeading> headingsByPath,
    List<TocLevelRange> tocRanges,
    Set<String> explicitAnchors,
    Map<String, String> anchorsByLegacyId) {

  public HeadingOutline {
    headingsByPath = OrderedMaps.copy(headingsByPath);
    tocRanges = List.copyOf(tocRanges);
    explicitAnchors = Set.copyOf(explicitAnchors);
    anchorsByLegacyId = Map.copyOf(anchorsByLegacyId);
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

  /// The anchor that `fragment` means in a link within the document titled `title`, or `null` when
  /// nothing here has it. Confluence writes the text of a heading with `-` for each space. The old
  /// editor wrote it with no spaces, after the title: `#ReleaseNotes-KnownIssues`.
  public @Nullable String anchorOf(String fragment, @Nullable String title) {
    if (explicitAnchors.contains(fragment)
        || headingsByPath.values().stream().anyMatch(h -> h.anchor().equals(fragment))) {
      return fragment;
    }
    var anchor = anchorsByLegacyId.get(fragment);
    if (anchor != null) {
      return anchor;
    }
    var name = lettersAndDigits(decoded(fragment));
    if (name.isEmpty()) {
      return null;
    }
    var prefix = title == null ? "" : lettersAndDigits(title);
    @Nullable String afterTitle = null;
    for (var heading : headingsByPath.values()) {
      var text = lettersAndDigits(heading.text());
      if (name.equals(text)) {
        return heading.anchor();
      }
      if (afterTitle == null && !text.isEmpty() && name.equals(prefix + text)) {
        afterTitle = heading.anchor();
      }
    }
    return afterTitle;
  }

  private static String decoded(String fragment) {
    try {
      return URLDecoder.decode(fragment, StandardCharsets.UTF_8);
    } catch (IllegalArgumentException _) {
      return fragment;
    }
  }

  private static String lettersAndDigits(String value) {
    return value
        .codePoints()
        .filter(Character::isLetterOrDigit)
        .map(Character::toLowerCase)
        .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
        .toString();
  }

  /// Whether a toc macro covers `heading`.
  public boolean isTocReferenced(OutlineHeading heading) {
    return tocRanges.stream().anyMatch(range -> range.includes(heading.level()));
  }
}
