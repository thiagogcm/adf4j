package dev.nthings.adf4j.ast;

/// A `fragment` mark grouping nodes into a named, reusable section. It has no visible formatting.
/// Output drops the mark and keeps the content.
public record Fragment(Attributes attrs) implements AdfMark {

  @Override
  public String type() {
    return "fragment";
  }
}
