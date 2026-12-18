package dev.nthings.adf4j.ast;

import java.util.List;

/// Children of the kind the schema expects. Accessors hide off-schema children here without
/// removing them from `content`.
final class ChildNodes {

  private ChildNodes() {}

  // `content` is immutable, so the all-matching case shares that list.
  @SuppressWarnings("unchecked")
  static <T> List<T> ofType(List<? extends AdfNode> content, Class<T> type) {
    for (var child : content) {
      if (!type.isInstance(child)) {
        return content.stream().filter(type::isInstance).map(type::cast).toList();
      }
    }
    return (List<T>) content;
  }
}
