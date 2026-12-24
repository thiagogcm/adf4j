package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.markdown.ConversionOptions;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.options.UnknownNodePolicy;

/// The only {@link ConversionOptions}.
public record ConversionOptionsRecord(
    UnknownNodePolicy unknownNodes,
    MarkdownOptionsRecord markdown,
    ConfiguredResolvers resolvers,
    DocumentContext context)
    implements ConversionOptions {

  public static final ConversionOptionsRecord DEFAULTS =
      new ConversionOptionsRecord(
          UnknownNodePolicy.PLACEHOLDER,
          MarkdownOptionsRecord.DEFAULTS,
          ConfiguredResolvers.NONE,
          DocumentContext.empty());
}
