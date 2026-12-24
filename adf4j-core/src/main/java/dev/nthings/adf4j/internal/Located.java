package dev.nthings.adf4j.internal;

import dev.nthings.adf4j.ast.AdfNode;
import java.util.ArrayList;
import java.util.List;

/// A node and its source JSON Pointer. Pointers follow position, not identity: a node in two
/// places gets two pointers.
public record Located<T extends AdfNode>(T node, String path) {

  /// The `type` children of `parent` (at `path`), each with its `/content/<index>` pointer. The
  /// index is into `content`, not into a filtered typed view.
  public static <T extends AdfNode> List<Located<T>> children(
      AdfNode parent, String path, Class<T> type) {
    var content = parent.content();
    var children = new ArrayList<Located<T>>(content.size());
    for (var i = 0; i < content.size(); i++) {
      if (type.isInstance(content.get(i))) {
        children.add(new Located<>(type.cast(content.get(i)), child(path, i)));
      }
    }
    return children;
  }

  public static String child(String path, int index) {
    return path + "/content/" + index;
  }

  public static String mark(String path, int index) {
    return path + "/marks/" + index;
  }
}
