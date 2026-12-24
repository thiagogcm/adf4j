package dev.nthings.adf4j.internal;

import dev.nthings.adf4j.ast.AdfMedia;
import dev.nthings.adf4j.metadata.AttachmentReference;
import dev.nthings.adf4j.metadata.ExcerptIncludeReference;
import dev.nthings.adf4j.metadata.PageTreeReference;
import dev.nthings.adf4j.result.UnresolvedResource;
import org.jspecify.annotations.Nullable;

/// The only implementations of the {@link UnresolvedResource} kinds.
public final class Unresolved {

  private Unresolved() {}

  public record Media(AdfMedia media, String path, Reason reason, String fallback)
      implements UnresolvedResource.Media {}

  public record Attachment(
      AttachmentReference reference, String path, Reason reason, String fallback)
      implements UnresolvedResource.Attachment {}

  public record UnlistedAttachment(
      @Nullable String name, String path, Reason reason, String fallback)
      implements UnresolvedResource.UnlistedAttachment {}

  public record AttachmentInventory(String path, Reason reason, String fallback)
      implements UnresolvedResource.AttachmentInventory {}

  public record Page(String pageId, String path, Reason reason, String fallback)
      implements UnresolvedResource.Page {}

  public record PageTree(PageTreeReference reference, String path, Reason reason, String fallback)
      implements UnresolvedResource.PageTree {}

  public record Excerpt(
      ExcerptIncludeReference reference, String path, Reason reason, String fallback)
      implements UnresolvedResource.Excerpt {}
}
