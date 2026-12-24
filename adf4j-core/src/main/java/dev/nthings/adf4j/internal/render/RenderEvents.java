package dev.nthings.adf4j.internal.render;

import dev.nthings.adf4j.ast.AdfExtension;
import dev.nthings.adf4j.ast.AdfMark;
import dev.nthings.adf4j.ast.AdfNode;
import dev.nthings.adf4j.ast.AdfUnknown;
import dev.nthings.adf4j.ast.Heading;
import dev.nthings.adf4j.ast.Media;
import dev.nthings.adf4j.ast.MediaInline;
import dev.nthings.adf4j.ast.MediaSingle;
import dev.nthings.adf4j.ast.Paragraph;
import dev.nthings.adf4j.ast.Text;
import dev.nthings.adf4j.ast.UnknownMark;
import dev.nthings.adf4j.internal.AdfText;
import dev.nthings.adf4j.internal.DiagnosticRecord;
import dev.nthings.adf4j.internal.Strings;
import dev.nthings.adf4j.internal.resource.CallbackTracker;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.Diagnostic.Code;
import dev.nthings.adf4j.result.Diagnostic.Impact;
import dev.nthings.adf4j.result.UnresolvedResource;
import dev.nthings.adf4j.result.UnresolvedResource.Reason;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/// Renderer-neutral per-render event sink: one diagnostic per occurrence, in rendering order, and
/// the unresolved dependencies among them.
public final class RenderEvents {
  private final List<Diagnostic> diagnostics = new ArrayList<>();
  private final List<UnresolvedResource> unresolved = new ArrayList<>();
  private final CallbackTracker callbacks = new CallbackTracker(diagnostics::add);

  /// Records the marks of `node` that the output loses: unknown marks, and visual marks the
  /// backend's `omitsVisualMark` drops. `pathOf` gives the pointer of the mark at an index. Called
  /// once per rendered node, before its content renders; nodes whose marks rendering ignores record
  /// nothing.
  public void observeMarks(
      AdfNode node, IntFunction<String> pathOf, Predicate<AdfMark> omitsVisualMark) {
    if (!rendersMarks(node)) {
      return;
    }
    for (var i = 0; i < node.marks().size(); i++) {
      var mark = node.marks().get(i);
      if (mark instanceof UnknownMark unknown) {
        diagnostics.add(unknownMark(unknown, pathOf.apply(i)));
      } else if (omitsVisualMark.test(mark)) {
        diagnostics.add(
            DiagnosticRecord.of(
                    Code.VISUAL_MARK_OMITTED,
                    pathOf.apply(i),
                    "Visual mark '" + mark.type() + "' omitted from the output.")
                .withImpact(Impact.STYLE_OMITTED)
                .withDetail("type", mark.type()));
      }
    }
  }

  /// Records an unknown node that `policy` renders. Under `FAIL`, stops the rendering instead.
  public void unknownNode(AdfUnknown node, String path, UnknownNodePolicy policy) {
    var diagnostic = describe(node, path, policy);
    if (policy == UnknownNodePolicy.FAIL) {
      throw new RenderRejected(diagnostic);
    }
    diagnostics.add(diagnostic);
  }

