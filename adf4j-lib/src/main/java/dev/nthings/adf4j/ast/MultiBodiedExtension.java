package dev.nthings.adf4j.ast;

import java.util.List;

/// Extension whose body is one {@link ExtensionFrame} per body region, such as a tab. Identity and
/// parameters match {@link Extension}.
public record MultiBodiedExtension(Attributes attrs, List<AdfBlock> content, List<AdfMark> marks)
    implements AdfBlock, AdfExtension {

  public MultiBodiedExtension {
    content = List.copyOf(content);
    marks = List.copyOf(marks);
  }

  @Override
  public String type() {
    return "multiBodiedExtension";
  }
}
