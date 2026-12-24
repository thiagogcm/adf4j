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
    return of(entry, null);
  }

  /// A reference to a file as the inventory describes it. `name` is what the document calls it,
  /// for an entry without a title.
  static AttachmentReferenceRecord of(AttachmentEntry entry, @Nullable String name) {
    var title = Strings.firstNonBlank(entry.title(), name);
    return new AttachmentReferenceRecord(
        entry.fileId(),
        title,
        Strings.firstNonBlank(entry.mediaType(), AttachmentReferences.inferMediaType(title)),
        entry.downloadUrl());
  }
}
