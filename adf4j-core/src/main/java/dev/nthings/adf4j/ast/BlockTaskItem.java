package dev.nthings.adf4j.ast;

import java.util.List;
import org.jspecify.annotations.Nullable;

/// A `taskItem` with block-level `content` (the block variant of {@link TaskItem}). It is checked
/// when its `state` is `DONE`.
public record BlockTaskItem(Attributes attrs, List<AdfBlock> content, List<AdfMark> marks)
    implements AdfBlock, TaskListContent {

  public BlockTaskItem {
    content = List.copyOf(content);
    marks = List.copyOf(marks);
  }

  @Override
  public String type() {
    return "blockTaskItem";
  }

  /// `null` when unset or not a schema value; `attrs` holds the original text.
  public @Nullable TaskState state() {
    return AttributeValues.find(TaskState.values(), attrs.text("state"));
  }

  /// This node with a fixed `localId` in place of the generated one.
  public BlockTaskItem withLocalId(String localId) {
    return new BlockTaskItem(attrs.with("localId", localId), content, marks);
  }
}
