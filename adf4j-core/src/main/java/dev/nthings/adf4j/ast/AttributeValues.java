package dev.nthings.adf4j.ast;

import dev.nthings.adf4j.internal.Strings;
import org.jspecify.annotations.Nullable;

/// Reads the closed attribute sets that the enums of this package name.
final class AttributeValues {

  private AttributeValues() {}

  /// The constant that ADF JSON spells `value`, in any letter case, or `null`. Takes the constants,
  /// not the Class, to avoid reflection in native images.
  static <E extends Enum<E>> @Nullable E find(E[] constants, @Nullable String value) {
    for (var constant : constants) {
      if (Strings.kebabCase(constant).equalsIgnoreCase(value)) {
        return constant;
      }
    }
    return null;
  }
}
