package dev.nthings.adf4j.ast;

import org.jspecify.annotations.Nullable;

/// Hyperlink mark that wraps its text in a Markdown link. A `null` or blank `href` leaves the text
/// unlinked. `attrs` holds metadata used to resolve `href`, such as an internal page reference.
public record Link(Attributes attrs) implements TextMark, MediaMark {

  @Override
  public String type() {
    return "link";
  }

  public @Nullable String href() {
    return attrs.text("href");
  }

  public @Nullable String title() {
    return attrs.text("title");
  }
}
