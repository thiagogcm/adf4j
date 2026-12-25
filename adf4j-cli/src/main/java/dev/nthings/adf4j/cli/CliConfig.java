package dev.nthings.adf4j.cli;

import dev.nthings.adf4j.markdown.ConversionOptions;
import dev.nthings.adf4j.result.AdfException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JsonPointer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/// The portable configuration that `--config` and the other flags describe together. Each flag is
/// shorthand for one key and replaces its value. The library reads the outcome, so the CLI adds no
/// rules of its own.
final class CliConfig {

  private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

  private final ObjectNode root;
  private final Map<JsonPointer, String> flagsByKey = new LinkedHashMap<>();

  private CliConfig(ObjectNode root) {
    this.root = root;
  }

  static CliConfig empty() {
    return new CliConfig(NODES.objectNode());
  }

  /// Starts from the file at `path`, if any. Its mistakes are reported even where a flag replaces
  /// the value.
  static CliConfig read(@Nullable String path) {
    if (path == null) {
      return empty();
    }
    var raw = CliIo.read(Path.of(path), "config file");
    try {
      ConversionOptions.fromJson(raw);
    } catch (AdfException invalid) {
      throw CliException.usage("--config: " + invalid.diagnostics().getFirst().message());
    }
    return raw.isBlank()
        ? empty()
        : new CliConfig((ObjectNode) CliJson.parse(raw, "--config", path));
  }

  /// Sets the value at `key`, a JSON Pointer into the configuration, unless the flag is absent.
  void set(String flag, String key, @Nullable String value) {
    if (value != null) {
      set(flag, key, NODES.stringNode(value));
    }
  }

  /// Turns the option at `key` on when its flag is given. No flag turns one off.
  void enable(String flag, String key, boolean given) {
    if (given) {
      set(flag, key, NODES.booleanNode(true));
    }
  }

  /// Sets the value at `key` to the JSON of the file at `path`, unless the flag is absent.
  void setFromFile(String flag, String key, @Nullable String path) {
    if (path != null) {
      set(flag, key, CliJson.parse(CliIo.read(Path.of(path), flag + " file"), flag, path));
    }
  }

  private void set(String flag, String key, JsonNode value) {
    var pointer = JsonPointer.compile(key);
    root.withObject(pointer.head()).set(pointer.last().getMatchingProperty(), value);
    flagsByKey.put(pointer, flag);
  }

  /// Warns on stderr about each value that inserts Markdown as it is, from a flag or the file.
  void warnVerbatim() {
    for (var name : List.of("excerpts", "extensions")) {
      var key = JsonPointer.compile("/resolvers/" + name);
      if (!root.at(key).isEmpty()) {
        System.err.println(
            "warning: "
                + flagsByKey.getOrDefault(key, "--config resolvers." + name)
                + " content is emitted verbatim and not HTML-sanitized; use only trusted files");
      }
    }
  }

  ConversionOptions options() {
    try {
      return ConversionOptions.fromJson(CliJson.write(root, false));
    } catch (AdfException invalid) {
      var diagnostic = invalid.diagnostics().getFirst();
      var flag = flagOf(JsonPointer.compile(diagnostic.path()));
      throw CliException.usage(flag + ": " + diagnostic.message());
    }
  }

  // What no flag set comes from the file.
  private String flagOf(JsonPointer path) {
    for (var entry : flagsByKey.entrySet()) {
      if (path.startsWith(entry.getKey())) {
        return entry.getValue();
      }
    }
    return "--config";
  }
}
