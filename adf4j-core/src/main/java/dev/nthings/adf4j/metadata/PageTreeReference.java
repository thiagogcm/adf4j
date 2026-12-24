package dev.nthings.adf4j.metadata;

import dev.nthings.adf4j.internal.OrderedMaps;
import dev.nthings.adf4j.internal.Strings;
import java.util.Map;
import java.util.OptionalInt;
import org.jspecify.annotations.Nullable;

/// A `pagetree` or `children` macro occurrence: a metadata fact that the document depends on the
/// page hierarchy, and what a `PageTreeResolver` expands.
///
/// The typed accessors read `parameters`, which keeps the raw values.
public record PageTreeReference(PageTreeMacro macro, Map<String, String> parameters) {

  public PageTreeReference {
    parameters = parameters == null ? Map.of() : OrderedMaps.copy(parameters);
  }

  /// The root page: the trimmed `root` parameter of `pagetree`, or `page` of `children`. `null`
  /// when absent, blank, or an `@keyword` such as `@self` (the current page).
  public @Nullable String root() {
    var name =
        switch (macro) {
          case PAGETREE -> "root";
          case CHILDREN -> "page";
        };
    var root = Strings.trimToNull(parameters.get(name));
    return root == null || root.startsWith("@") ? null : root;
  }

  /// The `depth` parameter as a positive count. Empty when absent, blank, non-numeric, or not
  /// positive.
  public OptionalInt depth() {
    var depth = Strings.parseInt(parameters.get("depth"), 0);
    return depth > 0 ? OptionalInt.of(depth) : OptionalInt.empty();
  }

  /// Whether the `all` parameter is `true`, any case: every descendant, not only the children.
  /// Confluence ignores the `allChildren` that older macros also carry.
  public boolean all() {
    return "true".equalsIgnoreCase(Strings.trimToNull(parameters.get("all")));
  }
}
