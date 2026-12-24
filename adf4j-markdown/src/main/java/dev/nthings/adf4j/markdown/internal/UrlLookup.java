package dev.nthings.adf4j.markdown.internal;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// The configured URLs of one kind of resource: those listed by id, and a template for the others.
/// The renderer sanitizes the scheme of what this returns.
record UrlLookup(Map<String, String> urls, @Nullable String template) {

  static final UrlLookup NONE = new UrlLookup(Map.of(), null);

  private static final char[] HEX = "0123456789ABCDEF".toCharArray();

  /// The URL listed for `id`, unless it is blank, else the template filled with `values`. `null`
  /// when neither answers.
  @Nullable String url(String id, Map<String, String> values) {
    var listed = urls.get(id);
    if (listed != null && !listed.isBlank()) {
      return listed;
    }
    return template == null
        ? null
        : Placeholders.fill(template, name -> percentEncoded(values.getOrDefault(name, "")));
  }

  // Keeps only the RFC 3986 unreserved characters, so that a value from the document cannot change
  // the structure of the URL.
  private static String percentEncoded(String value) {
    var out = new StringBuilder(value.length());
    for (var b : value.getBytes(StandardCharsets.UTF_8)) {
      if (isUnreserved((char) (b & 0xFF))) {
        out.append((char) b);
      } else {
        out.append('%').append(HEX[(b >> 4) & 0xF]).append(HEX[b & 0xF]);
      }
    }
    return out.toString();
  }

  private static boolean isUnreserved(char ch) {
    return (ch >= 'A' && ch <= 'Z')
        || (ch >= 'a' && ch <= 'z')
        || (ch >= '0' && ch <= '9')
        || ch == '-'
        || ch == '_'
        || ch == '.'
        || ch == '~';
  }
}
