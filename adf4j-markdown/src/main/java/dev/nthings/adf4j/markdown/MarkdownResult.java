package dev.nthings.adf4j.markdown;

import dev.nthings.adf4j.markdown.internal.MarkdownOutput;
import dev.nthings.adf4j.result.ConversionResult;

/// Conversion outcome. A failed result has an empty body. Only the library creates it.
public sealed interface MarkdownResult extends ConversionResult permits MarkdownOutput {}
