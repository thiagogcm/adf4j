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
import dev.nthings.adf4j.internal.json.JsonReader;
import dev.nthings.adf4j.internal.parser.AdfParsingService;
import dev.nthings.adf4j.internal.writer.AdfJsonWriter;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.ValidationResult;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.JsonNodeFactory;

/// Validates against the bundled ADF schema. {@link #validate(String)} checks the original JSON.
/// {@link #validate(AdfDocument)} checks the document's serialized form.
public final class AdfValidation {
  private static final JsonNodeFactory NODES = JsonNodeFactory.instance;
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
    Objects.requireNonNull(document, "document");
    var tree = AdfJsonWriter.tree(document);
    // Only the round trip through JSON gives the INVALID_JSON diagnostic with its position.
    return JsonReader.isTooDeep(tree)
        ? validate(AdfJson.write(document))
        : schemaViolations(toJsonNode(tree));
  }

  private static ValidationResult validate(AdfParsingService.Tree tree) {
    var root = tree.root();
    return root == null
        ? new Results.Validated(tree.diagnostics())
        : schemaViolations(toJsonNode(root));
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

  // Direct plain-value -> JsonNode conversion, avoiding Jackson's TokenBuffer round-trip.
  private static JsonNode toJsonNode(@Nullable Object value) {
    return switch (value) {
      case Map<?, ?> map -> {
        var object = NODES.objectNode();
        for (var entry : map.entrySet()) {
          object.set((String) entry.getKey(), toJsonNode(entry.getValue()));
        }
        yield object;
      }
      case List<?> list -> {
        var array = NODES.arrayNode(list.size());
        for (var element : list) {
          array.add(toJsonNode(element));
        }
        yield array;
      }
      case String text -> NODES.stringNode(text);
      case Boolean flag -> NODES.booleanNode(flag);
      case Long number -> NODES.numberNode(number);
      case Integer number -> NODES.numberNode(number);
      case Double number -> NODES.numberNode(number);
      case BigInteger number -> NODES.numberNode(number);
      case BigDecimal number -> NODES.numberNode(number);
      case null -> NODES.nullNode();
      default -> JsonMapper.shared().valueToTree(value);
    };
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
