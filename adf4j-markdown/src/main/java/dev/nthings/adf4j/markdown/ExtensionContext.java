package dev.nthings.adf4j.markdown;

import dev.nthings.adf4j.markdown.internal.ExtensionCall;
import dev.nthings.adf4j.options.DocumentContext;

/// What the converter offers an {@link ExtensionRenderer} for the extension it renders. Only the
/// library creates it, and it is valid only during that call.
public sealed interface ExtensionContext permits ExtensionCall {

  /// The extension's body as Markdown, rendered like the rest of the document, or an empty string
  /// when the extension has none. The body renders once however often it is asked for, and reports
  /// its diagnostics and unresolved resources when it does. A body never asked for reports none.
  String renderBody();

  /// Escapes plain text, such as a macro parameter, so that none of it reads as Markdown or HTML.
  String escape(String text);

  /// JSON Pointer to the extension.
  String path();

  /// The document being converted, as passed to the converter.
  DocumentContext document();
}
