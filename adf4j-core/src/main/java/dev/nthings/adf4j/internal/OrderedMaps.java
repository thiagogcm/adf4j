package dev.nthings.adf4j.internal;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/// Map copies that keep the source's iteration order.
public final class OrderedMaps {

  private OrderedMaps() {}

  /// Unmodifiable copy of `values` in its current iteration order. Rejects null keys and values.
  public static <K, V> Map<K, V> copy(Map<? extends K, ? extends V> values) {
    Objects.requireNonNull(values, "values");
    if (values.isEmpty()) {
      return Map.of();
    }
    if (values.size() == 1) {
      var entry = values.entrySet().iterator().next();
      return Map.of(
          Objects.requireNonNull(entry.getKey(), "key"),
          Objects.requireNonNull(entry.getValue(), "value"));
    }
    var copy = LinkedHashMap.<K, V>newLinkedHashMap(values.size());
    for (var entry : values.entrySet()) {
      copy.put(
          Objects.requireNonNull(entry.getKey(), "key"),
          Objects.requireNonNull(entry.getValue(), "value"));
    }
    return Collections.unmodifiableMap(copy);
  }
}
