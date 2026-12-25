package dev.nthings.adf4j.internal;

import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.DocumentContext;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// The only {@link DocumentContext}.
public record DocumentContextRecord(
    @Nullable String id, @Nullable String title, @Nullable List<AttachmentEntry> attachments)
    implements DocumentContext {

  public static final DocumentContext EMPTY = new DocumentContextRecord(null, null, null);

  public DocumentContextRecord {
    attachments = attachments == null ? null : List.copyOf(attachments);
  }

  @Override
  public DocumentContext withId(@Nullable String value) {
    return new DocumentContextRecord(value, title, attachments);
  }

  @Override
  public DocumentContext withTitle(@Nullable String value) {
    return new DocumentContextRecord(id, value, attachments);
  }

  @Override
  public DocumentContext withAttachments(@Nullable List<AttachmentEntry> value) {
    return new DocumentContextRecord(id, title, value);
  }
}
