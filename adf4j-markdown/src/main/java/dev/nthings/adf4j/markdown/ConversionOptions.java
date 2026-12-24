package dev.nthings.adf4j.markdown;

import dev.nthings.adf4j.internal.resource.ResourceResolvers;
import dev.nthings.adf4j.markdown.internal.ConversionOptionsRecord;
import dev.nthings.adf4j.markdown.internal.OptionsReader;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// The portable JSON configuration that the CLI and WASM also read. It holds converter options and
/// the context of one document:
///
/// ```java
/// var options = ConversionOptions.fromJson(configJson);
/// var converter = options.toBuilder().build();
/// var result = converter.convert(json, options.context());
/// ```
public sealed interface ConversionOptions permits ConversionOptionsRecord {

  /// The URL of the JSON Schema. A configuration can state it in `$schema`, for editors.
  String SCHEMA =
      "https://raw.githubusercontent.com/thiagogcm/adf4j/main/docs/schemas/v2/conversion-options.schema.json";

  /// Reads `{ $schema, unknownNodes, markdown, context }`. A key that is missing or `null` keeps
  /// its default, and so does everything when the input is null or blank. Invalid input throws
  /// `AdfException` with one `INVALID_OPTIONS` diagnostic, whose `path()` points into `json`.
  static ConversionOptions fromJson(@Nullable String json) {
    return OptionsReader.read(json);
  }

  UnknownNodePolicy unknownNodes();

  MarkdownOptions markdown();

  /// The document that `context` describes, to pass with its ADF.
  DocumentContext context();

  /// A converter builder that starts from these options. Resolvers exist only in Java, so add them
  /// here.
  default AdfToMarkdown.Builder toBuilder() {
    return switch (this) {
      case ConversionOptionsRecord options ->
          new AdfToMarkdown.Builder(
              options.unknownNodes(), options.markdown(), ResourceResolvers.none(), List.of());
    };
  }
}
