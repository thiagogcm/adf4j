package dev.nthings.adf4j.options;

import dev.nthings.adf4j.ast.AdfMedia;
import dev.nthings.adf4j.internal.Requests;
import dev.nthings.adf4j.metadata.AttachmentReference;
import org.jspecify.annotations.Nullable;

/// A file that the output needs a destination for. Only the library creates it.
public sealed interface FileRequest permits Requests.File {

  /// The durable download id, spelled as in `ContentMetadata.referencedFileIds()`.
  String fileId();

  /// The media node that embeds the file, or `null` when a macro such as `viewpdf` links to it.
  @Nullable AdfMedia media();

  /// What the macro and the attachment inventory say about the file, such as its name. `null` for
  /// a media node whose file is not in the inventory.
  @Nullable AttachmentReference attachment();

  /// JSON Pointer to the node that needs the file.
  String path();

  /// The document being converted, as passed to the converter.
  DocumentContext document();
}
