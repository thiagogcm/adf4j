package dev.nthings.adf4j.ast;

import java.util.List;

/// Inline form of {@link Extension}, with the same identity and parameters.
/// Custom rendering uses the same `ExtensionRenderer` hook.
public record InlineExtension(Attributes attrs, List<AdfMark> marks)
    implements AdfInline, AdfExtension, InlineContent {

  public InlineExtension {
    marks = List.copyOf(marks);
  }

  @Override
  public String type() {
    return "inlineExtension";
  }
}
