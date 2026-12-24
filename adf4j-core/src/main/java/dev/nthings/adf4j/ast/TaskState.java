package dev.nthings.adf4j.ast;

/// The `state` of a {@link TaskItem} or {@link BlockTaskItem}.
public enum TaskState {
  TODO,
  DONE;

  /// The spelling in ADF JSON.
  public String value() {
    return name();
  }
}
