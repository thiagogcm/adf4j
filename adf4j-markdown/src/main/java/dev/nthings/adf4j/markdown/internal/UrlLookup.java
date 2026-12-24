package dev.nthings.adf4j.markdown.internal;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// The configured URLs of one kind of resource: those listed by id, and a template for the others.
/// The renderer sanitizes the scheme of what this returns.
record UrlLookup(Map<String, String> urls, @Nullable String template) {

  static final UrlLookup NONE = new UrlLookup(Map.of(), null);

  /// The URL listed for `id`, unless it is blank, else the template filled with `values`. `null`
  /// when neither answers. A template does not answer when one of its placeholders has no value,
  /// because the URL would miss a part.
  @Nullable String url(String id, Function<String, @Nullable String> values) {
    var listed = urls.get(id);
    if (listed != null && !listed.isBlank()) {
      return listed;
    }
    if (template == null) {
      return null;
    }
    var encoded = new HashMap<String, String>();
    for (var name : Placeholders.names(template)) {
      var value = values.apply(name);
      if (value == null || value.isBlank()) {
        return null;
      }
      encoded.put(name, percentEncoded(value));
    }
    return Placeholders.fill(template, name -> encoded.getOrDefault(name, ""));
  }

  // Keeps only the RFC 3986 unreserved characters, so that a value from the document cannot change
  // the structure of the URL. URLEncoder treats three characters as a form does.
  private static String percentEncoded(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8)
        .replace("+", "%20")
        .replace("*", "%2A")
        .replace("%7E", "~");
  }
}
