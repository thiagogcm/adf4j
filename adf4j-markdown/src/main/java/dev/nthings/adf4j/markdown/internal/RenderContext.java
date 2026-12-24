package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.ast.AdfNode;
import dev.nthings.adf4j.internal.Located;
import java.util.ArrayList;
import java.util.List;

/// Traversal position: output site, whether output here starts a line, and JSON Pointer of the
/// node.
/// Renderers descend with {@link #children} and {@link #at}, so pointers follow source position.
/// `included` content comes from another page. The source has no pointer to it, so all of it sits
/// at the node that includes it.
record RenderContext(
    RenderSession session, InlineSite site, boolean lineStart, String path, boolean included) {

  /// The root of a document.
  RenderContext(RenderSession session) {
    this(session, InlineSite.BODY, true, "", false);
  }

  RenderContext withSite(InlineSite value) {
    return new RenderContext(session, value, lineStart, path, included);
  }

  /// The position of whole blocks here. They end a heading, and stay in a cell.
  RenderContext outsideHeading() {
    return site == InlineSite.HEADING ? withSite(InlineSite.BODY) : this;
  }

  RenderContext withLineStart(boolean value) {
    return new RenderContext(session, site, value, path, included);
  }

  /// Whether text written here opens a line, so that a leading block marker needs escaping.
  boolean atLineStart() {
    return lineStart && site == InlineSite.BODY;
  }

  /// The position of content from another page that the node here includes.
  RenderContext including() {
    return new RenderContext(session, site, lineStart, path, true);
  }

  /// The position of `child`, which starts a line unless the caller says otherwise.
  RenderContext at(Located<?> child) {
    return new RenderContext(session, site, true, child.path(), included);
  }

  /// The `type` children of `parent`, which this context sits at. Those are all that `parent`
  /// renders, so any other child is reported as dropped. Call once per rendered parent.
  <T extends AdfNode> List<Located<T>> children(AdfNode parent, Class<T> type) {
    var content = parent.content();
    var children = new ArrayList<Located<T>>(content.size());
    for (var i = 0; i < content.size(); i++) {
      var child = new Located<>(content.get(i), included ? path : Located.child(path, i));
      if (type.isInstance(child.node())) {
        children.add(new Located<>(type.cast(child.node()), child.path()));
      } else {
        reportDropped(child, parent);
      }
    }
    return children;
  }

  void reportDropped(Located<?> child, AdfNode parent) {
    session.events().droppedChild(child.node(), parent, child.path());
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
    return included ? path : Located.mark(path, index);
  }
}
