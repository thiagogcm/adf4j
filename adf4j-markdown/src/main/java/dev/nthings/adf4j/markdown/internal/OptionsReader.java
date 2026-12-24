package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.markdown.ConversionOptions;
import dev.nthings.adf4j.markdown.TableFallback;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/// Reads the portable configuration that `conversion-options.schema.json` describes.
public final class OptionsReader {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private OptionsReader() {}

  /// Null or blank input means defaults. Malformed JSON, unknown keys or wrong types throw an
  /// `AdfException` with one `INVALID_OPTIONS` diagnostic at the value to fix.
  public static ConversionOptions read(@Nullable String json) {
    if (json == null || json.isBlank()) {
      return ConversionOptionsRecord.DEFAULTS;
    }
    try {
      return options(OptionValue.root(JSON.readTree(json)));
    } catch (JacksonException malformed) {
      throw OptionValue.invalid("", malformed.getOriginalMessage(), malformed);
    }
  }

  private static ConversionOptions options(OptionValue root) {
    var defaults = ConversionOptionsRecord.DEFAULTS;
    var object = root.object("$schema", "unknownNodes", "markdown", "context");
    object.read("$schema", null, OptionValue::string);
    return new ConversionOptionsRecord(
        object.read(
            "unknownNodes",
            defaults.unknownNodes(),
            value -> value.constant(UnknownNodePolicy.values())),
        object.read("markdown", defaults.markdown(), OptionsReader::markdown),
        object.read("context", defaults.context(), OptionsReader::context));
  }

  private static MarkdownOptionsRecord markdown(OptionValue value) {
    var defaults = MarkdownOptionsRecord.DEFAULTS;
    var object =
        value.object(
            "tableFallback",
            "imageSizeAttributes",
            "htmlVisualMarks",
            "collapseHardBreaks",
            "escapeParentheses");
    return new MarkdownOptionsRecord(
        object.read("imageSizeAttributes", defaults.imageSizeAttributes(), OptionValue::bool),
        object.read(
            "tableFallback",
            defaults.tableFallback(),
            fallback -> fallback.constant(TableFallback.values())),
        object.read("htmlVisualMarks", defaults.htmlVisualMarks(), OptionValue::bool),
        object.read("collapseHardBreaks", defaults.collapseHardBreaks(), OptionValue::bool),
        object.read("escapeParentheses", defaults.escapeParentheses(), OptionValue::bool));
  }

  private static DocumentContext context(OptionValue value) {
    var object = value.object("title", "attachments");
    return DocumentContext.of(
        object.read("title", null, OptionValue::string),
        object.read(
            "attachments", null, inventory -> inventory.elements(OptionsReader::attachment)));
  }

  private static AttachmentEntry attachment(OptionValue value) {
    var object = value.object("fileId", "title", "mediaType", "downloadUrl");
    return AttachmentEntry.of(object.required("fileId").text())
        .withTitle(object.read("title", null, OptionValue::string))
        .withMediaType(object.read("mediaType", null, OptionValue::string))
        .withDownloadUrl(object.read("downloadUrl", null, OptionValue::string));
  }
}
