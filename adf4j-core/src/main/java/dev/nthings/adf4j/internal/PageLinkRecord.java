package dev.nthings.adf4j.internal;

import dev.nthings.adf4j.options.PageLink;
import org.jspecify.annotations.Nullable;

/// The only {@link PageLink}. A blank part is `null`.
public record PageLinkRecord(@Nullable String url, @Nullable String title) implements PageLink {

  public PageLinkRecord {
    url = Strings.firstNonBlank(url);
    title = Strings.firstNonBlank(title);
  }

  @Override
  public PageLink withTitle(@Nullable String value) {
    return new PageLinkRecord(url, value);
  }
}
