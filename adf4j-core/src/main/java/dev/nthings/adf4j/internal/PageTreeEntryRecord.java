package dev.nthings.adf4j.internal;

import dev.nthings.adf4j.options.PageTreeEntry;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// The only {@link PageTreeEntry}.
public record PageTreeEntryRecord(int depth, String title, @Nullable String pageId)
    implements PageTreeEntry {

  public PageTreeEntryRecord {
    depth = Math.max(0, depth);
    Objects.requireNonNull(title, "title");
  }

  @Override
  public PageTreeEntry withPageId(@Nullable String value) {
    return new PageTreeEntryRecord(depth, title, value);
  }
}
