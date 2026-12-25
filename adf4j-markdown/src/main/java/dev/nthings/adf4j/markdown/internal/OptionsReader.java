package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.internal.DiagnosticRecord;
import dev.nthings.adf4j.internal.Strings;
import dev.nthings.adf4j.markdown.ConversionOptions;
import dev.nthings.adf4j.markdown.TableFallback;
import dev.nthings.adf4j.metadata.PageTreeMacro;
import dev.nthings.adf4j.metadata.PageTreeReference;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.options.PageTreeEntry;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import dev.nthings.adf4j.result.AdfException;
import dev.nthings.adf4j.result.Diagnostic;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/// Reads the portable configuration that `conversion-options.schema.json` describes.
public final class OptionsReader {
  private static final JsonMapper JSON = JsonMapper.shared();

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
      throw new AdfException(
          List.of(
              DiagnosticRecord.unreadableJson(
                  Diagnostic.Code.INVALID_OPTIONS,
                  "Invalid configuration: not readable as JSON",
                  malformed)));
    }
  }

  private static ConversionOptions options(OptionValue root) {
    var defaults = ConversionOptionsRecord.DEFAULTS;
    var object = root.object("$schema", "unknownNodes", "markdown", "resolvers", "context");
    object.read("$schema", null, OptionValue::string);
    return new ConversionOptionsRecord(
        object.read(
            "unknownNodes",
            defaults.unknownNodes(),
            value -> value.constant(UnknownNodePolicy.values())),
        object.read("markdown", defaults.markdown(), OptionsReader::markdown),
        object.read("resolvers", defaults.resolvers(), OptionsReader::resolvers),
        object.read("context", defaults.context(), OptionsReader::context));
  }

  private static MarkdownOptions markdown(OptionValue value) {
    var defaults = MarkdownOptions.DEFAULTS;
    var object =
        value.object(
            "tableFallback",
            "imageSizeAttributes",
            "htmlVisualMarks",
            "collapseHardBreaks",
            "escapeParentheses");
    return new MarkdownOptions(
        object.read("imageSizeAttributes", defaults.imageSizeAttributes(), OptionValue::bool),
        object.read(
            "tableFallback",
            defaults.tableFallback(),
            fallback -> fallback.constant(TableFallback.values())),
        object.read("htmlVisualMarks", defaults.htmlVisualMarks(), OptionValue::bool),
        object.read("collapseHardBreaks", defaults.collapseHardBreaks(), OptionValue::bool),
        object.read("escapeParentheses", defaults.escapeParentheses(), OptionValue::bool));
  }

  private static ConfiguredResolvers resolvers(OptionValue value) {
    var defaults = ConfiguredResolvers.NONE;
    var object =
        value.object("files", "pageLinks", "pageIds", "pageTrees", "excerpts", "extensions");
    return new ConfiguredResolvers(
        object.read("files", defaults.files(), OptionsReader::files),
        object.read("pageLinks", defaults.pageLinks(), OptionsReader::pageLinks),
        object.read("pageIds", defaults.pageIds(), list -> list.elements(OptionsReader::pageId)),
        object.read(
            "pageTrees", defaults.pageTrees(), list -> list.elements(OptionsReader::pageTree)),
        object.read("excerpts", defaults.excerpts(), list -> list.elements(OptionsReader::excerpt)),
        object.read(
            "extensions", defaults.extensions(), list -> list.elements(OptionsReader::extension)));
  }

  private static ConfiguredResolvers.Files files(OptionValue value) {
    var defaults = ConfiguredResolvers.Files.NONE;
    var object = value.object("media", "attachments");
    return new ConfiguredResolvers.Files(
        object.read("media", defaults.media(), media -> urls(media, "id", "collection", "localId")),
        object.read(
            "attachments",
            defaults.attachments(),
            attachments -> urls(attachments, "fileId", "title")));
  }

  private static ConfiguredResolvers.PageLinks pageLinks(OptionValue value) {
    var object = value.object("urls", "template", "titles");
    return new ConfiguredResolvers.PageLinks(
        lookup(object, "pageId"),
        object.read("titles", Map.of(), titles -> titles.entries(OptionValue::string)));
  }

  private static UrlLookup urls(OptionValue value, String... placeholders) {
    return lookup(value.object("urls", "template"), placeholders);
  }

  private static UrlLookup lookup(OptionValue object, String... placeholders) {
    return new UrlLookup(
        object.read("urls", Map.of(), urls -> urls.entries(OptionValue::string)),
        object.read("template", null, template -> template.template(placeholders)));
  }

  private static ConfiguredResolvers.PageId pageId(OptionValue value) {
    var object = value.object("spaceKey", "title", "pageId");
    return new ConfiguredResolvers.PageId(
        object.required("spaceKey").text().strip(),
        object.required("title").text().strip(),
        object.required("pageId").text());
  }

  private static ConfiguredResolvers.PageTree pageTree(OptionValue value) {
    var object = value.object("macro", "root", "entries");
    var macro = object.required("macro").constant(PageTreeMacro.values());
    var root = Strings.trimToNull(object.read("root", null, OptionValue::string));
    return new ConfiguredResolvers.PageTree(
        macro,
        root == null ? new PageTreeReference(macro, Map.of()).root() : root,
        object.required("entries").elements(OptionsReader::pageTreeEntry));
  }

  private static PageTreeEntry pageTreeEntry(OptionValue value) {
    var object = value.object("depth", "title", "pageId");
    return PageTreeEntry.of(
            object.read("depth", 0, OptionValue::count), object.required("title").string())
        .withPageId(object.read("pageId", null, OptionValue::string));
  }

  private static ConfiguredResolvers.Excerpt excerpt(OptionValue value) {
    var object = value.object("page", "excerptName", "markdown");
    return new ConfiguredResolvers.Excerpt(
        object.required("page").text().strip(),
        Strings.trimToNull(object.read("excerptName", null, OptionValue::string)),
        object.required("markdown").string());
  }

  private static ConfiguredResolvers.Extension extension(OptionValue value) {
    var object = value.object("extensionType", "extensionKey", "template");
    return new ConfiguredResolvers.Extension(
        object.read("extensionType", null, OptionValue::string),
        object.required("extensionKey").text(),
        object.required("template").string());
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
