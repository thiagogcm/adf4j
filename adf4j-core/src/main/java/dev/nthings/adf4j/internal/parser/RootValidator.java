package dev.nthings.adf4j.internal.parser;

import dev.nthings.adf4j.internal.DiagnosticRecord;
import dev.nthings.adf4j.internal.Strings;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.Diagnostic.Code;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// Validates the ADF root node, reporting structural problems as {@link Diagnostic}s.
final class RootValidator {

  private RootValidator() {}

  static List<Diagnostic> validate(@Nullable Object root) {
    if (!(root instanceof Map<?, ?> document)) {
      return List.of(
          DiagnosticRecord.of(Code.INVALID_ROOT_TYPE, "", "ADF root must be an object."));
    }

    var issues = new ArrayList<Diagnostic>();
    var type = AdfAstParser.scalar(AdfAstParser.members(document), "type");
    if (!type.equals("doc")) {
      issues.add(
          DiagnosticRecord.of(
                  Code.INVALID_ROOT_NODE, "/type", "ADF root node must have type 'doc'.")
              .withDetail("type", Strings.trimToNull(type)));
    }

    var version = versionOf(document.get("version"));
    if (version == null) {
      issues.add(
          DiagnosticRecord.of(
              Code.INVALID_VERSION, "/version", "ADF root must contain integer version."));
    } else if (version != 1) {
      // Non-fatal: the document still renders best-effort, so a warning.
      issues.add(
          DiagnosticRecord.of(Code.UNSUPPORTED_VERSION, "/version", "ADF version must be 1.")
              .withDetail("version", version.toString()));
    }

    if (!(document.get("content") instanceof List<?>)) {
      issues.add(
          DiagnosticRecord.of(
              Code.INVALID_CONTENT, "/content", "ADF root must contain array field 'content'."));
    }
    return List.copyOf(issues);
  }

  /// Accepts a whole number or numeric string; anything else is null.
  static @Nullable Integer versionOf(@Nullable Object version) {
    try {
      return switch (version) {
        case Number number -> new BigDecimal(number.toString()).intValueExact();
        case String text -> Integer.parseInt(text.trim());
        case null, default -> null;
      };
    } catch (ArithmeticException | NumberFormatException _) {
      return null;
    }
  }
}
