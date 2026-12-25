package dev.nthings.adf4j.internal;

import dev.nthings.adf4j.ast.Attributes;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Base64;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/// Which Confluence page or folder a link points at.
public final class ConfluenceSupport {

  // One tail for path, query, and fragment: a part for each backtracks over a hostile URL.
  private static final Pattern PAGE_URL =
      Pattern.compile(
          "(?:https?://[^/]+)?"
              + "(?:(?:/wiki)?(?:/spaces/[^/]+)?/pages/(?:edit-v\\d+/)?"
              + "|/wiki/spaces/[^/]+/folder/"
              + "|/wiki/pages/viewpage\\.action\\?(?:[^#]*&)?pageId=)"
              + "(\\d+)(?:[/?&#].*)?",
          Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

  private static final Pattern SHORT_URL =
      Pattern.compile(
          "(?:https?://[^/]+)?/wiki/x/([\\w-]{1,11})/?(?:[?#].*)?",
          Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

  private ConfluenceSupport() {}

  /// Node id of the page or folder a link points at, or `null` for any other link. The URL id wins
  /// over the `__confluenceMetadata` of the link's or card's `attrs`. Metadata extraction and
  /// `PageLinkResolver` share it, so both treat the same links as pages.
  public static @Nullable String pageNodeId(String url, Attributes attrs) {
    var normalizedUrl = url.strip();
    if (normalizedUrl.isEmpty() || "#".equals(normalizedUrl)) {
      return null;
    }
    var page = PAGE_URL.matcher(normalizedUrl);
    if (page.matches()) {
      return page.group(1);
    }
    var shortened = SHORT_URL.matcher(normalizedUrl);
    if (shortened.matches()) {
      return shortUrlId(shortened.group(1));
    }
    var metadata = attrs.object("__confluenceMetadata");
    return Strings.firstNonBlankStripped(
        metadata.string("pageId"), metadata.string("contentId"), metadata.string("id"));
  }

  // The key of a short URL is the id as little-endian bytes in Base64, without the `A`s at the end
  // that stand for zeros, and with `-` for `/` and `_` for `+`.
  private static @Nullable String shortUrlId(String key) {
    var base64 = key.replace('-', '/').replace('_', '+') + "A".repeat(12 - key.length());
    var bytes = Base64.getDecoder().decode(base64);
    var id = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getLong();
    return id > 0 ? Long.toString(id) : null;
  }
}
