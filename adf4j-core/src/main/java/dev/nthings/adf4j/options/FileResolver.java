package dev.nthings.adf4j.options;

import org.jspecify.annotations.Nullable;

/// Resolves the file behind a media node or an attachment macro to a URL or path.
///
/// Null, blank, or a thrown exception falls back to the inventory's download URL, then to a
/// synthetic `media:` or `attachment:` destination. A thrown exception emits a diagnostic. A media
/// node that has its own URL, or no file id, is never asked for.
@FunctionalInterface
public interface FileResolver {
  @Nullable String resolve(FileRequest request);
}
