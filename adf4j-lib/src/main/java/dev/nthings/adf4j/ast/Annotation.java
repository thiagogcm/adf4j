package dev.nthings.adf4j.ast;

/// An inline-comment (`annotation`) mark. It has no visible formatting. Output drops the mark and
/// keeps the text.
public record Annotation(Attributes attrs) implements TextMark, MediaMark {

  @Override
  public String type() {
    return "annotation";
  }
}
