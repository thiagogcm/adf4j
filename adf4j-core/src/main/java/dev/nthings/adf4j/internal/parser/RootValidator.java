package dev.nthings.adf4j.internal.parser;

import dev.nthings.adf4j.internal.DiagnosticRecord;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.Diagnostic.Code;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/// Validates the ADF root node, reporting structural problems as {@link Diagnostic}s.
final class RootValidator {

  private RootValidator() {}

  static List<Diagnostic> validate(JsonNode document) {
    if (!document.isObject()) {
      return List.of(
          DiagnosticRecord.of(Code.INVALID_ROOT_TYPE, "", "ADF root must be an object."));
    }

    var issues = new ArrayList<Diagnostic>();
    var type = document.path("type").asString(null);
    if (!Objects.equals("doc", type)) {
      issues.add(
          DiagnosticRecord.of(
                  Code.INVALID_ROOT_NODE, "/type", "ADF root node must have type 'doc'.")
              .withDetail("type", type));
    }

    var versionNode = document.get("version");
    var version = versionNode == null ? null : versionOf(versionNode);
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

    var contentNode = document.get("content");
    if (contentNode == null || !contentNode.isArray()) {
      issues.add(
          DiagnosticRecord.of(
              Code.INVALID_CONTENT, "/content", "ADF root must contain array field 'content'."));
    }
    return List.copyOf(issues);
  }

  // Accepts a whole number or numeric string; anything else is null.
  private static @Nullable Integer versionOf(JsonNode versionNode) {
    if (versionNode.isNumber()) {
      return versionNode.canConvertToExactIntegral() ? versionNode.asInt() : null;
    }
    if (versionNode.isString()) {
      try {
        return Integer.parseInt(versionNode.asString("").trim());
      } catch (NumberFormatException _) {
        return null;
      }
    }
    return null;
  }
}
