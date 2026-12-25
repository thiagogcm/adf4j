package dev.nthings.adf4j.ast;

import java.util.List;

/// A hint that only the Confluence editor shows, such as "Add a date". It does not render.
public record Placeholder(Attributes attrs, List<AdfMark> marks)
    implements AdfInline, CaptionContent, InlineContent {

  public Placeholder {
    marks = List.copyOf(marks);
  }

  @Override
  public String type() {
    return "placeholder";
  }

  public String text() {
    return attrs.text("text", "");
  }
}
