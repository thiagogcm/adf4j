package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.ast.AdfNode;
import dev.nthings.adf4j.internal.Located;
import dev.nthings.adf4j.options.DocumentContext;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// Traversal position: output site, whether output here starts a line, and JSON Pointer of the node
/// in the document of the session.
/// Renderers descend with {@link #children} and {@link #at}, so pointers follow source position.
/// `includedAt` is where the source includes this content from another page, or `null`. The source
/// has no pointer to such content, so all of it is reported there.
record RenderContext(
    RenderSession session,
    InlineSite site,
    boolean lineStart,
    String pointer,
    @Nullable String includedAt) {

  /// The root of a document.
  RenderContext(RenderSession session) {
    this(session, InlineSite.BODY, true, "", null);
  }

  /// Where the source has this node, for diagnostics and callbacks.
  String path() {
    return includedAt == null ? pointer : includedAt;
  }

  RenderContext withSite(InlineSite value) {
    return new RenderContext(session, value, lineStart, pointer, includedAt);
  }

  /// The position of whole blocks here. They end a heading, and stay in a cell.
  RenderContext outsideHeading() {
    return site == InlineSite.HEADING ? withSite(InlineSite.BODY) : this;
  }

  RenderContext withLineStart(boolean value) {
    return new RenderContext(session, site, value, pointer, includedAt);
  }

  /// Whether text written here opens a line, so that a leading block marker needs escaping.
  boolean atLineStart() {
    return lineStart && site == InlineSite.BODY;
  }

  /// The position of content from another page that the node here includes.
  RenderContext including() {
    return new RenderContext(session, site, lineStart, pointer, path());
  }

  /// The root of `document`, which the node here includes and `description` describes.
  RenderContext including(AdfDocument document, DocumentContext description) {
    var environment = session.environment().including(document, description, path());
    return new RenderContext(
        new RenderSession(environment, session.markdown(), session.extensions()),
        site,
        lineStart,
        "",
        path());
  }

  /// The position of `child`, which starts a line unless the caller says otherwise.
  RenderContext at(Located<?> child) {
    return new RenderContext(session, site, true, child.path(), includedAt);
  }

  /// The position of child `index`, avoiding a `Located` wrapper on single-child containers.
  RenderContext atChild(int index) {
    return new RenderContext(session, site, true, Located.child(pointer, index), includedAt);
  }

  /// The `type` children of `parent`, which this context sits at. Those are all that `parent`
  /// renders, so any other child is reported as dropped. Call once per rendered parent.
  <T extends AdfNode> List<Located<T>> children(AdfNode parent, Class<T> type) {
    var content = parent.content();
    var children = new ArrayList<Located<T>>(content.size());
    for (var i = 0; i < content.size(); i++) {
      var node = content.get(i);
      var childPath = Located.child(pointer, i);
      if (type.isInstance(node)) {
        children.add(new Located<>(type.cast(node), childPath));
      } else {
        reportDropped(new Located<>(node, childPath), parent);
      }
    }
    return children;
  }

  void reportDropped(Located<?> child, AdfNode parent) {
    session.events().droppedChild(child.node(), parent, at(child).path());
  }

  /// Records the marks of `node`, which this context sits at, that Markdown loses.
  void observeMarks(AdfNode node) {
    if (node.marks().isEmpty()) {
      return;
    }
    session
        .events()
        .observeMarks(
            node,
            this::markPath,
            TextMarkRenderer.omittedFrom(node.marks(), session.markdown().htmlVisualMarks()));
  }

  /// Pointer of the mark at `index` of the node this context sits at.
  String markPath(int index) {
    return includedAt == null ? Located.mark(pointer, index) : includedAt;
  }
}
