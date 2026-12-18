package dev.nthings.adf4j.ast;

/// A block `type` the parser does not recognize. The node keeps the original `type` and the full
/// `rawJson`, so newer nodes survive parsing. An `UnknownNodePolicy` controls emission. A complete
/// match on {@link AdfBlock} includes this node.
public record UnknownBlock(String type, String rawJson) implements AdfBlock, AdfUnknown {

  /// Always empty; attributes are inside `rawJson`.
  @Override
  public Attributes attrs() {
    return Attributes.empty();
  }
}
