package dev.nthings.adf4j.metadata;

import dev.nthings.adf4j.internal.OrderedMaps;
import dev.nthings.adf4j.internal.Strings;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;

/// A `pagetree` or `children` macro occurrence: a metadata fact that the document depends on the
/// page hierarchy, and what a `PageTreeResolver` expands.
///
/// The typed accessors read `parameters`, which keeps the raw values.
public record PageTreeReference(PageTreeMacro macro, Map<String, String> parameters) {

  public PageTreeReference {
    parameters = parameters == null ? Map.of() : OrderedMaps.copy(parameters);
  }

  /// The page whose descendants the macro lists. It is a title, which can start with the key of its
  /// space, as in `DOCS:Home`, or one of these keywords:
  ///
  /// - `@self` is the current page, and what `children` lists by default.
  /// - `@parent` is the parent of the current page.
  /// - `@home` is the home page of the space, and what `pagetree` lists by default.
  /// - `@none` is no page: the list starts with the pages that have no parent. `children` writes it
  ///   as `/`.
  public String root() {
    var root =
        Strings.trimToNull(
            parameters.get(
                switch (macro) {
                  case PAGETREE -> "root";
                  case CHILDREN -> "page";
                }));
    if (root == null) {
      return switch (macro) {
        case PAGETREE -> "@home";
        case CHILDREN -> "@self";
      };
    }
    if (macro == PageTreeMacro.CHILDREN && root.equals("/")) {
      return "@none";
    }
    return root.startsWith("@") ? root.toLowerCase(Locale.ROOT) : root;
  }

  /// How many levels below the root the macro lists. Empty means all of them.
  ///
  /// `pagetree` lists all. `children` lists one, unless its `depth` parameter asks for more or its
  /// `all` parameter is `true`, which asks for every level. A macro can also carry `allChildren`,
  /// which Confluence ignores, and so does this method.
  public OptionalInt depth() {
    if (macro == PageTreeMacro.PAGETREE
        || "true".equalsIgnoreCase(Strings.trimToNull(parameters.get("all")))) {
      return OptionalInt.empty();
    }
    return OptionalInt.of(Math.max(1, Strings.parseInt(parameters.get("depth"), 1)));
  }
}
