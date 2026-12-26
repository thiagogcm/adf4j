package dev.nthings.adf4j.internal.analyze;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/// The only heading slug algorithm: GFM-style slugs (lowercased, spaces to `-`, other
/// punctuation dropped, `-n` suffix for repeats, `"section"` when nothing is left).
final class HeadingSlugger {

  private static final String DEFAULT_ID = "section";
  private static final Pattern DROPPED =
      Pattern.compile("[^\\w-]+", Pattern.UNICODE_CHARACTER_CLASS);

  // Next to `taken`, so that a heading repeated many times does not try every suffix again.
  private final Map<String, Integer> uses = new HashMap<>();
  private final Set<String> reserved;
  private final Set<String> taken;

  /// Slugs avoid each anchor in `explicit` and `reserved`.
  HeadingSlugger(Set<String> explicit, Set<String> reserved) {
    this.reserved = reserved;
    this.taken = new HashSet<>(explicit);
  }

  /// Normalized base slug for `text`, reusable across sluggers without re-running the regex.
  static String baseSlug(String text) {
    var normalized =
        DROPPED.matcher(text.toLowerCase(Locale.ROOT).replace(' ', '-')).replaceAll("");
    return normalized.isEmpty() ? DEFAULT_ID : normalized;
  }

  /// A slug for the {@link #baseSlug} `base` that this slugger has not returned before.
  String uniqueSlug(String base) {
    var slug = nextSlug(base);
    while (reserved.contains(slug) || !taken.add(slug)) {
      slug = nextSlug(base);
    }
    return slug;
  }

  private String nextSlug(String base) {
    var count = uses.merge(base, 1, Integer::sum);
    return count == 1 ? base : base + "-" + (count - 1);
  }
}
