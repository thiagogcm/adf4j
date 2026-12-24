package dev.nthings.adf4j.ast;

import java.util.List;

/// An {@link Extension} with a block body. Identity and parameters match {@link Extension}. The
/// body renders below the macro unless an `ExtensionRenderer` takes the whole node over. Several
/// bodies are a {@link MultiBodiedExtension}.
public record BodiedExtension(Attributes attrs, List<AdfBlock> content, List<AdfMark> marks)
    implements AdfBlock, AdfExtension, DocContent, LayoutColumnContent {

  public BodiedExtension {
    content = List.copyOf(content);
    marks = List.copyOf(marks);
  }

  @Override
  public String type() {
    return "bodiedExtension";
  }
}
