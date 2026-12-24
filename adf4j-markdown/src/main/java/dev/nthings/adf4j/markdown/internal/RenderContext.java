package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.ast.AdfNode;
import dev.nthings.adf4j.internal.Located;
import java.util.ArrayList;
import java.util.List;

/// Traversal position: output site and JSON Pointer of the node.
/// Renderers descend with {@link #children} and {@link #at}, so pointers follow source position.
/// `included` content comes from another page. The source has no pointer to it, so all of it sits
/// at the node that includes it.
record RenderContext(RenderSession session, InlineSite site, String path, boolean included) {
  RenderContext(RenderSession session, InlineSite site) {
    this(session, site, "", false);
  }

  RenderContext withSite(InlineSite value) {
    return new RenderContext(session, value, path, included);
  }

  /// The position of content from another page that the node here includes.
  RenderContext including() {
    return new RenderContext(session, site, path, true);
  }

  RenderContext at(Located<?> child) {
    return new RenderContext(session, site, child.path(), included);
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
    session.events().droppedChild(child.node(), parent, child.path(), session.unknownNodePolicy());
  }

  /// Records the marks of `node`, which this context sits at, that Markdown loses.
  void observeMarks(AdfNode node) {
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
