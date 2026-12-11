package dev.nthings.adf4j.options;

import dev.nthings.adf4j.metadata.AttachmentReference;
import org.jspecify.annotations.Nullable;

/// Resolves an attachment macro's {@link AttachmentReference} to a URL or path.
///
/// Null, blank, or a thrown exception falls back to the synthetic `attachment:<fileId>`
/// destination. A thrown exception emits a diagnostic.
@FunctionalInterface
public interface AttachmentResolver {
  @Nullable String resolve(AttachmentReference reference);
}
