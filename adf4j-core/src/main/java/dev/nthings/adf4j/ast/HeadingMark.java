package dev.nthings.adf4j.ast;

/// Marks the ADF schema allows on a {@link Heading}. Which marks apply depends on the heading's
/// position. Alignment and indentation exclude each other; this type does not enforce that.
public sealed interface HeadingMark extends AdfMark permits Alignment, Indentation {}
