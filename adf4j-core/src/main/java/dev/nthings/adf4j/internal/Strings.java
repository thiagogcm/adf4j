package dev.nthings.adf4j.internal;

import java.util.Locale;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/// Null-safe string helpers.
public final class Strings {

  private static final Pattern WHITESPACE_RUN = Pattern.compile("\\s+");
  private static final Pattern LINE_BREAK = Pattern.compile("\\R");

  private Strings() {}

  /// Stripped, or `null` when null or blank.
  public static @Nullable String trimToNull(@Nullable String value) {
    if (value == null) {
      return null;
    }
    var stripped = value.strip();
    return stripped.isEmpty() ? null : stripped;
  }

  /// First non-blank candidate, unstripped.
  public static @Nullable String firstNonBlank(@Nullable String... candidates) {
    for (var candidate : candidates) {
      if (candidate != null && !candidate.isBlank()) {
        return candidate;
      }
    }
    return null;
  }

  public static @Nullable String firstNonBlankStripped(@Nullable String... candidates) {
    for (var candidate : candidates) {
      var stripped = trimToNull(candidate);
      if (stripped != null) {
        return stripped;
      }
    }
    return null;
  }

  /// `value` as an `int`, ignoring surrounding whitespace, or `fallback` when it is not one.
  public static int parseInt(@Nullable String value, int fallback) {
    if (value == null) {
      return fallback;
    }
    try {
      return Integer.parseInt(value.strip());
    } catch (NumberFormatException _) {
      return fallback;
    }
  }

  public static String collapseLineBreaks(String value) {
    return LINE_BREAK.matcher(value).replaceAll(" ");
  }

  public static String collapseWhitespace(String value) {
    return replaceWhitespace(value, " ");
  }

  public static String replaceWhitespace(String value, String replacement) {
    return WHITESPACE_RUN.matcher(value).replaceAll(replacement);
  }

  /// The documented wire spelling of an enum constant: `TABLE_FALLBACK` becomes `table-fallback`.
  public static String kebabCase(Enum<?> constant) {
    return constant.name().toLowerCase(Locale.ROOT).replace('_', '-');
  }

  /// RFC 6901 token escaping; `~` must be escaped before `/`.
  public static String pointerToken(String value) {
    return value.replace("~", "~0").replace("/", "~1");
  }
}
