package dev.nthings.adf4j.ast;

import java.util.List;

/// An {@link Extension} with a block body. The engine renders the macro's `content` blocks even
/// when a custom renderer handles the header. Identity and parameters match {@link Extension}. An
/// `ExtensionRenderer` here produces only the header line. Several bodies are a
/// {@link MultiBodiedExtension}.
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
