package dev.nthings.adf4j.cli;

import dev.nthings.adf4j.result.OperationResult;
import dev.nthings.adf4j.result.ResultJson;
import tools.jackson.core.JacksonException;
import tools.jackson.core.util.DefaultIndenter;
import tools.jackson.core.util.DefaultPrettyPrinter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/// Tree-mode JSON only, with no record databind, so the native image has no reflection surface.
final class CliJson {

  private static final JsonMapper MAPPER = JsonMapper.builder().build();

  // Pin newlines to '\n' (Jackson uses the platform separator) for byte-identical output.
  private static final DefaultPrettyPrinter PRETTY_LF =
      new DefaultPrettyPrinter().withObjectIndenter(new DefaultIndenter("  ", "\n"));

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
      var location = exception.getLocation();
      throw invalid(
          flag,
          path,
          location == null
              ? "not readable"
              : "line " + location.getLineNr() + ", column " + location.getColumnNr());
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
