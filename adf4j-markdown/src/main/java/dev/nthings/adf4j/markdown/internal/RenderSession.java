package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.internal.AttachmentInventory;
import dev.nthings.adf4j.internal.analyze.HeadingOutline;
import dev.nthings.adf4j.internal.render.RenderEnvironment;
import dev.nthings.adf4j.internal.render.RenderEvents;
import dev.nthings.adf4j.internal.resource.ResourceResolver;
import dev.nthings.adf4j.markdown.ExtensionRenderer;
import dev.nthings.adf4j.markdown.MarkdownOptions;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import java.util.List;

/// Per-render Markdown state wrapping the shared {@link RenderEnvironment} with Markdown policy,
/// custom extension renderers, and the escaping writer.
record RenderSession(
    RenderEnvironment environment,
    MarkdownOptions markdown,
    List<ExtensionRenderer> extensionRenderers,
    MarkdownWriter writer) {

  static RenderSession from(
      RenderEnvironment environment,
      MarkdownOptions markdown,
      List<ExtensionRenderer> extensionRenderers) {
    return new RenderSession(
        environment,
        markdown,
        extensionRenderers,
        new MarkdownWriter(markdown.escapeParentheses()));
  }

  HeadingOutline headingOutline() {
    return environment.headingOutline();
  }

  UnknownNodePolicy unknownNodePolicy() {
    return environment.unknownNodePolicy();
  }

  AttachmentInventory attachments() {
    return environment.attachments();
  }

  ResourceResolver resources() {
    return environment.resources();
  }

  RenderEvents events() {
    return environment.events();
  }
}
