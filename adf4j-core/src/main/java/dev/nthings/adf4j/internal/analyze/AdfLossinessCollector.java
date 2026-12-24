package dev.nthings.adf4j.internal.analyze;

import dev.nthings.adf4j.ast.AdfBlock;
import dev.nthings.adf4j.ast.AdfInline;
import dev.nthings.adf4j.ast.AdfNode;
import dev.nthings.adf4j.ast.AdfUnknown;
import dev.nthings.adf4j.ast.Heading;
import dev.nthings.adf4j.ast.Media;
import dev.nthings.adf4j.ast.MediaInline;
import dev.nthings.adf4j.ast.MediaSingle;
import dev.nthings.adf4j.ast.Paragraph;
import dev.nthings.adf4j.ast.Text;
import dev.nthings.adf4j.ast.UnknownMark;
import dev.nthings.adf4j.internal.DiagnosticRecord;
import dev.nthings.adf4j.internal.Located;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.Diagnostic.Code;
import dev.nthings.adf4j.result.Diagnostic.Impact;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/// Reports unmodelled nodes and marks. Unknown nodes follow the active {@link UnknownNodePolicy};
/// unknown marks are always dropped. One instance per document. Rendering reports the same
/// diagnostics through {@link #unknownNode} and {@link #unknownMark}.
public final class AdfLossinessCollector implements NodeVisitor {

  private final UnknownNodePolicy policy;
  private final List<Diagnostic> diagnostics = new ArrayList<>();

  AdfLossinessCollector(UnknownNodePolicy policy) {
    this.policy = Objects.requireNonNull(policy, "policy");
  }

  /// Whether rendering reads `node`'s marks; marks on other nodes are ignored by design.
  public static boolean rendersMarks(AdfNode node) {
    return switch (node) {
      case Paragraph _, Heading _, MediaSingle _, Media _, Text _, MediaInline _ -> true;
      default -> false;
    };
  }

  /// The outcome of the unknown node at `path` under `policy`; an error for
  /// {@link UnknownNodePolicy#FAIL}.
  public static Diagnostic unknownNode(AdfUnknown node, String path, UnknownNodePolicy policy) {
    var code =
        switch (policy) {
          case PLACEHOLDER -> Code.UNKNOWN_NODE_PLACEHOLDER;
          case SKIP -> Code.UNKNOWN_NODE_SKIPPED;
          case PRESERVE_RAW -> Code.UNKNOWN_NODE_PRESERVED;
          case FAIL -> Code.UNKNOWN_NODE_REJECTED;
        };
    var outcome =
        switch (policy) {
          case PLACEHOLDER -> "rendered as a placeholder.";
          case SKIP -> "dropped from the output.";
          case PRESERVE_RAW -> "preserved as raw JSON.";
          case FAIL -> "rejected.";
        };
    var impact =
        switch (policy) {
          case PLACEHOLDER -> Impact.PLACEHOLDER;
          case SKIP -> Impact.CONTENT_DROPPED;
          case PRESERVE_RAW, FAIL -> Impact.NONE;
        };
    return unknown("node", node, code, path, outcome).withImpact(impact);
  }

  /// The unknown mark at `path`, which every policy drops.
  public static Diagnostic unknownMark(UnknownMark mark, String path) {
    return unknown("mark", mark, Code.UNKNOWN_MARK_DROPPED, path, "dropped from the output.")
        .withImpact(Impact.CONTENT_DROPPED);
  }

  private static DiagnosticRecord unknown(
      String what, AdfUnknown unknown, Code code, String path, String outcome) {
    var type = unknown.type();
    var subject = type.isBlank() ? "Untyped " + what : "Unknown " + what + " '" + type + "'";
    return DiagnosticRecord.of(code, path, subject + " " + outcome).withDetail("type", type);
  }

  @Override
  public void visitBlock(AdfBlock block, String path) {
    visit(block, path);
  }

  @Override
  public void visitInline(AdfInline inline, String path) {
    visit(inline, path);
  }

  private void visit(AdfNode node, String path) {
    if (node instanceof AdfUnknown unknown) {
      // FAIL aborts a conversion; there is no loss to project.
      if (policy != UnknownNodePolicy.FAIL) {
        diagnostics.add(unknownNode(unknown, path, policy));
      }
    } else if (rendersMarks(node)) {
      for (var i = 0; i < node.marks().size(); i++) {
        if (node.marks().get(i) instanceof UnknownMark mark) {
          diagnostics.add(unknownMark(mark, Located.mark(path, i)));
        }
      }
    }
  }

  /// Diagnostics in document order. Unknown nodes are an upper bound: they include nodes inside
  /// subtrees the renderer drops by design.
  List<Diagnostic> build() {
    return List.copyOf(diagnostics);
  }
}
