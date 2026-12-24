package dev.nthings.adf4j.ast;

import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// Reads the closed attribute sets that the enums of this package name.
final class AttributeValues {

  private AttributeValues() {}

  /// The constant whose `spelling` is `value` in any letter case, or `null`. Takes the constants,
  /// not the Class, to avoid reflection in native images.
  static <E extends Enum<E>> @Nullable E find(
      E[] constants, Function<E, String> spelling, @Nullable String value) {
    for (var constant : constants) {
      if (spelling.apply(constant).equalsIgnoreCase(value)) {
        return constant;
      }
    }
    return null;
  }
}
