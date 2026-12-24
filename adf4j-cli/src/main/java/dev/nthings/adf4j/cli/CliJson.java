package dev.nthings.adf4j.cli;

import dev.nthings.adf4j.result.OperationResult;
import dev.nthings.adf4j.result.ResultJson;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.core.util.DefaultIndenter;
import tools.jackson.core.util.DefaultPrettyPrinter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/// Tree-mode JSON only, with no record databind, so the native image has no reflection surface.
/// {@link StreamReadConstraints} bounds a hostile file so it fails cleanly.
final class CliJson {

  // Lookup tables are shallow. 64 levels exceeds any real file and caps a hostile one.
  private static final int MAX_NESTING_DEPTH = 64;
  private static final int MAX_STRING_LENGTH = 20_000_000;
  private static final int MAX_NUMBER_LENGTH = 1_000;

  // Pin newlines to '\n' (Jackson uses the platform separator) for byte-identical output.
  private static final DefaultPrettyPrinter PRETTY_LF =
      new DefaultPrettyPrinter().withObjectIndenter(new DefaultIndenter("  ", "\n"));

  private static final JsonMapper MAPPER =
      JsonMapper.builder(
              JsonFactory.builder()
                  .streamReadConstraints(
                      StreamReadConstraints.builder()
                          .maxNestingDepth(MAX_NESTING_DEPTH)
                          .maxStringLength(MAX_STRING_LENGTH)
                          .maxNumberLength(MAX_NUMBER_LENGTH)
                          .build())
                  .build())
          .build();

  private CliJson() {}

  static ObjectNode result(OperationResult result) {
    return (ObjectNode) MAPPER.readTree(ResultJson.write(result));
  }

  /// Serializes a tree node: two-space indent when `pretty`, else single-line.
  static String write(JsonNode node, boolean pretty) {
    return pretty
        ? MAPPER.writer().with(PRETTY_LF).writeValueAsString(node)
        : MAPPER.writeValueAsString(node);
  }

  /// Parses the content of the file that `flag` names. Malformed JSON is a usage error (exit 2).
  static JsonNode parse(String raw, String flag, String path) {
    JsonNode node;
    try {
      node = MAPPER.readTree(raw);
    } catch (JacksonException exception) {
      throw invalid(flag, path, exception.getOriginalMessage());
    }
    if (node.isMissingNode()) {
      throw invalid(flag, path, "the file is empty");
    }
    return node;
  }

  private static CliException invalid(String flag, String path, String problem) {
    return CliException.usage("invalid JSON in " + flag + " file '" + path + "': " + problem);
  }
}
