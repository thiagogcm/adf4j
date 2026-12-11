package dev.nthings.adf4j.ast;

/// Indentation mark. `level` defaults to `0` and clamps to 0..6 on render.
/// Each level is four leading spaces.
public record Indentation(Attributes attrs) implements ParagraphMark, HeadingMark {

  @Override
  public String type() {
    return "indentation";
  }

  public int level() {
    return attrs.integer("level", 0);
  }
}
