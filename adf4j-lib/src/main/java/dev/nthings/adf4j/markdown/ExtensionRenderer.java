package dev.nthings.adf4j.markdown;

import dev.nthings.adf4j.ast.AdfExtension;

/// Custom Markdown for an extension.
///
/// {@link ExtensionOutput.Mode#REPLACE} owns the whole node. {@link ExtensionOutput.Mode#HEADER}
/// keeps its body. {@link ExtensionOutput.Mode#DEFER} tries the next renderer, then the built-in
/// output. A thrown exception yields `CALLBACK_FAILED`.
@FunctionalInterface
public interface ExtensionRenderer {
  ExtensionOutput render(AdfExtension extension);
}
