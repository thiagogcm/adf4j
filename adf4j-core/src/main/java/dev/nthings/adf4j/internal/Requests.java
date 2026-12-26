package dev.nthings.adf4j.internal;

import dev.nthings.adf4j.ast.AdfMedia;
import dev.nthings.adf4j.metadata.AttachmentReference;
import dev.nthings.adf4j.metadata.ExcerptIncludeReference;
import dev.nthings.adf4j.metadata.PageTreeReference;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.options.ExcerptRequest;
import dev.nthings.adf4j.options.FileRequest;
import dev.nthings.adf4j.options.PageIdRequest;
import dev.nthings.adf4j.options.PageLinkRequest;
import dev.nthings.adf4j.options.PageTreeRequest;
import org.jspecify.annotations.Nullable;

/// The only implementations of the resolver requests.
public final class Requests {

  private Requests() {}

  public record File(
      String fileId,
      @Nullable AdfMedia media,
      @Nullable AttachmentReference attachment,
      String path,
      DocumentContext document)
      implements FileRequest {}

  public record PageLink(
      String pageId, @Nullable String href, String path, DocumentContext document)
      implements PageLinkRequest {

    @Override
    public String fragment() {
      if (href == null || href.indexOf('#') < 0) {
        return "";
      }
      var fragment = href.substring(href.indexOf('#')).stripTrailing();
      // A bare "#" points nowhere.
      return fragment.length() == 1 ? "" : fragment;
    }
  }

  public record PageId(
      String spaceKey, String title, String href, String path, DocumentContext document)
      implements PageIdRequest {}

  public record PageTree(PageTreeReference reference, String path, DocumentContext document)
      implements PageTreeRequest {}

  public record Excerpt(ExcerptIncludeReference reference, String path, DocumentContext document)
      implements ExcerptRequest {}
}
