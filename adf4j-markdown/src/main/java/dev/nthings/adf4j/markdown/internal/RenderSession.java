package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.internal.AttachmentInventory;
import dev.nthings.adf4j.internal.analyze.HeadingOutline;
import dev.nthings.adf4j.internal.render.RenderEnvironment;
import dev.nthings.adf4j.internal.render.RenderEvents;
import dev.nthings.adf4j.internal.resource.ResourceResolver;
import dev.nthings.adf4j.options.UnknownNodePolicy;

/// Per-render Markdown state wrapping the shared {@link RenderEnvironment} with Markdown policy and
/// the extension renderers.
record RenderSession(
    RenderEnvironment environment, MarkdownOptions markdown, ExtensionRenderers extensions) {

  private static final MarkdownWriter PLAIN_WRITER = new MarkdownWriter(false);
  private static final MarkdownWriter PAREN_WRITER = new MarkdownWriter(true);

  MarkdownWriter writer() {
    return markdown.escapeParentheses() ? PAREN_WRITER : PLAIN_WRITER;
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
