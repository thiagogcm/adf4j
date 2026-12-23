package dev.nthings.adf4j.ast;

/// An inline `type` the parser does not recognize. The node keeps the original `type` and the full
/// `rawJson`. An `UnknownNodePolicy` controls emission. A complete match on {@link AdfInline}
/// includes this node.
public record UnknownInline(String type, String rawJson) implements AdfInline, AdfUnknown {

  /// Always empty; attributes are inside `rawJson`.
  @Override
  public Attributes attrs() {
    return Attributes.empty();
  }
}
