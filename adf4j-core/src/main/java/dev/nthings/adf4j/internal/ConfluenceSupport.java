package dev.nthings.adf4j.internal;

import dev.nthings.adf4j.ast.Attributes;
import dev.nthings.adf4j.internal.LinkedPage.ById;
import dev.nthings.adf4j.internal.LinkedPage.ByTitle;
import java.net.URLDecoder;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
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

  private static final Pattern DISPLAY_URL =
      Pattern.compile(
          "(?:https?://[^/]+)?/wiki/display/([^/?#]+)/([^/?#]+)/?(?:[?#].*)?",
          Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

  private static final Pattern VIEWPAGE_URL =
      Pattern.compile(
          "(?:https?://[^/]+)?/wiki/pages/viewpage\\.action\\?([^#]*)(?:#.*)?",
          Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

  private ConfluenceSupport() {}

  /// Node id of the page or folder a link points at, or `null` for any other link and for one that
  /// names its page only by the title.
  public static @Nullable String pageNodeId(String url, Attributes attrs) {
    return linkedPage(url, attrs) instanceof ById(var id) ? id : null;
  }

  /// The page or folder a link points at, or `null` for any other link. The URL id wins over the
  /// `__confluenceMetadata` of the link's or card's `attrs`, and any id over a title. Metadata
  /// extraction and `PageLinkResolver` share it, so both treat the same links as pages.
  public static @Nullable LinkedPage linkedPage(String url, Attributes attrs) {
    var id = nodeId(url, attrs);
    return id == null ? titledPage(url.strip()) : new ById(id);
  }

  private static @Nullable String nodeId(String url, Attributes attrs) {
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

  private static @Nullable LinkedPage titledPage(String url) {
    var display = DISPLAY_URL.matcher(url);
    if (display.matches()) {
      return titledPage(url, display.group(1), display.group(2));
    }
    var viewpage = VIEWPAGE_URL.matcher(url);
    return viewpage.matches()
        ? titledPage(
            url, parameter(viewpage.group(1), "spaceKey="), parameter(viewpage.group(1), "title="))
        : null;
  }

  private static @Nullable LinkedPage titledPage(
      String url, @Nullable String encodedKey, @Nullable String encodedTitle) {
    var spaceKey = decoded(encodedKey);
    var title = decoded(encodedTitle);
    return spaceKey == null || title == null ? null : new ByTitle(spaceKey, title, url);
  }

  private static @Nullable String parameter(String query, String prefix) {
    for (var parameter : query.split("&")) {
      if (parameter.startsWith(prefix)) {
        return parameter.substring(prefix.length());
      }
    }
    return null;
  }

  // Confluence writes a title as form data, with `+` for a space, in the path too.
  private static @Nullable String decoded(@Nullable String value) {
    try {
      return value == null
          ? null
          : Strings.trimToNull(URLDecoder.decode(value, StandardCharsets.UTF_8));
    } catch (IllegalArgumentException _) {
      return null;
    }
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
