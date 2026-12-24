package dev.nthings.adf4j.ast;

import dev.nthings.adf4j.internal.parser.UnknownNodes;

/// A mark `type` the parser does not recognize. The renderer leaves the marked text unformatted. A
/// complete match on {@link AdfMark} includes this mark.
public sealed interface UnknownMark extends AdfMark, AdfUnknown permits UnknownNodes.Mark {

  /// Reads the JSON object of one mark, such as `{"type": "future", "attrs": {}}`. Throws
  /// `IllegalArgumentException` when `rawJson` is not an object with a `type`, or when the type is
  /// one that the parser reads as another mark.
  static UnknownMark of(String rawJson) {
    return UnknownNodes.mark(rawJson);
  }
}
