package dev.nthings.adf4j.ast;

/// A node or mark whose `type` the parser does not recognize: {@link UnknownBlock},
/// {@link UnknownInline}, or {@link UnknownMark}. The original JSON is kept, so parsing and writing
/// lose nothing. Only the library implements it, so `type` and `attrs` always match `rawJson`.
public sealed interface AdfUnknown permits UnknownBlock, UnknownInline, UnknownMark {

  String type();

  Attributes attrs();

  /// The complete JSON object on one line, with any `content` and `marks`.
  String rawJson();
}
