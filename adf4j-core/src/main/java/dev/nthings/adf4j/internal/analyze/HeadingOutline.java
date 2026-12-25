package dev.nthings.adf4j.internal.analyze;

import dev.nthings.adf4j.internal.OrderedMaps;
import dev.nthings.adf4j.metadata.OutlineHeading;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/// Backend-neutral heading facts: the headings by JSON Pointer, in document order, the levels that
/// each toc macro covers, the ids of the `anchor` macros, and the generated anchors that are not
/// the slug that the heading has in its document alone. Markdown anchor injection is a render
/// policy and is not part of this model.
public record HeadingOutline(
    Map<String, OutlineHeading> headingsByPath,
    List<TocLevelRange> tocRanges,
    Set<String> explicitAnchors,
    Map<String, String> anchorsByLegacyId,
    Set<String> renamedAnchors) {

  private static final HeadingOutline EMPTY =
      new HeadingOutline(Map.of(), List.of(), Set.of(), Map.of(), Set.of());

  public HeadingOutline {
    headingsByPath = OrderedMaps.copy(headingsByPath);
    tocRanges = List.copyOf(tocRanges);
    explicitAnchors = Set.copyOf(explicitAnchors);
    anchorsByLegacyId = Map.copyOf(anchorsByLegacyId);
    renamedAnchors = Set.copyOf(renamedAnchors);
  }

  /// The outline of a document without content.
  public static HeadingOutline empty() {
    return EMPTY;
  }

  public List<OutlineHeading> headings() {
    return List.copyOf(headingsByPath.values());
  }

  /// Every id that a link within the document can lead to.
  public Set<String> anchors() {
    var anchors = new HashSet<>(explicitAnchors);
    headingsByPath.values().forEach(heading -> anchors.add(heading.anchor()));
    return anchors;
  }

  /// The heading collected at `path`, a JSON Pointer such as `/content/1/content/0`, or `null`
  /// when that occurrence produced no outline entry. Lookup follows source occurrence: a node in
  /// two places has one heading per path.
  public @Nullable OutlineHeading headingAt(String path) {
    return headingsByPath.get(path);
  }

  /// The anchor that `fragment`, without its `#`, means in a link to the document titled
  /// `title`, or `null` when nothing here has it. Confluence writes the text of a heading with
  /// `-` for each space. The old editor wrote it with no spaces, after the title:
  /// `#ReleaseNotes-KnownIssues`.
  public @Nullable String anchorOf(String fragment, @Nullable String title) {
    if (isAnchor(fragment)) {
      return fragment;
    }
    var decoded = decoded(fragment);
    if (isAnchor(decoded)) {
      return decoded;
    }
    var anchor = anchorsByLegacyId.getOrDefault(fragment, anchorsByLegacyId.get(decoded));
    if (anchor != null) {
      return anchor;
    }
    // Headings such as `1.1 Scope` and `11 Scope` differ only in their exact form.
    var oldPrefix = title == null ? null : withSpacesAs("", title) + "-";
    for (var heading : headingsByPath.values()) {
      if (decoded.equals(withSpacesAs("-", heading.text()))
          || oldPrefix != null && decoded.equals(oldPrefix + withSpacesAs("", heading.text()))) {
        return heading.anchor();
      }
    }
    var name = lettersAndDigits(decoded);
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

  private boolean isAnchor(String value) {
    return explicitAnchors.contains(value)
        || headingsByPath.values().stream().anyMatch(heading -> heading.anchor().equals(value));
  }

  /// `fragment` without its percent-encoding, or as it is when that is malformed.
  public static String decoded(String fragment) {
    try {
      // The decoder is for form data, where `+` is a space.
      return URLDecoder.decode(fragment.replace("+", "%2B"), StandardCharsets.UTF_8);
    } catch (IllegalArgumentException _) {
      return fragment;
    }
  }

  private static String withSpacesAs(String replacement, String text) {
    return text.strip().replaceAll("\\s+", replacement);
  }

  private static String lettersAndDigits(String value) {
    return value
        .codePoints()
        .filter(Character::isLetterOrDigit)
        .map(Character::toLowerCase)
        .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
        .toString();
  }

  /// Whether the anchor of `heading` differs from its slug, so that only an explicit anchor has it.
  public boolean isRenamed(OutlineHeading heading) {
    return renamedAnchors.contains(heading.anchor());
  }

  /// Whether a toc macro covers `heading`.
  public boolean isTocReferenced(OutlineHeading heading) {
    return tocRanges.stream().anyMatch(range -> range.includes(heading.level()));
  }
}
