package dev.nthings.adf4j.internal.parser;

import dev.nthings.adf4j.internal.DiagnosticRecord;
import dev.nthings.adf4j.internal.Results;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.Diagnostic.Severity;
import dev.nthings.adf4j.result.ParseResult;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/// Reads and validates ADF JSON, then maps it to an {@link AdfDocument}. Owns the JSON
/// hardening behind {@link #createDefault()}.
public final class AdfParsingService {

  // Caps nesting: a deep payload fails as INVALID_JSON instead of overflowing the stack.
  // Every phase recurses per level. ~2 JSON levels per ADF block: 100 admits ~50 nested blocks.
  private static final int MAX_NESTING_DEPTH = 100;

  private final JsonMapper mapper;
  private final AdfAstParser astParser;

  AdfParsingService(JsonMapper mapper, AdfAstParser astParser) {
    this.mapper = mapper;
    this.astParser = astParser;
  }

  public static AdfParsingService createDefault() {
    var factory =
        JsonFactory.builder()
            .streamReadConstraints(
                StreamReadConstraints.builder().maxNestingDepth(MAX_NESTING_DEPTH).build())
            .build();
    // BigDecimal keeps every float digit; a double rounds or overflows.
    var mapper =
        JsonMapper.builder(factory)
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .build();
    return new AdfParsingService(mapper, new AdfAstParser(mapper));
  }

  /// A payload's JSON tree and its root diagnostics. `root` is null when they hold an error.
  public record Tree(@Nullable JsonNode root, List<Diagnostic> diagnostics) {}

  /// Reads and root-validates a payload without building the AST.
  public Tree readTree(@Nullable String rawAdf) {
    if (rawAdf == null || rawAdf.isBlank()) {
      return new Tree(
          null,
          List.of(DiagnosticRecord.of(Diagnostic.Code.EMPTY_INPUT, "", "ADF input is blank.")));
    }

    try {
      var jsonRoot = mapper.readTree(rawAdf);
      var issues = RootValidator.validate(jsonRoot);
      var fatal = issues.stream().anyMatch(issue -> issue.severity() == Severity.ERROR);
      return new Tree(fatal ? null : jsonRoot, issues);
    } catch (JacksonException | NumberFormatException exception) {
      return new Tree(null, invalidJson(exception));
    }
  }

  public ParseResult parse(@Nullable String rawAdf) {
    return parse(readTree(rawAdf));
  }

  /// Builds the AST of a payload that {@link #readTree} has read.
  public ParseResult parse(Tree tree) {
    var root = tree.root();
    if (root == null) {
      return new Results.Parsed(null, tree.diagnostics());
    }
    try {
      // Best-effort: issues stay in diagnostics as warnings.
      var parsed = astParser.parse(root);
      var allIssues = Stream.concat(tree.diagnostics().stream(), parsed.issues().stream()).toList();
      return new Results.Parsed(parsed.document(), allIssues);
    } catch (JacksonException | NumberFormatException exception) {
      return new Results.Parsed(null, invalidJson(exception));
    }
  }

  /// Reads the JSON object of one node or mark. Throws IllegalArgumentException for anything else.
  <T> T element(String json, BiFunction<AdfAstParser, JsonNode, T> read) {
    try {
      var node = mapper.readTree(Objects.requireNonNull(json, "rawJson"));
      if (!node.isObject()) {
        throw new IllegalArgumentException("Not a JSON object");
      }
      return read.apply(astParser, node);
    } catch (JacksonException | NumberFormatException exception) {
      throw new IllegalArgumentException("Not readable as JSON", exception);
    }
  }

  // A number beyond what the reader can hold surfaces as NumberFormatException.
  private static List<Diagnostic> invalidJson(RuntimeException exception) {
    var diagnostic =
        DiagnosticRecord.of(Diagnostic.Code.INVALID_JSON, "", "Failed to parse ADF JSON payload.")
            .withCause(exception);
    if (exception instanceof JacksonException unreadable) {
      var location = unreadable.getLocation();
      if (location != null && location.getLineNr() > 0) {
        diagnostic =
            diagnostic
                .withDetail("line", String.valueOf(location.getLineNr()))
                .withDetail("column", String.valueOf(location.getColumnNr()));
      }
    }
    return List.of(diagnostic);
  }
}
