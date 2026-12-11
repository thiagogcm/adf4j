package dev.nthings.adf4j.ast;

/// A mark `type` the parser does not recognize. The node keeps the original `type` and the full
/// `rawJson`. The renderer leaves the marked text unformatted by default. A complete match on
/// {@link AdfMark} includes this mark.
public record UnknownMark(String type, String rawJson) implements AdfMark, AdfUnknown {

  /// Always empty; attributes are inside `rawJson`.
  @Override
  public Attributes attrs() {
    return Attributes.empty();
  }
}
