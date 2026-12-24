package dev.nthings.adf4j.internal.analyze;

import dev.nthings.adf4j.internal.AdfText;
import dev.nthings.adf4j.internal.Strings;
import java.util.Map;

/// The clamped 1..6 heading-level window a `toc` macro covers (min/max swapped if inverted).
public record TocLevelRange(int min, int max) {

  public static TocLevelRange of(Map<String, String> macroParams) {
    var first = AdfText.clampHeadingLevel(Strings.parseInt(macroParams.get("minLevel"), 1));
    var second = AdfText.clampHeadingLevel(Strings.parseInt(macroParams.get("maxLevel"), 6));
    return new TocLevelRange(Math.min(first, second), Math.max(first, second));
  }

  public boolean includes(int level) {
    return level >= min && level <= max;
  }
}
