package dev.nthings.adf4j.markdown.internal;

import java.util.List;
import java.util.function.UnaryOperator;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/// The `{name}` placeholders of a configured template.
final class Placeholders {

  private static final Pattern PLACEHOLDER = Pattern.compile("\\{([^}]*)}");

  private Placeholders() {}

  /// The names in `template`, in order of appearance.
  static List<String> names(String template) {
    return PLACEHOLDER.matcher(template).results().map(token -> token.group(1)).toList();
  }

  /// `template` with each placeholder replaced by its value, exactly as `values` returns it.
  static String fill(String template, UnaryOperator<String> values) {
    return PLACEHOLDER
        .matcher(template)
        .replaceAll((MatchResult token) -> Matcher.quoteReplacement(values.apply(token.group(1))));
  }
}
