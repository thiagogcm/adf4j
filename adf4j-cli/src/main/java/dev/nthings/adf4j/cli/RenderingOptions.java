package dev.nthings.adf4j.cli;

import java.util.Locale;
import org.aesh.command.option.Option;
import org.jspecify.annotations.Nullable;

/// Rendering options of `convert`, via `@Mixin`.
final class RenderingOptions {

  @Option(
      name = "config",
      description = "Portable conversion configuration JSON; explicit flags override its values")
  @Nullable String config;

  @Option(shortName = 't', name = "title", description = "Prepend TITLE as a level-1 (#) heading")
  @Nullable String title;

  @Option(
      shortName = 'c',
      name = "collapse-hard-breaks",
      hasValue = false,
      description = "Render hard breaks as soft breaks")
  boolean collapseHardBreaks;

  @Option(
      shortName = 'p',
      name = "escape-parentheses",
      hasValue = false,
      description = "Backslash-escape literal ( and )")
  boolean escapeParentheses;

  @Option(
      name = "image-size",
      hasValue = false,
      description = "Emit non-GFM image {width= height=} attributes")
  boolean imageSize;

  @Option(
      name = "html-visual-marks",
      hasValue = false,
      description = "Keep visual-only marks as inline <span style>")
  boolean htmlVisualMarks;

  @Option(
      name = "unknown-nodes",
      description = "How to render unknown nodes (default: placeholder)",
      allowedValues = {"placeholder", "skip", "fail", "preserve-raw"})
  @Nullable String unknownNodes;

  @Option(
      name = "table-fallback",
      description = "Table shape for non-GFM tables (default: gfm-empty-header)",
      allowedValues = {"gfm-promote-first-row", "gfm-empty-header", "html"})
  @Nullable String tableFallback;

  void applyTo(CliConfig config) {
    config.set("--title", "/context/title", title);
    config.enable("--collapse-hard-breaks", "/markdown/collapseHardBreaks", collapseHardBreaks);
    config.enable("--escape-parentheses", "/markdown/escapeParentheses", escapeParentheses);
    config.enable("--image-size", "/markdown/imageSizeAttributes", imageSize);
    config.enable("--html-visual-marks", "/markdown/htmlVisualMarks", htmlVisualMarks);
    config.set("--unknown-nodes", "/unknownNodes", constantName(unknownNodes));
    config.set("--table-fallback", "/markdown/tableFallback", constantName(tableFallback));
  }

  // `preserve-raw` stands for the constant `PRESERVE_RAW`.
  private static @Nullable String constantName(@Nullable String value) {
    return value == null ? null : value.toUpperCase(Locale.ROOT).replace('-', '_');
  }
}
