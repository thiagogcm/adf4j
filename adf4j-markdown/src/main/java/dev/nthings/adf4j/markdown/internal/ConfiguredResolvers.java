package dev.nthings.adf4j.markdown.internal;

import static java.util.Objects.requireNonNullElse;

import dev.nthings.adf4j.ast.AdfExtension;
import dev.nthings.adf4j.internal.resource.ResourceResolvers;
import dev.nthings.adf4j.markdown.ExtensionContext;
import dev.nthings.adf4j.metadata.ExcerptIncludeReference;
import dev.nthings.adf4j.metadata.PageTreeMacro;
import dev.nthings.adf4j.options.FileRequest;
import dev.nthings.adf4j.options.PageIdRequest;
import dev.nthings.adf4j.options.PageLink;
import dev.nthings.adf4j.options.PageLinkRequest;
import dev.nthings.adf4j.options.PageTreeEntry;
import dev.nthings.adf4j.options.PageTreeRequest;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// The `resolvers` section of the portable configuration: answers as data, which this record turns
/// into the callbacks of a converter. In each list the first match answers, and what the section
/// does not hold, it declines.
public record ConfiguredResolvers(
    Files files,
    PageLinks pageLinks,
    List<PageId> pageIds,
    List<PageTree> pageTrees,
    List<Excerpt> excerpts,
    List<Extension> extensions) {

  static final ConfiguredResolvers NONE =
      new ConfiguredResolvers(
          Files.NONE, PageLinks.NONE, List.of(), List.of(), List.of(), List.of());

  /// Media nodes and attachment macros each have their own URLs, and never use those of the other.
  record Files(UrlLookup media, UrlLookup attachments) {
    static final Files NONE = new Files(UrlLookup.NONE, UrlLookup.NONE);
  }

  /// The URLs of pages, and their titles by page id.
  record PageLinks(UrlLookup urls, Map<String, String> titles) {
    static final PageLinks NONE = new PageLinks(UrlLookup.NONE, Map.of());
  }

  /// The id of the page with this title in the space with this key.
  record PageId(String spaceKey, String title, String pageId) {}

  /// The pages below `root`, or below a macro that names no root when it is `null`.
  record PageTree(PageTreeMacro macro, @Nullable String root, List<PageTreeEntry> entries) {}

  /// The content of an excerpt: `name` is `null` for the unnamed one of the page.
  record Excerpt(String page, @Nullable String name, String markdown) {}

  /// The Markdown for the extensions with this key, and with this type unless it is `null`.
  record Extension(@Nullable String type, String key, String template) {}

  /// The callbacks that every renderer has. A kind of resource that the section leaves out gets
  /// none.
  public ResourceResolvers resources() {
    return new ResourceResolvers(
        files.equals(Files.NONE) ? null : this::file,
        pageLinks.equals(PageLinks.NONE) ? null : this::pageLink,
        pageIds.isEmpty() ? null : this::pageId,
        pageTrees.isEmpty() ? null : this::pageTree,
        null);
  }

  /// The callbacks that insert Markdown: the extensions and the excerpts.
  public ExtensionRenderers extensionRenderers() {
    return new ExtensionRenderers(
        extensions.isEmpty() ? List.of() : List.of(this::extension),
        excerpts.isEmpty() ? null : this::excerpt);
  }

  private @Nullable String file(FileRequest request) {
    var id = request.fileId();
    var node = request.media();
    if (node != null) {
      return files
          .media()
          .url(
              id,
              name ->
                  switch (name) {
                    case "id" -> id;
                    case "collection" -> node.collection();
                    case "localId" -> node.localId();
                    default -> null;
                  });
    }
    var attachment = request.attachment();
    return files
        .attachments()
        .url(
            id,
            name ->
                switch (name) {
                  case "fileId" -> id;
                  case "title" -> attachment == null ? null : attachment.title();
                  default -> null;
                });
  }

  // Data cannot say where a fragment goes, so the link keeps pointing at its section.
  private PageLink pageLink(PageLinkRequest request) {
    var id = request.pageId();
    var url = pageLinks.urls().url(id, _ -> id);
    return PageLink.of(url == null || url.contains("#") ? url : url + request.fragment())
        .withTitle(pageLinks.titles().get(id));
  }

  // As in Confluence, case makes no difference.
  private @Nullable String pageId(PageIdRequest request) {
    for (var page : pageIds) {
      if (page.spaceKey().equalsIgnoreCase(request.spaceKey())
          && page.title().equalsIgnoreCase(request.title())) {
        return page.pageId();
      }
    }
    return null;
  }

  private @Nullable List<PageTreeEntry> pageTree(PageTreeRequest request) {
    var reference = request.reference();
    for (var tree : pageTrees) {
      if (tree.macro() == reference.macro() && Objects.equals(tree.root(), reference.root())) {
        return tree.entries();
      }
    }
    return null;
  }

  private @Nullable String extension(AdfExtension node, ExtensionContext context) {
    for (var extension : extensions) {
      if (extension.key().equals(node.extensionKey())
          && (extension.type() == null || extension.type().equals(node.extensionType()))) {
        var params = node.macroParams();
        return Placeholders.fill(
            extension.template(), name -> requireNonNullElse(params.get(name), ""));
      }
    }
    return null;
  }

  private @Nullable String excerpt(ExcerptIncludeReference reference) {
    for (var excerpt : excerpts) {
      if (excerpt.page().equals(reference.page())
          && Objects.equals(excerpt.name(), reference.excerptName())) {
        return excerpt.markdown();
      }
    }
    return null;
  }
}
