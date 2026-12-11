package dev.nthings.adf4j.ast;

/// A `code` mark. It renders as a backtick span and supersedes other formatting marks on the same
/// text. That text is taken literally.
public record Code(Attributes attrs) implements TextMark {

  @Override
  public String type() {
    return "code";
  }
}
