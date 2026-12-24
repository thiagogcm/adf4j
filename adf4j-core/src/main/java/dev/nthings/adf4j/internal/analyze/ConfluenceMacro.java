package dev.nthings.adf4j.internal.analyze;

import dev.nthings.adf4j.ast.AdfExtension;
import dev.nthings.adf4j.ast.Attributes;
import dev.nthings.adf4j.ast.MacroParams;
import dev.nthings.adf4j.ast.Media;
import dev.nthings.adf4j.internal.Strings;
import dev.nthings.adf4j.metadata.ExcerptIncludeReference;
import dev.nthings.adf4j.metadata.PageTreeMacro;
import dev.nthings.adf4j.metadata.PageTreeReference;
import java.util.LinkedHashMap;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// Meaning of an extension node, from its type, key, and parameters. The one place macro
/// parameters are normalized. Render and metadata use different subsets; render checks custom
/// renderers before classifying.
public sealed interface ConfluenceMacro {

  /// The media node equivalent to an editor-migration `inline-media-image` macro.
  record InlineMediaImage(Media media) implements ConfluenceMacro {}

  /// The modern chart app (`com.atlassian.chart`), with any key.
  record Chart(@Nullable String title) implements ConfluenceMacro {}

  record PageTree(PageTreeReference reference) implements ConfluenceMacro {}

  record Toc(TocLevelRange range) implements ConfluenceMacro {}

  /// The `anchor` macro; `id` is non-blank, or `null` when the macro carries none.
  record Anchor(@Nullable String id) implements ConfluenceMacro {}

  /// The `iframe` macro; `src` is non-blank, or `null` when the macro carries none.
  record Iframe(@Nullable String src) implements ConfluenceMacro {}

  /// The `viewpdf` macro. The file id and name it carries are each non-blank or `null`.
  record ViewPdf(@Nullable String fileId, @Nullable String name) implements ConfluenceMacro {}

  /// Legacy `chart` or `chart:*`, whose data table is its body. Without a body the data is lost.
  record LegacyChart(@Nullable String title) implements ConfluenceMacro {}

  /// The `excerpt-include` macro with a source page.
  record ExcerptInclude(ExcerptIncludeReference reference) implements ConfluenceMacro {}

  record Attachments() implements ConfluenceMacro {}

  /// The `excerpt` macro; `name` is `null` for the unnamed excerpt.
  record Excerpt(@Nullable String name) implements ConfluenceMacro {}

  /// Anything else, including an `excerpt-include` with no source page and an `inline-media-image`
  /// with no media id.
  record Other() implements ConfluenceMacro {}

  static ConfluenceMacro of(AdfExtension extension) {
    return switch (extension.extensionType()) {
      case "com.atlassian.confluence.macro.core" ->
          macro(extension.extensionKey(), extension.macroParams(), extension.parameters());
      case "com.atlassian.chart" ->
          new Chart(chartTitle(extension.macroParams(), extension.parameters()));
      case "com.atlassian.confluence.migration" ->
          "inline-media-image".equals(extension.extensionKey())
              ? inlineMediaImage(extension.parameters())
              : new Other();
      case null, default -> new Other();
    };
  }

  private static ConfluenceMacro macro(
      @Nullable String key, MacroParams params, Attributes parameters) {
    return switch (key) {
      case "pagetree" ->
          new PageTree(
              new PageTreeReference(
                  PageTreeMacro.PAGETREE, rootParam(params, "root"), params.values()));
      case "children" ->
          new PageTree(
              new PageTreeReference(
                  PageTreeMacro.CHILDREN, rootParam(params, "page"), params.values()));
      case "toc" -> new Toc(TocLevelRange.of(params));
      case "anchor" ->
          new Anchor(
              Strings.firstNonBlankStripped(params.value(""), params.value("legacyAnchorId")));
      case "iframe" -> new Iframe(Strings.trimToNull(params.value("src")));
      case "viewpdf" ->
          new ViewPdf(
              Strings.firstNonBlankStripped(
                  params.value("fileId"), params.value("id"), params.value("attachmentId")),
              Strings.trimToNull(params.value("name")));
      case "excerpt-include" -> excerptInclude(params);
      case "attachments" -> new Attachments();
      case "excerpt" -> new Excerpt(Strings.trimToNull(params.value("name")));
      case String name when name.equals("chart") || name.startsWith("chart:") ->
          new LegacyChart(chartTitle(params, parameters));
      case null, default -> new Other();
    };
  }

  // Legacy charts keep the title in the `title` macro param. Modern charts nest it, then fall back
  // to `extensionTitle`.
  private static @Nullable String chartTitle(MacroParams params, Attributes parameters) {
    var nested =
        parameters
            .object("chartGroup")
            .object("customizeTab")
            .object("titlesField")
            .string("chartTitle");
    return Strings.firstNonBlankStripped(
        params.value("title"), nested, parameters.string("extensionTitle"));
  }

  // A macro root parameter (trimmed), or null for a blank or "@keyword" root.
  private static @Nullable String rootParam(MacroParams params, String name) {
    var trimmed = Strings.trimToNull(params.value(name));
    return trimmed == null || trimmed.startsWith("@") ? null : trimmed;
  }

  // The source page is the macro's unnamed default parameter.
  private static ConfluenceMacro excerptInclude(MacroParams params) {
    var page = Strings.trimToNull(params.value(""));
    if (page == null) {
      return new Other();
    }
    var name = Strings.trimToNull(params.value("name"));
    var named = new LinkedHashMap<>(params.values());
    named.remove("");
    return new ExcerptInclude(new ExcerptIncludeReference(page, name, named));
  }

  // Migration macros keep the media identity under `parameters`, not `macroParams`. It always
  // wraps an image; the media type is `image`.
  private static ConfluenceMacro inlineMediaImage(Attributes parameters) {
    var id = Strings.trimToNull(parameters.text("id"));
    if (id == null) {
      return new Other();
    }
    var attrs = new LinkedHashMap<String, Object>();
    attrs.put("type", "file");
    attrs.put("mediaType", "image");
    attrs.put("id", id);
    for (var key : List.of("collection", "alt", "width", "height")) {
      var value = Strings.trimToNull(parameters.text(key));
      if (value != null) {
        attrs.put(key, value);
      }
    }
    return new InlineMediaImage(new Media(new Attributes(attrs), List.of()));
  }
}
