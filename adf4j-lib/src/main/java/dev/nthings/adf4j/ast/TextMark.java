package dev.nthings.adf4j.ast;

/// Marks the ADF schema allows on {@link Text}. The schema limits `code` to `link` and
/// `annotation`; this type does not enforce that limit.
public sealed interface TextMark extends AdfMark
    permits Annotation,
        BackgroundColor,
        Code,
        Em,
        Link,
        Strike,
        Strong,
        SubSup,
        TextColor,
        Underline {}
