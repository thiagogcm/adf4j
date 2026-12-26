package dev.nthings.adf4j.markdown.internal;

import static java.util.Objects.requireNonNullElse;

import dev.nthings.adf4j.ast.AdfExtension;
import dev.nthings.adf4j.internal.resource.ResourceResolvers;
import dev.nthings.adf4j.markdown.ExtensionContext;
import dev.nthings.adf4j.metadata.PageTreeMacro;
import dev.nthings.adf4j.options.FileRequest;
import dev.nthings.adf4j.options.PageLink;
import dev.nthings.adf4j.options.PageLinkRequest;
import dev.nthings.adf4j.options.PageTreeEntry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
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

  /// The pages below `root`, as `PageTreeReference.root()` states it.
  record PageTree(PageTreeMacro macro, String root, List<PageTreeEntry> entries) {}

  /// The content of an excerpt: `name` is `null` for the unnamed one of the page.
  record Excerpt(String page, @Nullable String name, String markdown) {}

  /// The Markdown for the extensions with this key, and with this type unless it is `null`.
  record Extension(@Nullable String type, String key, String template) {}

  private record PageIdKey(String spaceKey, String title) {
    static PageIdKey of(String spaceKey, String title) {
      return new PageIdKey(spaceKey.toLowerCase(Locale.ROOT), title.toLowerCase(Locale.ROOT));
    }
  }

  private record PageTreeKey(PageTreeMacro macro, String root) {}

  private record ExcerptKey(String page, @Nullable String name) {}

  private record CompiledExtension(@Nullable String type, Placeholders.Compiled template) {}

  /// The callbacks that every renderer has. A kind of resource that the section leaves out gets
  /// none.
  public ResourceResolvers resources() {
    var pageIdIndex =
        index(pageIds, page -> PageIdKey.of(page.spaceKey(), page.title()), PageId::pageId);
    var pageTreeIndex =
        index(pageTrees, tree -> new PageTreeKey(tree.macro(), tree.root()), PageTree::entries);
    return new ResourceResolvers(
        files.equals(Files.NONE) ? null : this::file,
        pageLinks.equals(PageLinks.NONE) ? null : this::pageLink,
        pageIdIndex.isEmpty()
            ? null
            : request -> pageIdIndex.get(PageIdKey.of(request.spaceKey(), request.title())),
        pageTreeIndex.isEmpty()
            ? null
            : request -> {
              var ref = request.reference();
              return pageTreeIndex.get(new PageTreeKey(ref.macro(), ref.root()));
            },
        null);
  }

  /// The callbacks that insert Markdown: the extensions and the excerpts.
  public ExtensionRenderers extensionRenderers() {
    var extensionIndex = indexExtensions();
    var excerptIndex =
        index(
            excerpts, excerpt -> new ExcerptKey(excerpt.page(), excerpt.name()), Excerpt::markdown);
    return new ExtensionRenderers(
        extensionIndex.isEmpty()
            ? List.of()
            : List.of((node, context) -> renderExtension(extensionIndex, node, context)),
        excerptIndex.isEmpty()
            ? null
            : reference ->
                excerptIndex.get(new ExcerptKey(reference.page(), reference.excerptName())));
  }

  // The first item with a key answers for it.
  private static <T, K, V> Map<K, V> index(
      List<T> items, Function<T, K> key, Function<T, V> value) {
    var index = HashMap.<K, V>newHashMap(items.size());
    for (var item : items) {
      index.putIfAbsent(key.apply(item), value.apply(item));
    }
    return index;
  }

  private Map<String, List<CompiledExtension>> indexExtensions() {
    var index = HashMap.<String, List<CompiledExtension>>newHashMap(extensions.size());
    for (var extension : extensions) {
      index
          .computeIfAbsent(extension.key(), _ -> new ArrayList<>())
          .add(new CompiledExtension(extension.type(), Placeholders.compile(extension.template())));
    }
    return index;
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

  private static @Nullable String renderExtension(
      Map<String, List<CompiledExtension>> index, AdfExtension node, ExtensionContext context) {
    var key = node.extensionKey();
    if (key == null) {
      return null;
    }
    var candidates = index.get(key);
    if (candidates == null) {
      return null;
    }
    var type = node.extensionType();
    for (var extension : candidates) {
      if (extension.type() == null || extension.type().equals(type)) {
        var params = node.macroParams();
        return extension.template().fill(name -> requireNonNullElse(params.get(name), ""));
      }
    }
    return null;
  }
}
