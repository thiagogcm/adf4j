package dev.nthings.adf4j.internal;

import dev.nthings.adf4j.metadata.AttachmentReference;
import dev.nthings.adf4j.options.AttachmentEntry;
import org.jspecify.annotations.Nullable;

/// The only {@link AttachmentReference}.
public record AttachmentReferenceRecord(
    String fileId, @Nullable String title, @Nullable String mediaType, @Nullable String downloadUrl)
    implements AttachmentReference {

  /// A reference to a file as the inventory describes it.
  public static AttachmentReferenceRecord of(AttachmentEntry entry) {
    return new AttachmentReferenceRecord(
        entry.fileId(), entry.title(), entry.mediaType(), entry.downloadUrl());
  }
}
