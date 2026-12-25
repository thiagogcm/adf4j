package dev.nthings.adf4j.validation;

import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SchemaRegistryConfig;
import com.networknt.schema.dialect.Dialect;
import com.networknt.schema.dialect.Dialects;
import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.internal.DiagnosticRecord;
import dev.nthings.adf4j.internal.Results;
import dev.nthings.adf4j.internal.parser.AdfParsingService;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.ValidationResult;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Locale;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/// Validates against the bundled ADF schema. {@link #validate(String)} checks the original JSON.
/// {@link #validate(AdfDocument)} checks the document's serialized form.
public final class AdfValidation {
  private static final Schema SCHEMA = schema();

  private AdfValidation() {}

  /// Returns parse errors when the JSON or root is unusable, null or blank included, and schema
  /// violations otherwise.
  public static ValidationResult validate(@Nullable String json) {
    return validate(AdfParsingService.readTree(json));
  }

  /// Returns the schema violations of the JSON that `document` writes, or `INVALID_JSON` when it is
  /// nested too deeply to be read back.
  public static ValidationResult validate(AdfDocument document) {
    return validate(AdfJson.write(document));
  }

  private static ValidationResult validate(AdfParsingService.Tree tree) {
    var root = tree.root();
    return root == null
        ? new Results.Validated(tree.diagnostics())
        : schemaViolations(JsonMapper.shared().valueToTree(root));
  }

  private static ValidationResult schemaViolations(JsonNode root) {
    var diagnostics =
        SCHEMA.validate(root).stream()
            .<Diagnostic>map(
                error ->
                    DiagnosticRecord.of(
                            Diagnostic.Code.SCHEMA_VIOLATION,
                            error.getInstanceLocation().toString(),
                            error.getMessage())
                        .withDetail("keyword", error.getKeyword()))
            .distinct()
            .toList();
    return new Results.Validated(diagnostics);
  }

  /// Returns the parsed document; throws AdfException on parse errors or schema violations in the
  /// original JSON.
  public static AdfDocument requireValid(@Nullable String json) {
    var tree = AdfParsingService.readTree(json);
    validate(tree).requireSuccess();
    return AdfParsingService.parse(tree).requireDocument();
  }

  /// Returns `document`; throws AdfException on schema violations.
  public static AdfDocument requireValid(AdfDocument document) {
    validate(document).requireSuccess();
    return document;
  }

  private static Schema schema() {
    try (var stream =
        Objects.requireNonNull(AdfValidation.class.getResourceAsStream("adf-schema.json"))) {
      var root = JsonMapper.shared().readTree(stream);
      var dialect = Dialect.builder(Dialects.getDraft4()).keyword(new TypedAnyOf(root)).build();
      // Without a locale, the library translates its messages to the default one of the JVM.
      var config = SchemaRegistryConfig.builder().locale(Locale.ENGLISH).build();
      return SchemaRegistry.withDialect(dialect, registry -> registry.schemaRegistryConfig(config))
          .getSchema(root);
    } catch (IOException error) {
      throw new UncheckedIOException(error);
    }
  }
}
