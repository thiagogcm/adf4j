package dev.nthings.adf4j.internal.parser;

import dev.nthings.adf4j.internal.DiagnosticRecord;
import dev.nthings.adf4j.internal.Results;
import dev.nthings.adf4j.internal.json.JsonException;
import dev.nthings.adf4j.internal.json.JsonReader;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.Diagnostic.Severity;
import dev.nthings.adf4j.result.ParseResult;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/// Reads and validates ADF JSON, then maps it to an `AdfDocument`.
public final class AdfParsingService {

  private AdfParsingService() {}

  /// A payload's JSON object and its root diagnostics. `root` is null when they hold an error.
  public record Tree(@Nullable Map<String, @Nullable Object> root, List<Diagnostic> diagnostics) {}

  /// Reads and root-validates a payload without building the AST.
  public static Tree readTree(@Nullable String rawAdf) {
    if (rawAdf == null || rawAdf.isBlank()) {
      return new Tree(
          null,
          List.of(DiagnosticRecord.of(Diagnostic.Code.EMPTY_INPUT, "", "ADF input is blank.")));
    }

    try {
      var json = JsonReader.read(rawAdf);
      var issues = RootValidator.validate(json);
      var root = json instanceof Map<?, ?> object ? AdfAstParser.members(object) : null;
      var fatal = issues.stream().anyMatch(issue -> issue.severity() == Severity.ERROR);
      return new Tree(fatal ? null : root, issues);
    } catch (JsonException exception) {
      return new Tree(
          null,
          List.of(
              DiagnosticRecord.unreadableJson(
                  Diagnostic.Code.INVALID_JSON, "Failed to parse ADF JSON payload", exception)));
    }
  }

  public static ParseResult parse(@Nullable String rawAdf) {
    return parse(readTree(rawAdf));
  }

  /// Builds the AST of a payload that {@link #readTree} has read.
  public static ParseResult parse(Tree tree) {
    var root = tree.root();
    if (root == null) {
      return new Results.Parsed(null, tree.diagnostics());
    }
    // Best-effort: issues stay in diagnostics as warnings.
    var parser = new AdfAstParser();
    var document = parser.document(root);
    var allIssues = Stream.concat(tree.diagnostics().stream(), parser.issues().stream()).toList();
    return new Results.Parsed(document, allIssues);
  }

  /// Reads the JSON object of one node or mark. Throws IllegalArgumentException for anything else.
  static Map<String, @Nullable Object> element(String json) {
    try {
      if (JsonReader.read(Objects.requireNonNull(json, "rawJson")) instanceof Map<?, ?> object) {
        return AdfAstParser.members(object);
      }
      throw new IllegalArgumentException("Not a JSON object");
    } catch (JsonException exception) {
      throw new IllegalArgumentException("Not readable as JSON", exception);
    }
  }
}
