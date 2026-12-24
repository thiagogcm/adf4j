package dev.nthings.adf4j.markdown.testing;

import dev.nthings.adf4j.markdown.MarkdownResult;
import java.util.ArrayList;
import java.util.List;

/// The full conversion report as one block. An extra diagnostic or unresolved dependency fails the
/// test. Messages and details stay in the goldens; this pins codes, severities, impacts, and paths.
///
/// ```
/// <body>
/// == diagnostics
/// WARNING UNKNOWN_NODE_PLACEHOLDER PLACEHOLDER /content/0
/// WARNING PAGE_TREE_UNRESOLVED PLACEHOLDER /content/1
/// == unresolved
/// PAGE_TREE NO_ANSWER /content/1 id= fallback={{pagetree}}
/// ```
public final class Outcome {

  private Outcome() {}

  public static String of(MarkdownResult result) {
    var lines = new ArrayList<String>();
    lines.add(result.body());
    section(
        lines,
        "diagnostics",
        result.diagnostics().stream()
            .map(d -> (d.severity() + " " + d.code() + " " + d.impact() + " " + d.path()).strip())
            .toList());
    section(
        lines,
        "unresolved",
        result.unresolved().stream()
            .map(
                r ->
                    r.kind()
                        + " "
                        + r.reason()
                        + " "
                        + r.path()
                        + " id="
                        + r.id()
                        + " fallback="
                        + r.fallback())
            .toList());
    return String.join("\n", lines);
  }

  private static void section(List<String> lines, String name, List<String> entries) {
    if (entries.isEmpty()) {
      return;
    }
    lines.add("== " + name);
    lines.addAll(entries);
  }
}
