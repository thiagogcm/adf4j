package dev.nthings.adf4j.markdown;

import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.markdown.internal.ExtensionCall;
import dev.nthings.adf4j.options.DocumentContext;

/// What the converter offers an {@link ExtensionRenderer} for the extension it renders. Only the
/// library creates it, and it is valid only during that call.
public sealed interface ExtensionContext permits ExtensionCall {

  /// The extension's body as Markdown, rendered like the rest of the document, or an empty string
  /// when the extension has none. The body renders once however often it is asked for, and reports
  /// its diagnostics and unresolved resources when it does. A body never asked for reports none.
  String renderBody();

  /// Renders `document` as Markdown in place of the extension, for a macro that shows another
  /// page. `context` describes that page: its attachments name the files in it, and its title,
  /// which the output does not show, helps links within it. Its headings do not join the table of
  /// contents of the document being converted.
  ///
  /// The resolvers get the document being converted in their requests, because the output belongs
  /// to it. Diagnostics and unresolved resources are reported at the extension.
  ///
  /// Throws `IllegalStateException` when `document` is already being rendered around the
  /// extension, as with two pages that include each other, or is nested too deeply. Let it
  /// through, and the extension gets its built-in output.
  String renderDocument(AdfDocument document, DocumentContext context);

  /// Escapes plain text, such as a macro parameter, so that none of it reads as Markdown or HTML.
  String escape(String text);

  /// JSON Pointer to the extension.
  String path();

  /// The document being converted, as passed to the converter.
  DocumentContext document();
}
