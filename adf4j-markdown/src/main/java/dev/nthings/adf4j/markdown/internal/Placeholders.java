package dev.nthings.adf4j.markdown.internal;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/// The `{name}` placeholders of a configured template.
final class Placeholders {

  private static final Pattern PLACEHOLDER = Pattern.compile("\\{([^}]*)}");

  private Placeholders() {}

  /// The names in `template`, in order of appearance.
  static List<String> names(String template) {
    return compile(template).names();
  }

  /// Pre-parsed template that fills placeholders in one linear pass without running regexes.
  static Compiled compile(String template) {
    var literals = new ArrayList<String>();
    var names = new ArrayList<String>();
    var matcher = PLACEHOLDER.matcher(template);
    var last = 0;
    while (matcher.find()) {
      literals.add(template.substring(last, matcher.start()));
      names.add(matcher.group(1));
      last = matcher.end();
    }
    literals.add(template.substring(last));
    return new Compiled(List.copyOf(literals), List.copyOf(names));
  }

  record Compiled(List<String> literals, List<String> names) {

    /// Replaces every placeholder using `values`, returning `null` if any lookup returns `null`.
    @Nullable String fill(Function<String, @Nullable String> values) {
      if (names.isEmpty()) {
        return literals.getFirst();
      }
      var out = new StringBuilder();
      out.append(literals.getFirst());
      for (var i = 0; i < names.size(); i++) {
        var replacement = values.apply(names.get(i));
        if (replacement == null) {
          return null;
        }
        out.append(replacement).append(literals.get(i + 1));
      }
      return out.toString();
    }
  }
}
