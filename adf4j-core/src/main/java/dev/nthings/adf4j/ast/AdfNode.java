package dev.nthings.adf4j.ast;

import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/// Root of the ADF AST: a document, block, or inline. {@link AdfCard}, {@link AdfExtension}, and
/// {@link AdfMedia} are views across blocks and inlines that share accessors. The sealed
/// hierarchies grow with ADF, so a consumer `switch` keeps a `default`, or handles the `Unknown*`
/// variants, and does not rely on exhaustiveness.
///
/// Each node mirrors its JSON object: `type`, the complete `attrs`, `content` in source order, and
/// `marks`. A typed accessor such as {@link Heading#level()} is a lenient view of `attrs`, so
/// reading never changes what a document writes back. See {@code AdfJson}.
public sealed interface AdfNode
    permits AdfDocument, AdfBlock, AdfInline, AdfCard, AdfExtension, AdfMedia {

  /// The ADF `type` this node reads from and writes to.
  String type();

  Attributes attrs();

  /// The id that an editor gives this node, unique in its document. It never identifies a file.
  default @Nullable String localId() {
    return attrs().text("localId");
  }

  /// Children in source order, including any the schema would not allow. Empty for a leaf.
  default List<? extends AdfNode> content() {
    return List.of();
  }

  /// This node and every node below it, in document order. The content of an unknown node stays in
  /// its raw JSON, so it is not visited.
  default Stream<AdfNode> walk() {
    return Stream.concat(Stream.of(this), content().stream().flatMap(AdfNode::walk));
  }

  /// Marks, in source order.
  default List<AdfMark> marks() {
    return List.of();
  }
}
