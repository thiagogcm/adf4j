package dev.nthings.adf4j.markdown;

import dev.nthings.adf4j.metadata.ExcerptIncludeReference;
import org.jspecify.annotations.Nullable;

/// Expands a Confluence `excerpt-include` macro into Markdown. The ADF holds only the reference,
/// so the caller supplies the content, for example from the source page's
/// `ContentMetadata.excerpts()`.
///
/// The string is emitted verbatim and unescaped. The caller escapes untrusted content. An empty
/// string suppresses the macro. `null` declines. A thrown exception declines and emits
/// `CALLBACK_FAILED`. Both cases fall back to a placeholder and record the reference in
/// `MarkdownResult.unresolved()`.
@FunctionalInterface
public interface ExcerptResolver {
  @Nullable String resolve(ExcerptIncludeReference reference);
}
