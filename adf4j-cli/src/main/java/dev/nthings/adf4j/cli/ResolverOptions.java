package dev.nthings.adf4j.cli;

import org.aesh.command.option.Option;
import org.jspecify.annotations.Nullable;

/// Resolver options of `convert`, via `@Mixin`: shorthand for the `resolvers` section of the
/// portable configuration. A map file holds the JSON value of its key.
final class ResolverOptions {

  @Option(
      name = "media-url",
      description = "File-media URL template; placeholders {id} {collection} {localId}")
  @Nullable String mediaUrl;

  @Option(
      name = "media-map",
      description = "JSON object file: file id -> URL (wins over the template)")
  @Nullable String mediaMap;

  @Option(
      name = "attachment-url",
      description = "Attachment URL template; placeholders {fileId} {title}")
  @Nullable String attachmentUrl;

  @Option(name = "attachment-map", description = "JSON object file: file id -> URL")
  @Nullable String attachmentMap;

  @Option(name = "page-url", description = "Inter-page link template; placeholder {pageId}")
  @Nullable String pageUrl;

  @Option(name = "page-map", description = "JSON object file: page node id -> URL")
  @Nullable String pageMap;

  @Option(
      name = "page-tree-map",
      description = "JSON array file: the pages that pagetree/children macros list")
  @Nullable String pageTreeMap;

  @Option(
      name = "excerpt-map",
      description = "JSON array file: Markdown for excerpt-include macros (verbatim)")
  @Nullable String excerptMap;

  @Option(
      name = "extension-map",
      description = "JSON array file: Markdown templates for extensions (verbatim)")
  @Nullable String extensionMap;

  void applyTo(CliConfig config) {
    config.setFromFile("--media-map", "/resolvers/files/media/urls", mediaMap);
    config.set("--media-url", "/resolvers/files/media/template", mediaUrl);
    config.setFromFile("--attachment-map", "/resolvers/files/attachments/urls", attachmentMap);
    config.set("--attachment-url", "/resolvers/files/attachments/template", attachmentUrl);
    config.setFromFile("--page-map", "/resolvers/pageLinks/urls", pageMap);
    config.set("--page-url", "/resolvers/pageLinks/template", pageUrl);
    config.setFromFile("--page-tree-map", "/resolvers/pageTrees", pageTreeMap);
    config.setFromFile("--excerpt-map", "/resolvers/excerpts", excerptMap);
    config.setFromFile("--extension-map", "/resolvers/extensions", extensionMap);
  }

  /// Warns on stderr that verbatim-emitted files are not HTML-sanitized, unless `--quiet`.
  void warnVerbatim(boolean quiet) {
    if (quiet) {
      return;
    }
    warnVerbatim("excerpt-map", excerptMap);
    warnVerbatim("extension-map", extensionMap);
  }

  private static void warnVerbatim(String flag, @Nullable String value) {
    if (value != null) {
      System.err.println(
          "warning: --"
              + flag
              + " content is emitted verbatim and not HTML-sanitized;"
              + " use only trusted files");
    }
  }
}
