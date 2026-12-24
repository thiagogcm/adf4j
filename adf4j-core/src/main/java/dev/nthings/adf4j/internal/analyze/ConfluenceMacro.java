package dev.nthings.adf4j.internal.analyze;

import dev.nthings.adf4j.ast.AdfExtension;
import dev.nthings.adf4j.ast.Attributes;
import dev.nthings.adf4j.ast.Media;
import dev.nthings.adf4j.internal.AdfText;
import dev.nthings.adf4j.internal.Strings;
import dev.nthings.adf4j.metadata.ExcerptIncludeReference;
import dev.nthings.adf4j.metadata.PageTreeMacro;
import dev.nthings.adf4j.metadata.PageTreeReference;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// Meaning of an extension node, from its type, key, and parameters. The one place macro
/// parameters are normalized. A `label` is what the macro shows without its data, unescaped, and
/// heading slugs use it too. Render and metadata use different subsets; render checks custom
/// renderers before classifying.
public sealed interface ConfluenceMacro {

  /// The media node equivalent to an editor-migration `inline-media-image` macro.
  record InlineMediaImage(Media media) implements ConfluenceMacro {}

  /// The modern chart app (`com.atlassian.chart`), with any key.
  record Chart(@Nullable String title) implements ConfluenceMacro {
    public String label() {
      return AdfText.labelled("Chart", title);
    }
  }

  record PageTree(PageTreeReference reference) implements ConfluenceMacro {}

  record Toc(TocLevelRange range) implements ConfluenceMacro {}

  /// The `anchor` macro; `id` is non-blank, or `null` when the macro carries none. `legacyId`, if
  /// any, is what the links of a page from the old editor call it.
  record Anchor(@Nullable String id, @Nullable String legacyId) implements ConfluenceMacro {}

  /// The `iframe` macro; `src` is non-blank, or `null` when the macro carries none.
  record Iframe(@Nullable String src) implements ConfluenceMacro {
    public static final String LABEL = "Embedded content";
  }

  /// The `viewpdf` macro. The file id and name it carries are each non-blank or `null`.
  record ViewPdf(@Nullable String fileId, @Nullable String name) implements ConfluenceMacro {
    public String label() {
      return AdfText.labelled("PDF", name);
    }
  }

  /// Legacy `chart` or `chart:*`, whose data table is its body. Without a body the data is lost.
  record LegacyChart(@Nullable String title) implements ConfluenceMacro {
    public String label() {
      return AdfText.labelled("Chart", title);
    }
  }

  /// The `excerpt-include` macro with a source page.
  record ExcerptInclude(ExcerptIncludeReference reference) implements ConfluenceMacro {
    public String label() {
      var name = reference.excerptName();
      var page = reference.page();
      return "Excerpt include: " + (name == null ? page : page + " / " + name);
    }
  }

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
      @Nullable String key, Map<String, String> params, Attributes parameters) {
    return switch (key) {
      case "pagetree" -> new PageTree(new PageTreeReference(PageTreeMacro.PAGETREE, params));
      case "children" -> new PageTree(new PageTreeReference(PageTreeMacro.CHILDREN, params));
      case "toc" -> new Toc(TocLevelRange.of(params));
      case "anchor" -> {
        var legacyId = Strings.trimToNull(params.get("legacyAnchorId"));
        yield new Anchor(Strings.firstNonBlankStripped(params.get(""), legacyId), legacyId);
      }
      case "iframe" -> new Iframe(Strings.trimToNull(params.get("src")));
      case "viewpdf" ->
          new ViewPdf(
              Strings.firstNonBlankStripped(
                  params.get("fileId"), params.get("id"), params.get("attachmentId")),
              Strings.trimToNull(params.get("name")));
      case "excerpt-include" -> excerptInclude(params);
      case "attachments" -> new Attachments();
      case "excerpt" -> new Excerpt(Strings.trimToNull(params.get("name")));
      case String name when name.equals("chart") || name.startsWith("chart:") ->
          new LegacyChart(chartTitle(params, parameters));
      case null, default -> new Other();
    };
  }

  // Legacy charts keep the title in the `title` macro param. Modern charts nest it, then fall back
  // to `extensionTitle`.
  private static @Nullable String chartTitle(Map<String, String> params, Attributes parameters) {
    var nested =
        parameters
            .object("chartGroup")
            .object("customizeTab")
            .object("titlesField")
            .string("chartTitle");
    return Strings.firstNonBlankStripped(
        params.get("title"), nested, parameters.string("extensionTitle"));
  }

  // The source page is the macro's unnamed default parameter.
  private static ConfluenceMacro excerptInclude(Map<String, String> params) {
    var page = Strings.trimToNull(params.get(""));
    if (page == null) {
      return new Other();
    }
    var named = new LinkedHashMap<>(params);
    named.remove("");
    return new ExcerptInclude(new ExcerptIncludeReference(page, named));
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
