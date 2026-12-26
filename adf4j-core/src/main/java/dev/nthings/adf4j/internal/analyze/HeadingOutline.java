package dev.nthings.adf4j.internal.analyze;

import dev.nthings.adf4j.internal.OrderedMaps;
import dev.nthings.adf4j.internal.Strings;
import dev.nthings.adf4j.metadata.OutlineHeading;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/// Backend-neutral heading facts: the headings by JSON Pointer, in document order, the levels that
/// each toc macro covers, the ids of the `anchor` macros, and the generated anchors that are not
/// the slug that the heading has in its document alone. Markdown anchor injection is a render
/// policy and is not part of this model.
public final class HeadingOutline {

  private static final HeadingOutline EMPTY =
      new HeadingOutline(Map.of(), List.of(), Set.of(), Map.of(), Set.of());

  private final Map<String, OutlineHeading> headingsByPath;
  private final List<TocLevelRange> tocRanges;
  private final Set<String> explicitAnchors;
  private final Map<String, String> anchorsByLegacyId;
  private final Set<String> renamedAnchors;
  private volatile @Nullable AnchorIndex anchorIndex;

  public HeadingOutline(
      Map<String, OutlineHeading> headingsByPath,
      List<TocLevelRange> tocRanges,
      Set<String> explicitAnchors,
      Map<String, String> anchorsByLegacyId,
      Set<String> renamedAnchors) {
    this.headingsByPath = OrderedMaps.copy(headingsByPath);
    this.tocRanges = List.copyOf(tocRanges);
    this.explicitAnchors = Set.copyOf(explicitAnchors);
    this.anchorsByLegacyId = Map.copyOf(anchorsByLegacyId);
    this.renamedAnchors = Set.copyOf(renamedAnchors);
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
    var index = anchorIndex();
    if (index.allAnchors.contains(fragment)) {
      return fragment;
    }
    var decoded = decoded(fragment);
    if (!decoded.equals(fragment) && index.allAnchors.contains(decoded)) {
      return decoded;
    }
    var anchor = anchorsByLegacyId.getOrDefault(fragment, anchorsByLegacyId.get(decoded));
    if (anchor != null) {
      return anchor;
    }
    // Headings such as `1.1 Scope` and `11 Scope` differ only in their exact form. The earliest
    // heading in document order wins across both dashed and title-prefixed forms.
    var dashedMatch = index.byDashed.get(decoded);
    IndexedAnchor compactMatch = null;
    if (title != null) {
      var oldPrefix = withSpacesAs("", title) + "-";
      if (decoded.startsWith(oldPrefix)) {
        compactMatch = index.byCompact.get(decoded.substring(oldPrefix.length()));
      }
    }
    if (dashedMatch != null && compactMatch != null) {
      return dashedMatch.order <= compactMatch.order ? dashedMatch.anchor : compactMatch.anchor;
    }
    if (dashedMatch != null) {
      return dashedMatch.anchor;
    }
    if (compactMatch != null) {
      return compactMatch.anchor;
    }
    var name = lettersAndDigits(decoded);
    if (name.isEmpty()) {
      return null;
    }
    var exact = index.byLettersAndDigits.get(name);
    if (exact != null) {
      return exact;
    }
    if (title != null) {
      var prefix = lettersAndDigits(title);
      if (!prefix.isEmpty() && name.startsWith(prefix) && name.length() > prefix.length()) {
        return index.byLettersAndDigits.get(name.substring(prefix.length()));
      }
    }
    return null;
  }

  private AnchorIndex anchorIndex() {
    var index = anchorIndex;
    if (index == null) {
      index = AnchorIndex.build(explicitAnchors, headingsByPath);
      anchorIndex = index;
    }
    return index;
  }

  /// `fragment` without its percent-encoding, or as it is when that is malformed.
  public static String decoded(String fragment) {
    if (fragment.indexOf('%') < 0) {
      return fragment;
    }
    try {
      // The decoder is for form data, where `+` is a space.
      return URLDecoder.decode(fragment.replace("+", "%2B"), StandardCharsets.UTF_8);
    } catch (IllegalArgumentException _) {
      return fragment;
    }
  }

  private static String withSpacesAs(String replacement, String text) {
    return Strings.replaceWhitespace(text.strip(), replacement);
  }

  private static String lettersAndDigits(String value) {
    var out = new StringBuilder(value.length());
    for (var i = 0; i < value.length(); ) {
      var cp = value.codePointAt(i);
      if (Character.isLetterOrDigit(cp)) {
        out.appendCodePoint(Character.toLowerCase(cp));
      }
      i += Character.charCount(cp);
    }
    return out.toString();
  }

  /// Whether the anchor of `heading` differs from its slug, so that only an explicit anchor has it.
  public boolean isRenamed(OutlineHeading heading) {
    return renamedAnchors.contains(heading.anchor());
  }

  /// Whether a toc macro covers `heading`.
  public boolean isTocReferenced(OutlineHeading heading) {
    return tocRanges.stream().anyMatch(range -> range.includes(heading.level()));
  }

  @Override
  public boolean equals(@Nullable Object other) {
    return this == other
        || other instanceof HeadingOutline that
            && headingsByPath.equals(that.headingsByPath)
            && tocRanges.equals(that.tocRanges)
            && explicitAnchors.equals(that.explicitAnchors)
            && anchorsByLegacyId.equals(that.anchorsByLegacyId)
            && renamedAnchors.equals(that.renamedAnchors);
  }

  @Override
  public int hashCode() {
    return Objects.hash(
        headingsByPath, tocRanges, explicitAnchors, anchorsByLegacyId, renamedAnchors);
  }

  @Override
  public String toString() {
    return "HeadingOutline[headingsByPath="
        + headingsByPath
        + ", tocRanges="
        + tocRanges
        + ", explicitAnchors="
        + explicitAnchors
        + ", anchorsByLegacyId="
        + anchorsByLegacyId
        + ", renamedAnchors="
        + renamedAnchors
        + "]";
  }

  private record IndexedAnchor(int order, String anchor) {}

  private record AnchorIndex(
      Set<String> allAnchors,
      Map<String, IndexedAnchor> byDashed,
      Map<String, IndexedAnchor> byCompact,
      Map<String, String> byLettersAndDigits) {

    static AnchorIndex build(
        Set<String> explicitAnchors, Map<String, OutlineHeading> headingsByPath) {
      var size = headingsByPath.size();
      var allAnchors = HashSet.<String>newHashSet(explicitAnchors.size() + size);
      allAnchors.addAll(explicitAnchors);
      var byDashed = HashMap.<String, IndexedAnchor>newHashMap(size);
      var byCompact = HashMap.<String, IndexedAnchor>newHashMap(size);
      var byLettersAndDigits = HashMap.<String, String>newHashMap(size);
      var order = 0;
      for (var heading : headingsByPath.values()) {
        var anchor = heading.anchor();
        var text = heading.text();
        allAnchors.add(anchor);
        var entry = new IndexedAnchor(order++, anchor);
        byDashed.putIfAbsent(withSpacesAs("-", text), entry);
        byCompact.putIfAbsent(withSpacesAs("", text), entry);
        var normalized = lettersAndDigits(text);
        if (!normalized.isEmpty()) {
          byLettersAndDigits.putIfAbsent(normalized, anchor);
        }
      }
      return new AnchorIndex(allAnchors, byDashed, byCompact, byLettersAndDigits);
    }
  }
}
