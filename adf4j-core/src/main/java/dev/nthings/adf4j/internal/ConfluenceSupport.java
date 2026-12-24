package dev.nthings.adf4j.internal;

import dev.nthings.adf4j.ast.Attributes;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/// Which Confluence page a link points at.
public final class ConfluenceSupport {

  // One tail for path, query, and fragment: a part for each backtracks over a hostile URL.
  private static final Pattern CONFLUENCE_PAGE_URL_PATTERN =
      Pattern.compile(
          "(?:https?://[^/]+)?(?:/wiki)?(?:/spaces/[^/]+)?/pages/(?:edit-v\\d+/)?(\\d+)(?:[/?#].*)?",
          Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

  private ConfluenceSupport() {}

  /// Page node id a link points at, or `null` for a non-page link. The URL id wins over the
  /// `__confluenceMetadata` of the link's or card's `attrs`. Metadata extraction and
  /// `PageLinkResolver` share it, so both treat the same links as pages.
  public static @Nullable String pageNodeId(String url, Attributes attrs) {
    var normalizedUrl = url.strip();
    if (normalizedUrl.isEmpty() || "#".equals(normalizedUrl)) {
      return null;
    }
    var matcher = CONFLUENCE_PAGE_URL_PATTERN.matcher(normalizedUrl);
    if (matcher.matches()) {
      return matcher.group(1);
    }
    var metadata = attrs.object("__confluenceMetadata");
    return Strings.firstNonBlankStripped(
        metadata.string("pageId"), metadata.string("contentId"), metadata.string("id"));
  }
}
