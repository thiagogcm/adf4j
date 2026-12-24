package dev.nthings.adf4j.ast;

import java.util.List;
import org.jspecify.annotations.Nullable;

/// A checklist entry with inline `content`. It is checked when its `state` is `DONE`. The
/// block-content variant is {@link BlockTaskItem}.
public record TaskItem(Attributes attrs, List<AdfInline> content, List<AdfMark> marks)
    implements AdfBlock, TaskListContent {

  public TaskItem {
    content = List.copyOf(content);
    marks = List.copyOf(marks);
  }

  @Override
  public String type() {
    return "taskItem";
  }

  /// `null` when unset or not a schema value; `attrs` holds the original text.
  public @Nullable TaskState state() {
    return AttributeValues.find(TaskState.values(), attrs.text("state"));
  }

  /// Sets a fixed `localId` instead of the generated one.
  public TaskItem withLocalId(String localId) {
    return new TaskItem(attrs.with("localId", localId), content, marks);
  }
}
