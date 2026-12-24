package dev.nthings.adf4j.ast;

import dev.nthings.adf4j.internal.parser.UnknownNodes;

/// An inline `type` the parser does not recognize. An `UnknownNodePolicy` controls emission. A
/// complete match on {@link AdfInline} includes this node.
public sealed interface UnknownInline extends AdfInline, AdfUnknown permits UnknownNodes.Inline {

  /// Reads the JSON object of one inline, such as `{"type": "future", "attrs": {}}`. Throws
  /// `IllegalArgumentException` when `rawJson` is not an object with a `type`, or when the type is
  /// one that the parser reads as another inline.
  static UnknownInline of(String rawJson) {
    return UnknownNodes.inline(rawJson);
  }
}
