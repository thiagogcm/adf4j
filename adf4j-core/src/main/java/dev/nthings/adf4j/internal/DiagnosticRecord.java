package dev.nthings.adf4j.internal;

import dev.nthings.adf4j.result.Diagnostic;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;

/// The only {@link Diagnostic}. Starts from {@link #of} and gains facts through the `with` methods.
public record DiagnosticRecord(
    Code code,
    Impact impact,
    String path,
    String message,
    Map<String, String> details,
    @Nullable Throwable cause)
    implements Diagnostic {

  public DiagnosticRecord {
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(impact, "impact");
    Objects.requireNonNull(path, "path");
    Objects.requireNonNull(message, "message");
    details = OrderedMaps.copy(details);
  }

  /// An occurrence without impact, details or cause.
  public static DiagnosticRecord of(Code code, String path, String message) {
    return new DiagnosticRecord(code, Impact.NONE, path, message, Map.of(), null);
  }

  /// An occurrence for text that is not readable as JSON. The message, which starts with `problem`,
  /// and the `line` and `column` details say where when the reader knows.
  public static DiagnosticRecord unreadableJson(Code code, String problem, RuntimeException cause) {
    var location = cause instanceof JacksonException unreadable ? unreadable.getLocation() : null;
    if (location == null || location.getLineNr() < 1) {
      return of(code, "", problem + ".").withCause(cause);
    }
    var line = String.valueOf(location.getLineNr());
    var column = String.valueOf(location.getColumnNr());
    return of(code, "", problem + " at line " + line + ", column " + column + ".")
        .withDetail("line", line)
        .withDetail("column", column)
        .withCause(cause);
  }

  /// The cause, its place, and the message.
  public String summary() {
    return code + (path.isEmpty() ? "" : " at " + path) + ": " + message;
  }

  @Override
  public String toString() {
    return "[" + severity() + "] " + summary();
  }

  public DiagnosticRecord withImpact(Impact value) {
    return new DiagnosticRecord(code, value, path, message, details, cause);
  }

  /// Adds a detail after the existing ones; a `null` value adds nothing.
  public DiagnosticRecord withDetail(String key, @Nullable String value) {
    if (value == null) {
      return this;
    }
    var extended = new LinkedHashMap<>(details);
    extended.put(key, value);
    return new DiagnosticRecord(code, impact, path, message, extended, cause);
  }

  public DiagnosticRecord withCause(Throwable value) {
    return new DiagnosticRecord(code, impact, path, message, details, value);
  }
}
