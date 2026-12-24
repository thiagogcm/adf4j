package dev.nthings.adf4j.internal.render;

import dev.nthings.adf4j.ast.AdfExtension;
import dev.nthings.adf4j.ast.AdfMark;
import dev.nthings.adf4j.ast.AdfNode;
import dev.nthings.adf4j.ast.AdfUnknown;
import dev.nthings.adf4j.ast.UnknownMark;
import dev.nthings.adf4j.internal.AdfText;
import dev.nthings.adf4j.internal.DiagnosticRecord;
import dev.nthings.adf4j.internal.Located;
import dev.nthings.adf4j.internal.Strings;
import dev.nthings.adf4j.internal.analyze.AdfLossinessCollector;
import dev.nthings.adf4j.internal.resource.CallbackTracker;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.Diagnostic.Code;
import dev.nthings.adf4j.result.Diagnostic.Impact;
import dev.nthings.adf4j.result.UnresolvedResource;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/// Renderer-neutral per-render event sink: one diagnostic per occurrence, in rendering order, and
/// the unresolved dependencies among them.
public final class RenderEvents {
  private final List<Diagnostic> diagnostics = new ArrayList<>();
  private final List<UnresolvedResource> unresolved = new ArrayList<>();
  private final CallbackTracker callbacks = new CallbackTracker(diagnostics::add);

  /// Records the marks of the node at `path` that the output loses: unknown marks, and visual
  /// marks the backend's `omitsVisualMark` drops. Called once per rendered node, before its
  /// content renders; nodes whose marks rendering ignores record nothing.
  public void observeMarks(AdfNode node, String path, Predicate<AdfMark> omitsVisualMark) {
    if (!AdfLossinessCollector.rendersMarks(node)) {
      return;
    }
    for (var i = 0; i < node.marks().size(); i++) {
      var mark = node.marks().get(i);
      if (mark instanceof UnknownMark unknown) {
        diagnostics.add(AdfLossinessCollector.unknownMark(unknown, Located.mark(path, i)));
      } else if (omitsVisualMark.test(mark)) {
        diagnostics.add(
            DiagnosticRecord.of(
                    Code.VISUAL_MARK_OMITTED,
                    Located.mark(path, i),
                    "Visual mark '" + mark.type() + "' omitted from the output.")
                .withImpact(Impact.STYLE_OMITTED)
                .withDetail("type", mark.type()));
      }
    }
  }

  /// Records an unknown node the active policy rendered.
  public void unknownNode(AdfUnknown node, String path, UnknownNodePolicy policy) {
    diagnostics.add(AdfLossinessCollector.unknownNode(node, path, policy));
  }

  /// Records an extension rendered as a placeholder.
  public void unsupportedExtension(AdfExtension node, String path) {
    var anonymous = node.extensionType() == null && node.extensionKey() == null;
    var name =
        anonymous
            ? ""
            : " '" + AdfText.extensionLabel(node.extensionType(), node.extensionKey()) + "'";
    diagnostics.add(
        DiagnosticRecord.of(
                Code.UNSUPPORTED_MACRO,
                path,
                "Unsupported macro" + name + " rendered as a placeholder.")
            .withImpact(Impact.PLACEHOLDER)
            .withDetail("extensionType", node.extensionType())
            .withDetail("extensionKey", node.extensionKey()));
  }

  /// Records a table whose output has a header row the source lacks. `header` says where the row
  /// comes from: `promoted` or `synthesized`.
  public void tableRestructured(String path, String header, String message) {
    diagnostics.add(
        DiagnosticRecord.of(Code.TABLE_RESTRUCTURED, path, message)
            .withImpact(Impact.STRUCTURE_CHANGED)
            .withDetail("header", header));
  }

  /// Records a layout whose `columns` render one after another.
  public void layoutFlattened(String path, int columns) {
    diagnostics.add(
        DiagnosticRecord.of(
                Code.LAYOUT_FLATTENED, path, "Layout columns flattened into sequential blocks.")
            .withImpact(Impact.STRUCTURE_CHANGED)
            .withDetail("columns", String.valueOf(columns)));
  }

  public List<Diagnostic> diagnostics() {
    return List.copyOf(diagnostics);
  }

  public List<UnresolvedResource> unresolved() {
    return List.copyOf(unresolved);
  }

  public CallbackTracker callbacks() {
    return callbacks;
  }

  /// Runs `lookup`. A `null` answer records an unresolved dependency, with the reason from the
  /// lookup's callbacks, and returns `null`; the caller renders `fallback`.
  public <T> @Nullable T resolve(
      Supplier<@Nullable T> lookup,
      UnresolvedResource.Kind kind,
      @Nullable String id,
      String path,
      String fallback,
      Impact impact) {
    var failuresBefore = callbacks.failureCount();
    var resolved = lookup.get();
    if (resolved == null) {
      unresolved(kind, id, path, callbacks.reasonSince(failuresBefore), fallback, impact);
    }
    return resolved;
  }

  /// Records a dependency missing after every fallback, and what `fallback` does to the output.
  public void unresolved(
      UnresolvedResource.Kind kind,
      @Nullable String id,
      String path,
      UnresolvedResource.Reason reason,
      String fallback,
      Impact impact) {
    var known = Strings.trimToNull(id);
    unresolved.add(new UnresolvedResource(kind, id == null ? "" : id, path, reason, fallback));
    var code =
        switch (kind) {
          case MEDIA -> Code.MEDIA_UNRESOLVED;
          case ATTACHMENT -> Code.ATTACHMENT_UNRESOLVED;
          case PAGE -> Code.PAGE_UNRESOLVED;
          case PAGE_TREE -> Code.PAGE_TREE_UNRESOLVED;
          case EXCERPT -> Code.EXCERPT_UNRESOLVED;
          case ATTACHMENT_INVENTORY -> Code.ATTACHMENT_INVENTORY_MISSING;
        };
    var subject =
        switch (kind) {
          case MEDIA -> "Media";
          case ATTACHMENT -> "Attachment";
          case PAGE -> "Page";
          case PAGE_TREE -> "Page tree";
          case EXCERPT -> "Excerpt";
          case ATTACHMENT_INVENTORY -> "Attachment inventory";
        };
    diagnostics.add(
        DiagnosticRecord.of(
                code, path, subject + (known == null ? "" : " '" + known + "'") + " not resolved.")
            .withImpact(impact)
            .withDetail("id", known)
            .withDetail("reason", reason.name()));
  }
}
