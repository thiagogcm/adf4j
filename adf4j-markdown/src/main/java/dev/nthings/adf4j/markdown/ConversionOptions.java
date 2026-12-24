package dev.nthings.adf4j.markdown;

import dev.nthings.adf4j.internal.resource.ResourceResolvers;
import dev.nthings.adf4j.markdown.internal.ConversionConfig;
import dev.nthings.adf4j.markdown.internal.ConversionOptionsRecord;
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

  /// Reads `{ unknownNodePolicy, markdown, context }`. A missing key keeps its default, and so does
  /// everything when the input is null or blank. Invalid input throws `AdfException` with one
  /// `INVALID_OPTIONS` diagnostic.
  static ConversionOptions fromJson(@Nullable String json) {
    return ConversionConfig.read(json);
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
