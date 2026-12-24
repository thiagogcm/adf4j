package dev.nthings.adf4j.validation;

import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SchemaRegistryConfig;
import com.networknt.schema.dialect.Dialect;
import com.networknt.schema.dialect.Dialects;
import com.networknt.schema.path.NodePath;
import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.internal.DiagnosticRecord;
import dev.nthings.adf4j.internal.Results;
import dev.nthings.adf4j.internal.Strings;
import dev.nthings.adf4j.internal.parser.AdfParsingService;
import dev.nthings.adf4j.internal.writer.AdfJsonWriter;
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
  private static final AdfParsingService PARSER = AdfParsingService.createDefault();
  private static final AdfJsonWriter WRITER = AdfJsonWriter.createDefault();

  private AdfValidation() {}

  /// Returns parse errors when the JSON or root is unusable, null or blank included, and schema
  /// violations otherwise.
  public static ValidationResult validate(@Nullable String json) {
    return validate(PARSER.readTree(json));
  }

  /// Returns the schema violations of the JSON that `document` writes.
  public static ValidationResult validate(AdfDocument document) {
    return schemaViolations(WRITER.tree(Objects.requireNonNull(document, "document")));
  }

  private static ValidationResult validate(AdfParsingService.Tree tree) {
    var root = tree.root();
    return root == null ? new Results.Validated(tree.diagnostics()) : schemaViolations(root);
  }

  private static ValidationResult schemaViolations(JsonNode root) {
    var diagnostics =
        SCHEMA.validate(root).stream()
            .<Diagnostic>map(
                error ->
                    DiagnosticRecord.of(
                            Diagnostic.Code.SCHEMA_VIOLATION,
                            pointer(error.getInstanceLocation()),
                            error.getMessage())
                        .withDetail("keyword", error.getKeyword()))
            .distinct()
            .toList();
    return new Results.Validated(diagnostics);
  }

  /// Returns the parsed document; throws AdfException on parse errors or schema violations in the
  /// original JSON.
  public static AdfDocument requireValid(@Nullable String json) {
    var tree = PARSER.readTree(json);
    validate(tree).requireSuccess();
    return PARSER.parse(tree).requireDocument();
  }

  /// Returns `document`; throws AdfException on schema violations.
  public static AdfDocument requireValid(AdfDocument document) {
    validate(document).requireSuccess();
    return document;
  }

  private static String pointer(NodePath path) {
    var result = new StringBuilder();
    for (var i = 0; i < path.getNameCount(); i++) {
      result.append('/').append(Strings.pointerToken(String.valueOf(path.getElement(i))));
    }
    return result.toString();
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
