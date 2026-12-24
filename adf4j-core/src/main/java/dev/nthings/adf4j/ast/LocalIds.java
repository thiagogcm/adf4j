package dev.nthings.adf4j.ast;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/// Generates the `localId`s that the schema requires, as {@link Adf} documents them. Ids are
/// assigned in document order, so an item's occurrence stays stable. Nodes are rebuilt: records are
/// immutable, and only the document sees every item.
final class LocalIds {

  private final Set<String> used = new HashSet<>();
  private final Map<String, Integer> occurrences = new HashMap<>();

  private LocalIds() {}

  /// `blocks` with missing `localId`s filled in, except in the very blocks that `kept` holds. A
  /// block that repeats a kept one is new. Each new id avoids every id in `blocks`.
  static List<AdfBlock> fill(List<? extends AdfBlock> blocks, List<AdfBlock> kept) {
    var unchanged = new IdentityHashMap<AdfBlock, Integer>();
    kept.forEach(block -> unchanged.merge(block, 1, Integer::sum));
    var ids = new LocalIds();
    blocks.forEach(ids::reserve);
    var filled = new ArrayList<AdfBlock>(blocks.size());
    for (var block : blocks) {
      var keep = unchanged.merge(block, -1, Integer::sum) >= 0;
      filled.add(keep ? block : ids.assign(block));
    }
    return filled;
  }

  private void reserve(AdfNode node) {
    node.walk().map(AdfNode::localId).filter(Objects::nonNull).forEach(used::add);
  }

  private AdfBlock assign(AdfBlock block) {
    return (AdfBlock) assignBelow(identified(block));
  }

  private AdfNode assignBelow(AdfNode node) {
    return ChildNodes.map(node, child -> child instanceof AdfBlock block ? assign(block) : child);
  }

  private AdfBlock identified(AdfBlock block) {
    if (block.localId() != null) {
      return block;
    }
    return switch (block) {
      case TaskList n -> new TaskList(id(n, n.type()), n.content(), n.marks());
      case DecisionList n -> new DecisionList(id(n, n.type()), n.content(), n.marks());
      case TaskItem n -> new TaskItem(id(n, identity(n)), n.content(), n.marks());
      case DecisionItem n -> new DecisionItem(id(n, identity(n)), n.content(), n.marks());
      case BlockTaskItem n -> new BlockTaskItem(id(n, identity(n)), n.content(), n.marks());
      case SyncBlock n -> new SyncBlock(id(n, n.type() + n.resourceId()), n.marks());
      case BodiedSyncBlock n ->
          new BodiedSyncBlock(id(n, n.type() + n.resourceId()), n.content(), n.marks());
      default -> block;
    };
  }

  private Attributes id(AdfNode node, String identity) {
    String id;
    do {
      var occurrence = occurrences.merge(identity, 1, Integer::sum);
      var name = identity + "#" + occurrence;
      id = UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)).toString();
    } while (!used.add(id));
    return node.attrs().with("localId", id);
  }

  // Identity is the children, not the state, which ticking an item changes.
  private static String identity(AdfNode node) {
    var identity = new StringBuilder(node.type());
    node.content().forEach(child -> describe(child, identity));
    return identity.toString();
  }

  // Spelled out rather than toString, so a generated id doesn't depend on how a record prints.
  private static void describe(AdfNode node, StringBuilder out) {
    out.append('(').append(node.type()).append(Adf.sorted(node.attrs().values()));
    switch (node) {
      case Text text -> out.append(text.text());
      case UnknownBlock unknown -> out.append(unknown.rawJson());
      case UnknownInline unknown -> out.append(unknown.rawJson());
      default -> {}
    }
    for (var mark : node.marks()) {
      out.append(mark.type()).append(Adf.sorted(mark.attrs().values()));
    }
    node.content().forEach(child -> describe(child, out));
    out.append(')');
  }
}
