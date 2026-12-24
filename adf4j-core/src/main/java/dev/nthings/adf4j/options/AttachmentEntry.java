package dev.nthings.adf4j.options;

import dev.nthings.adf4j.internal.AttachmentEntryRecord;
import org.jspecify.annotations.Nullable;

/// One file of a page's attachment inventory, supplied through {@link DocumentContext}. Start from
/// {@link #of} and add what you know:
///
/// ```java
/// AttachmentEntry.of("file-1").withTitle("guide.pdf").withDownloadUrl("files/guide.pdf")
/// ```
public sealed interface AttachmentEntry permits AttachmentEntryRecord {

  /// An entry for the file with this durable download id, which identifies it in the document.
  static AttachmentEntry of(String fileId) {
    return new AttachmentEntryRecord(fileId, null, null, null);
  }

  String fileId();

  /// The file name. Macros that name a file without its id match on it.
  @Nullable String title();

  /// The MIME type. Without it, the type comes from the document or the file extension.
  @Nullable String mediaType();

  /// The URL or path that links and images use unless a resolver answers.
  @Nullable String downloadUrl();

  AttachmentEntry withTitle(@Nullable String title);

  AttachmentEntry withMediaType(@Nullable String mediaType);

  AttachmentEntry withDownloadUrl(@Nullable String downloadUrl);
}
