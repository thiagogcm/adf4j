package dev.nthings.adf4j.ast;

import org.jspecify.annotations.Nullable;

/// The `state` of a {@link TaskItem} or {@link BlockTaskItem}.
public enum TaskState {
  TODO,
  DONE;

  /// The spelling in ADF JSON.
  public String value() {
    return name();
  }

  /// The constant that ADF JSON spells `value`, in any letter case, or `null` when there is none.
  public static @Nullable TaskState fromValue(@Nullable String value) {
    return AttributeValues.find(values(), TaskState::value, value);
  }
}
