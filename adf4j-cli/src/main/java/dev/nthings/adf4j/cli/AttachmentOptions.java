package dev.nthings.adf4j.cli;

import org.aesh.command.option.Option;
import org.jspecify.annotations.Nullable;

/// Attachment inventory shared by `convert` and `analyze`, via `@Mixin`.
final class AttachmentOptions {

  @Option(name = "attachments", description = "Confluence attachment inventory file for this page")
  @Nullable String path;

  void applyTo(CliConfig config) {
    config.setFromFile("--attachments", "/context/attachments", path);
  }
}
