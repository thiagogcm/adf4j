package dev.nthings.adf4j.metadata;

import dev.nthings.adf4j.internal.AttachmentReferenceRecord;
import org.jspecify.annotations.Nullable;

/// A file that the document embeds or links. Only the library creates it, from the document and
/// the matching {@link dev.nthings.adf4j.options.AttachmentEntry}.
public sealed interface AttachmentReference permits AttachmentReferenceRecord {

  /// The durable download id.
  String fileId();

  /// The file name, or `null` when unknown.
  @Nullable String title();

  /// The stated media type, or one inferred from the file extension. `null` when unknown.
  @Nullable String mediaType();

  /// The inventory's URL or path, or `null` when unknown. It is the link destination unless a
  /// resolver answers.
  @Nullable String downloadUrl();
}
