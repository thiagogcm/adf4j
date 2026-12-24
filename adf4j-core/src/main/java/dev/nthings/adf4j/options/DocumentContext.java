package dev.nthings.adf4j.options;

import java.util.List;
import org.jspecify.annotations.Nullable;

/// Per-document data. A null attachment inventory is unknown; an empty inventory is authoritative.
public record DocumentContext(@Nullable List<AttachmentEntry> attachments, @Nullable String title) {
  public DocumentContext {
    attachments = attachments == null ? null : List.copyOf(attachments);
  }

  public static DocumentContext defaults() {
    return new DocumentContext(null, null);
  }
}
