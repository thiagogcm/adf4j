package dev.nthings.adf4j.internal;

import dev.nthings.adf4j.options.AttachmentEntry;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// The only {@link AttachmentEntry}.
public record AttachmentEntryRecord(
    String fileId, @Nullable String title, @Nullable String mediaType, @Nullable String downloadUrl)
    implements AttachmentEntry {

  public AttachmentEntryRecord {
    Objects.requireNonNull(fileId, "fileId");
  }

  @Override
  public AttachmentEntry withTitle(@Nullable String value) {
    return new AttachmentEntryRecord(fileId, value, mediaType, downloadUrl);
  }

  @Override
  public AttachmentEntry withMediaType(@Nullable String value) {
    return new AttachmentEntryRecord(fileId, title, value, downloadUrl);
  }

  @Override
  public AttachmentEntry withDownloadUrl(@Nullable String value) {
    return new AttachmentEntryRecord(fileId, title, mediaType, value);
  }
}
