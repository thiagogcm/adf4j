package com.example.markdown;

import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.ConversionOptions;
import dev.nthings.adf4j.markdown.MarkdownResult;

/// Exports pages with the settings of a configuration file and a callback for its own macro.
final class PageExporter {

  private final ConversionOptions options;
  private final AdfToMarkdown converter;

  PageExporter(String configuration) {
    options = ConversionOptions.fromJson(configuration);
    converter =
        options.toBuilder()
            .resolvers(
                r ->
                    r.extensions(
                        (extension, context) ->
                            "badge".equals(extension.extensionKey())
                                ? "**" + context.escape("[new]") + "**"
                                : null))
            .build();
  }

  MarkdownResult export(String page) {
    return converter.convert(AdfJson.parse(page), options.context());
  }
}
