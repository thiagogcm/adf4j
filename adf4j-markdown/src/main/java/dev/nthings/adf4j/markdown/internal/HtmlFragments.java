package dev.nthings.adf4j.markdown.internal;

import org.jspecify.annotations.Nullable;

final class HtmlFragments {

  private HtmlFragments() {}

  /// An empty `<a id>` target, or `""` without an id.
  static String anchor(@Nullable String id) {
    return id == null ? "" : "<a id=\"" + escape(id) + "\"></a>";
  }

  /// Escapes text for an HTML element or a quoted attribute. Line breaks too: a blank line would
  /// end the HTML and leave the rest to be read as Markdown.
  static String escape(String value) {
    return value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("\n", "&#10;")
        .replace("\r", "&#13;");
  }
}
