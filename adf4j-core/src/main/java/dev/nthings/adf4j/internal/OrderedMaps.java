package dev.nthings.adf4j.internal;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/// Map copies that keep the source's iteration order.
public final class OrderedMaps {

  private OrderedMaps() {}

  /// Unmodifiable copy of `values` in its current iteration order.
  public static <K, V> Map<K, V> copy(Map<? extends K, ? extends V> values) {
    if (values.isEmpty()) {
      return Map.of();
    }
    if (values.size() == 1) {
      var entry = values.entrySet().iterator().next();
      return Map.of(entry.getKey(), entry.getValue());
    }
    return Collections.unmodifiableMap(new LinkedHashMap<>(values));
  }
}
