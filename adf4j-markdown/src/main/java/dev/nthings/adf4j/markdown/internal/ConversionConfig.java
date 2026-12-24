package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.internal.DiagnosticRecord;
import dev.nthings.adf4j.internal.Strings;
import dev.nthings.adf4j.markdown.ConversionOptions;
import dev.nthings.adf4j.markdown.TableFallback;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import dev.nthings.adf4j.result.AdfException;
import dev.nthings.adf4j.result.Diagnostic;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/// Portable configuration shared by CLI and WASM. Callbacks stay Java-only.
public final class ConversionConfig {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private ConversionConfig() {}

  /// Null or blank input means defaults. Malformed JSON, unknown keys or wrong types throw an
  /// {@link AdfException} with one `INVALID_OPTIONS` diagnostic.
  public static ConversionOptions read(@Nullable String json) {
    if (json == null || json.isBlank()) {
      return ConversionOptions.defaults();
    }
    try {
      return parse(JSON.readTree(json));
    } catch (JacksonException invalid) {
      throw invalid(invalid.getOriginalMessage(), invalid);
    } catch (IllegalArgumentException invalid) {
      throw invalid(invalid.getMessage(), invalid);
    }
  }

  private static AdfException invalid(@Nullable String detail, Exception cause) {
    return new AdfException(
        List.of(
            DiagnosticRecord.of(
                    Diagnostic.Code.INVALID_OPTIONS, "", "Invalid configuration: " + detail)
                .withCause(cause)));
  }

  private static ConversionOptions parse(JsonNode root) {
    object(root, Set.of("unknownNodePolicy", "markdown", "context"));
    var options = ConversionOptions.defaults();
    var unknownNodePolicy = root.get("unknownNodePolicy");
    if (unknownNodePolicy != null) {
      options =
          options.withUnknownNodePolicy(
              constant(UnknownNodePolicy.values(), unknownNodePolicy, "unknownNodePolicy"));
    }
    var markdown = root.get("markdown");
    if (markdown != null) {
      requireObject(markdown);
      for (var entry : markdown.properties()) {
        var key = entry.getKey();
        var value = entry.getValue();
        options =
            switch (key) {
              case "tableFallback" ->
                  options.withTableFallback(constant(TableFallback.values(), value, key));
              case "imageSizeAttributes" -> options.withImageSizeAttributes(bool(value, key));
              case "htmlVisualMarks" -> options.withHtmlVisualMarks(bool(value, key));
              case "collapseHardBreaks" -> options.withCollapseHardBreaks(bool(value, key));
              case "escapeParentheses" -> options.withEscapeParentheses(bool(value, key));
              default -> throw unknownKey(key);
            };
      }
    }
    var context = root.get("context");
    if (context != null) {
      object(context, Set.of("title", "attachments"));
      options = options.withDocumentTitle(string(context, "title"));
      var attachments = context.get("attachments");
      if (attachments != null) {
        if (!attachments.isArray()) {
          throw new IllegalArgumentException("attachments must be an array");
        }
        var entries = new ArrayList<AttachmentEntry>();
        for (var entry : attachments) {
          object(entry, Set.of("fileId", "title", "mediaType", "downloadUrl"));
          var id = string(entry, "fileId");
          if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("attachment fileId is required");
          }
          entries.add(
              AttachmentEntry.of(id)
                  .withTitle(string(entry, "title"))
                  .withMediaType(string(entry, "mediaType"))
                  .withDownloadUrl(string(entry, "downloadUrl")));
        }
        options = options.withAttachments(entries);
      }
    }
    return options;
  }

  private static void object(JsonNode node, Set<String> keys) {
    requireObject(node);
    for (var key : node.propertyNames()) {
      if (!keys.contains(key)) {
        throw unknownKey(key);
      }
    }
  }

  private static void requireObject(JsonNode node) {
    if (!node.isObject()) {
      throw new IllegalArgumentException("Expected a configuration object");
    }
  }

  private static IllegalArgumentException unknownKey(String key) {
    return new IllegalArgumentException("Unknown configuration key: " + key);
  }

  // Kebab-case names. Takes the constants, not the Class, to avoid reflection in native images.
  private static <E extends Enum<E>> E constant(E[] constants, JsonNode node, String key) {
    var value = requiredString(node, key);
    for (var constant : constants) {
      if (Strings.kebabCase(constant).equals(value)) {
        return constant;
      }
    }
    throw new IllegalArgumentException(
        key
            + " must be one of: "
            + Arrays.stream(constants).map(Strings::kebabCase).collect(Collectors.joining(", ")));
  }

  private static boolean bool(JsonNode node, String key) {
    if (!node.isBoolean()) {
      throw new IllegalArgumentException(key + " must be a boolean");
    }
    return node.asBoolean();
  }

  private static String requiredString(JsonNode node, String key) {
    if (!node.isString()) {
      throw new IllegalArgumentException(key + " must be a string");
    }
    return node.asString();
  }

  private static @Nullable String string(JsonNode node, String key) {
    var value = node.get(key);
    return value == null || value.isNull() ? null : requiredString(value, key);
  }
}