  /// Records a child that `parent` has no place for in the output. It leaves no trace whatever
  /// `policy` says, except that `FAIL` stops the rendering when the child is unknown.
  public void droppedChild(AdfNode child, AdfNode parent, String path, UnknownNodePolicy policy) {
    if (child instanceof AdfUnknown unknown) {
      unknownNode(
          unknown,
          path,
          policy == UnknownNodePolicy.FAIL ? UnknownNodePolicy.FAIL : UnknownNodePolicy.SKIP);
      return;
    }
    diagnostics.add(
        DiagnosticRecord.of(
                Code.MISPLACED_NODE_DROPPED,
                path,
                "Node '"
                    + child.type()
                    + "' dropped from the output, because '"
                    + parent.type()
                    + "' cannot hold it.")
            .withImpact(Impact.CONTENT_DROPPED)
            .withDetail("type", child.type())
            .withDetail("parent", parent.type()));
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

  /// Runs `lookup`. A `null` answer records the dependency that `missing` builds for the reason the
  /// lookup's callbacks give, and returns `null`; the caller renders the fallback, whose effect on
  /// the output is `impact`.
  public <T> @Nullable T resolve(
      Supplier<@Nullable T> lookup, Impact impact, Function<Reason, UnresolvedResource> missing) {
    var failuresBefore = callbacks.failureCount();
    var resolved = lookup.get();
    if (resolved == null) {
      unresolved(missing.apply(callbacks.reasonSince(failuresBefore)), impact);
    }
    return resolved;
  }

  /// Records a dependency missing after every fallback, and what its fallback does to the output.
  public void unresolved(UnresolvedResource resource, Impact impact) {
    unresolved.add(resource);
    diagnostics.add(
        describe(resource).withImpact(impact).withDetail("reason", resource.reason().name()));
  }

  // Marks on other nodes are ignored by design.
  private static boolean rendersMarks(AdfNode node) {
    return switch (node) {
      case Paragraph _, Heading _, MediaSingle _, Media _, Text _, MediaInline _ -> true;
      default -> false;
    };
  }

  private static Diagnostic describe(AdfUnknown node, String path, UnknownNodePolicy policy) {
    return switch (policy) {
      case PLACEHOLDER ->
          unknown("node", node, Code.UNKNOWN_NODE_PLACEHOLDER, path, "rendered as a placeholder.")
              .withImpact(Impact.PLACEHOLDER);
      case SKIP ->
          unknown("node", node, Code.UNKNOWN_NODE_SKIPPED, path, "dropped from the output.")
              .withImpact(Impact.CONTENT_DROPPED);
      case PRESERVE_RAW ->
          unknown("node", node, Code.UNKNOWN_NODE_PRESERVED, path, "preserved as raw JSON.");
      case FAIL -> unknown("node", node, Code.UNKNOWN_NODE_REJECTED, path, "rejected.");
    };
  }

  // Every policy drops an unknown mark.
  private static Diagnostic unknownMark(UnknownMark mark, String path) {
    return unknown("mark", mark, Code.UNKNOWN_MARK_DROPPED, path, "dropped from the output.")
        .withImpact(Impact.CONTENT_DROPPED);
  }

  private static DiagnosticRecord unknown(
      String what, AdfUnknown unknown, Code code, String path, String outcome) {
    var type = unknown.type();
    var subject = type.isBlank() ? "Untyped " + what : "Unknown " + what + " '" + type + "'";
    return DiagnosticRecord.of(code, path, subject + " " + outcome).withDetail("type", type);
  }

  private static DiagnosticRecord describe(UnresolvedResource resource) {
    var path = resource.path();
    return switch (resource) {
      case UnresolvedResource.Media missing ->
          unresolved(Code.MEDIA_UNRESOLVED, path, "Media", "id", missing.media().id());
      case UnresolvedResource.Attachment missing ->
          unresolved(
              Code.ATTACHMENT_UNRESOLVED,
              path,
              "Attachment",
              "fileId",
              missing.reference().fileId());
      case UnresolvedResource.UnlistedAttachment missing ->
          unresolved(Code.ATTACHMENT_UNRESOLVED, path, "Attachment", "name", missing.name());
      case UnresolvedResource.AttachmentInventory _ ->
          DiagnosticRecord.of(
              Code.ATTACHMENT_INVENTORY_MISSING, path, "No attachment inventory to list.");
      case UnresolvedResource.Page missing ->
          unresolved(Code.PAGE_UNRESOLVED, path, "Page", "pageId", missing.pageId());
      case UnresolvedResource.PageTree missing ->
          unresolved(
                  Code.PAGE_TREE_UNRESOLVED, path, "Page tree", "root", missing.reference().root())
              .withDetail("macro", Strings.kebabCase(missing.reference().macro()));
      case UnresolvedResource.Excerpt missing ->
          unresolved(Code.EXCERPT_UNRESOLVED, path, "Excerpt", "page", missing.reference().page())
              .withDetail("excerptName", missing.reference().excerptName());
    };
  }

  // `key` names `value` in the details; a blank value stays out of both message and details.
  private static DiagnosticRecord unresolved(
      Code code, String path, String subject, String key, @Nullable String value) {
    var known = Strings.trimToNull(value);
    var name = known == null ? subject : subject + " '" + known + "'";
    return DiagnosticRecord.of(code, path, name + " not resolved.").withDetail(key, known);
  }
}
