package dev.nthings.adf4j.ast;

import dev.nthings.adf4j.internal.parser.UnknownNodes;

/// A block `type` the parser does not recognize. An `UnknownNodePolicy` controls emission. A
/// complete match on {@link AdfBlock} includes this node.
public sealed interface UnknownBlock extends AdfBlock, AdfUnknown permits UnknownNodes.Block {

  /// Reads the JSON object of one block, such as `{"type": "future", "attrs": {}}`. Throws
  /// `IllegalArgumentException` when `rawJson` is not an object with a `type`, or when the type is
  /// one that the parser reads as another block.
  static UnknownBlock of(String rawJson) {
    return UnknownNodes.block(rawJson);
  }
}
