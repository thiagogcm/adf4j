package dev.nthings.adf4j.internal.parser;

import dev.nthings.adf4j.internal.DiagnosticRecord;
import dev.nthings.adf4j.internal.Results;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.Diagnostic.Severity;
import dev.nthings.adf4j.result.ParseResult;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/// Reads and validates ADF JSON, then maps it to an `AdfDocument`. Owns the JSON hardening.
public final class AdfParsingService {

  // Caps nesting: a deep payload fails as INVALID_JSON instead of overflowing the stack.
  // Every phase recurses per level. ~2 JSON levels per ADF block: 100 admits ~50 nested blocks.
  private static final int MAX_NESTING_DEPTH = 100;

  // BigDecimal keeps every float digit; a double rounds or overflows.
  private static final JsonMapper MAPPER =
      JsonMapper.builder(
              JsonFactory.builder()
                  .streamReadConstraints(
                      StreamReadConstraints.builder().maxNestingDepth(MAX_NESTING_DEPTH).build())
                  .build())
          .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
          .build();

  private AdfParsingService() {}

  /// A payload's JSON tree and its root diagnostics. `root` is null when they hold an error.
  public record Tree(@Nullable JsonNode root, List<Diagnostic> diagnostics) {}

  /// Reads and root-validates a payload without building the AST.
  public static Tree readTree(@Nullable String rawAdf) {
    if (rawAdf == null || rawAdf.isBlank()) {
      return new Tree(
          null,
          List.of(DiagnosticRecord.of(Diagnostic.Code.EMPTY_INPUT, "", "ADF input is blank.")));
    }

    try {
      var jsonRoot = MAPPER.readTree(rawAdf);
      var issues = RootValidator.validate(jsonRoot);
      var fatal = issues.stream().anyMatch(issue -> issue.severity() == Severity.ERROR);
      return new Tree(fatal ? null : jsonRoot, issues);
    } catch (JacksonException | NumberFormatException exception) {
      return new Tree(null, invalidJson(exception));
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
    try {
      // Best-effort: issues stay in diagnostics as warnings.
      var parser = new AdfAstParser();
      var document = parser.document(root);
      var allIssues = Stream.concat(tree.diagnostics().stream(), parser.issues().stream()).toList();
      return new Results.Parsed(document, allIssues);
    } catch (JacksonException | NumberFormatException exception) {
      return new Results.Parsed(null, invalidJson(exception));
    }
  }

  /// Reads the JSON object of one node or mark. Throws IllegalArgumentException for anything else.
  static JsonNode element(String json) {
    try {
      var node = MAPPER.readTree(Objects.requireNonNull(json, "rawJson"));
      if (!node.isObject()) {
        throw new IllegalArgumentException("Not a JSON object");
      }
      return node;
    } catch (JacksonException | NumberFormatException exception) {
      throw new IllegalArgumentException("Not readable as JSON", exception);
    }
  }

  // A number beyond what the reader can hold surfaces as NumberFormatException.
  private static List<Diagnostic> invalidJson(RuntimeException exception) {
    return List.of(
        DiagnosticRecord.unreadableJson(
            Diagnostic.Code.INVALID_JSON, "Failed to parse ADF JSON payload", exception));
  }
}
