package dev.nthings.adf4j.markdown;

import dev.nthings.adf4j.ast.AdfExtension;
import org.jspecify.annotations.Nullable;

/// Renders an extension as Markdown.
///
/// The answer replaces the whole extension, body included, and is inserted verbatim. An empty
/// string suppresses the extension. Null declines: the next renderer is asked, then the built-in
/// output is used. A thrown exception declines too, and emits a diagnostic.
///
/// ```java
/// (extension, context) ->
///     "report".equals(extension.extensionKey())
///         ? "**Report**\n\n" + context.renderBody()
///         : null
/// ```
@FunctionalInterface
public interface ExtensionRenderer {
  @Nullable String render(AdfExtension extension, ExtensionContext context);
}
