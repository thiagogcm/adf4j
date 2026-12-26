package dev.nthings.adf4j.ast;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/// The `doc` root: the top-level blocks of an ADF document, in order. `version` is the schema
/// version the source declared. It is carried through unchanged and does not gate parsing.
public record AdfDocument(int version, List<AdfBlock> content) implements AdfNode {

  // Nine digits always fit an int.
  private static final Pattern ARRAY_INDEX = Pattern.compile("0|[1-9][0-9]{0,8}");

  public AdfDocument {
    content = List.copyOf(content);
  }

  @Override
  public String type() {
    return "doc";
  }

  /// A copy with `blocks` appended. New nodes receive `localId`s as {@link Adf#doc(List)} does.
  public AdfDocument append(DocContent... blocks) {
    return append(List.of(blocks));
  }

  public AdfDocument append(List<? extends DocContent> blocks) {
    return appendBlocks(blocks);
  }

  /// A copy with the blocks of `other` appended, unknown ones included, to join documents such as
  /// the description and the comments of a Jira issue. A `localId` that `other` has is kept.
  public AdfDocument append(AdfDocument other) {
    return appendBlocks(other.content);
  }

  private AdfDocument appendBlocks(List<? extends AdfBlock> blocks) {
    var appended = new ArrayList<AdfBlock>(content.size() + blocks.size());
    appended.addAll(content);
    appended.addAll(blocks);
    return new AdfDocument(version, LocalIds.fill(appended, content));
  }

  /// A copy in which `mapper` answers for every node below the root, children before their parent.
  /// Return the node to keep it, another node to replace it, or `null` to remove it. The node that
  /// `mapper` receives already holds its new children, so a parent left empty can be removed too.
  ///
  /// A top-level block that changes receives missing `localId`s as {@link Adf#doc(List)} does.
  /// Throws `IllegalArgumentException` when a block replaces an inline, or the reverse.
  public AdfDocument rewrite(Function<? super AdfNode, ? extends @Nullable AdfNode> mapper) {
    Objects.requireNonNull(mapper, "mapper");
    var rewritten = (AdfDocument) rewriteBelow(this, mapper);
    return new AdfDocument(version, LocalIds.fill(rewritten.content(), content));
  }

  private static AdfNode rewriteBelow(
      AdfNode node, Function<? super AdfNode, ? extends @Nullable AdfNode> mapper) {
    return ChildNodes.map(node, child -> mapper.apply(rewriteBelow(child, mapper)));
  }

  /// The node at a JSON Pointer, such as a diagnostic's `path()`, or `null` when there is none.
  ///
  /// A pointer to something inside a node, such as an attribute or a mark, returns that node. So
  /// does a pointer into the raw JSON of an unknown node. The empty pointer is this document.
  /// Throws `IllegalArgumentException` when `pointer` is not a JSON Pointer.
  ///
  /// Positions count the nodes of this document. Where a `content` array of the source holds
  /// something other than a node (`UNPRESERVED_JSON`), the later nodes of that array are one
  /// position earlier here than in the source.
  public @Nullable AdfNode nodeAt(String pointer) {
    if (!pointer.isEmpty() && pointer.charAt(0) != '/') {
      throw new IllegalArgumentException("Not a JSON Pointer: " + pointer);
    }
    var tokens = pointer.split("/", -1);
    AdfNode node = this;
    for (var i = 1; i + 1 < tokens.length && tokens[i].equals("content"); i += 2) {
      if (node instanceof AdfUnknown) {
        return node;
      }
      var index = tokens[i + 1];
      if (!ARRAY_INDEX.matcher(index).matches()
          || Integer.parseInt(index) >= node.content().size()) {
        return null;
      }
      node = node.content().get(Integer.parseInt(index));
    }
    return node;
  }

  /// Always empty: ADF defines no attributes on the root.
  @Override
  public Attributes attrs() {
    return Attributes.empty();
  }
}
