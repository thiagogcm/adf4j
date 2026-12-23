package dev.nthings.adf4j.ast;

/// A node or mark whose `type` the parser does not recognize: {@link UnknownBlock},
/// {@link UnknownInline}, or {@link UnknownMark}. The original JSON is kept, so parsing and writing
/// lose nothing.
public sealed interface AdfUnknown permits UnknownBlock, UnknownInline, UnknownMark {

  String type();

  String rawJson();
}
