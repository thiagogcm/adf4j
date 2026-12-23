package dev.nthings.adf4j.metadata;

import org.jspecify.annotations.Nullable;

/// An attachment the document embeds or links.
///
/// `fileId` is the durable download ID. `title` is the file name when known. `mediaType` is set
/// explicitly or inferred from the extension, and is null when unknown. `downloadUrl` is the real
/// URL or path, and is null when unknown. A non-null `downloadUrl` is the default link destination
/// and needs no resolver. Inventory entries from `ConversionOptions.withAttachments` are keyed by
/// `fileId`; `title` is optional.
public record AttachmentReference(
    String fileId,
    @Nullable String title,
    @Nullable String mediaType,
    @Nullable String downloadUrl) {

  public AttachmentReference(String fileId, @Nullable String title, @Nullable String mediaType) {
    this(fileId, title, mediaType, null);
  }
}
