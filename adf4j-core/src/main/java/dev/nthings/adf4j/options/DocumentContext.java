package dev.nthings.adf4j.options;

import dev.nthings.adf4j.internal.DocumentContextRecord;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// What the caller knows about one document that its ADF does not say. Pass it with the document
/// to each conversion or analysis:
///
/// ```java
/// converter.convert(json, DocumentContext.of("Release notes", attachments))
/// ```
public sealed interface DocumentContext permits DocumentContextRecord {

  /// A context with no title and an unknown attachment inventory.
  static DocumentContext empty() {
    return DocumentContextRecord.EMPTY;
  }

  static DocumentContext of(@Nullable String title, @Nullable List<AttachmentEntry> attachments) {
    return new DocumentContextRecord(title, attachments);
  }

  /// The document title as plain text. Rendering puts it above the content.
  @Nullable String title();

  /// The files of the page. Null means unknown, while an empty list says the page has none.
  @Nullable List<AttachmentEntry> attachments();

  DocumentContext withTitle(@Nullable String title);

  DocumentContext withAttachments(@Nullable List<AttachmentEntry> attachments);
}
