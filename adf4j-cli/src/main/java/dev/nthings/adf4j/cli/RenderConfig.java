package dev.nthings.adf4j.cli;

import static java.util.Objects.requireNonNullElse;

import dev.nthings.adf4j.ast.AdfExtension;
import dev.nthings.adf4j.ast.BodiedExtension;
import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.ConversionOptions;
import dev.nthings.adf4j.markdown.ExtensionRenderer;
import dev.nthings.adf4j.markdown.MarkdownOptions;
import dev.nthings.adf4j.markdown.TableFallback;
import dev.nthings.adf4j.metadata.PageTreeMacro;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.options.FileResolver;
import dev.nthings.adf4j.options.PageLinkResolver;
import dev.nthings.adf4j.options.PageTreeEntry;
import dev.nthings.adf4j.options.PageTreeResolver;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import dev.nthings.adf4j.result.AdfException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/// The converter and document context that the flags of `convert` describe. Each flag overrides
/// what `--config` says. An absent resolver key declines. A present entry answers, including an
/// empty value.
record RenderConfig(AdfToMarkdown converter, DocumentContext context) {

  private static final Set<String> MEDIA_PLACEHOLDERS = Set.of("id", "collection", "localId");
  private static final Set<String> ATTACHMENT_PLACEHOLDERS = Set.of("fileId", "title");
  private static final Set<String> PAGE_PLACEHOLDERS = Set.of("pageId");
  private static final Set<String> PAGE_TREE_KEYS = Set.of("depth", "title", "pageNodeId");
  private static final Set<String> EXCERPT_KEYS = Set.of("page", "name", "markdown");
  private static final Set<String> EXTENSION_KEYS = Set.of("type", "key", "template");

  static RenderConfig read(
      RenderingOptions rendering,
      ResolverOptions resolvers,
      AttachmentOptions attachments,
      CliJson json) {
    var portable = portable(rendering);
    var converter =
        portable.toBuilder()
            .markdown(options -> applyFlags(rendering, options))
            .resolvers(
                callbacks ->
                    callbacks
                        .files(fileResolver(resolvers, json))
                        .pageLinks(pageLinkResolver(resolvers, json))
                        .pageTrees(pageTreeResolver(resolvers, json))
                        .extensions(extensionRenderers(resolvers, json)));
    if (rendering.unknownNodes != null) {
      converter.unknownNodes(enumOption(UnknownNodePolicy.values(), rendering.unknownNodes));
    }
    var context = portable.context();
    if (rendering.title != null) {
      context = context.withTitle(rendering.title);
    }
    if (attachments.path != null) {
      context = context.withAttachments(attachments.read(json));
    }
    return new RenderConfig(converter.build(), context);
  }

  private static ConversionOptions portable(RenderingOptions rendering) {
    if (rendering.config == null) {
      return ConversionOptions.fromJson(null);
    }
    var raw = CliIo.read(Path.of(rendering.config), "config file");
    try {
      return ConversionOptions.fromJson(raw);
    } catch (AdfException invalid) {
      throw CliException.usage("--config: " + invalid.getMessage());
    }
  }

  // The boolean flags only turn an option on.
  private static void applyFlags(RenderingOptions rendering, MarkdownOptions.Builder options) {
    if (rendering.collapseHardBreaks) {
      options.collapseHardBreaks(true);
    }
    if (rendering.escapeParentheses) {
      options.escapeParentheses(true);
    }
    if (rendering.imageSize) {
      options.imageSizeAttributes(true);
    }
    if (rendering.htmlVisualMarks) {
      options.htmlVisualMarks(true);
    }
    if (rendering.tableFallback != null) {
      options.tableFallback(enumOption(TableFallback.values(), rendering.tableFallback));
    }
  }

  // Takes the constant array so the lookup stays reflection-free. The parser already checked
  // allowedValues. A miss means an option's allowedValues drifted from its enum.
  private static <E extends Enum<E>> E enumOption(E[] constants, String value) {
    for (var constant : constants) {
      if (CliJson.kebabCase(constant).equals(value)) {
        return constant;
      }
    }
    throw new IllegalStateException("option value '" + value + "' missing from the enum");
  }

  // Each flag pair answers for its own kind of request. A media node never uses an attachment
  // entry, or the reverse.
  private static @Nullable FileResolver fileResolver(ResolverOptions resolvers, CliJson json) {
    var media =
        new UrlLookup(
            readStringMap(resolvers.mediaMap, json, "--media-map"),
            template(resolvers.mediaUrl, MEDIA_PLACEHOLDERS, "--media-url"));
    var attachments =
        new UrlLookup(
            readStringMap(resolvers.attachmentMap, json, "--attachment-map"),
            template(resolvers.attachmentUrl, ATTACHMENT_PLACEHOLDERS, "--attachment-url"));
    if (media.isUnset() && attachments.isUnset()) {
      return null;
    }
    return request -> {
      var fileId = request.fileId();
      var node = request.media();
      if (node != null) {
        return media.resolve(
            fileId,
            Map.of(
                "id", fileId,
                "collection", requireNonNullElse(node.collection(), ""),
                "localId", requireNonNullElse(node.localId(), "")));
      }
      var attachment = request.attachment();
      var title = attachment == null ? null : attachment.title();
      return attachments.resolve(
          fileId, Map.of("fileId", fileId, "title", requireNonNullElse(title, "")));
    };
  }

  private static @Nullable PageLinkResolver pageLinkResolver(
      ResolverOptions resolvers, CliJson json) {
    var lookup =
        new UrlLookup(
            readStringMap(resolvers.pageMap, json, "--page-map"),
            template(resolvers.pageUrl, PAGE_PLACEHOLDERS, "--page-url"));
    if (lookup.isUnset()) {
      return null;
    }
    return request -> {
      var url = lookup.resolve(request.pageId(), Map.of("pageId", request.pageId()));
      // Neither flag can say where a fragment goes, so the link keeps pointing at its section.
      return url == null || url.contains("#") ? url : url + request.fragment();
    };
  }

  // Unset when neither flag is given: the resolver stays null (library default).
  private record UrlLookup(Map<String, String> map, @Nullable UrlTemplate template) {

    boolean isUnset() {
      return map.isEmpty() && template == null;
    }

    // A non-blank map hit wins; otherwise the template expands.
    @Nullable String resolve(String key, Map<String, String> values) {
      var hit = map.get(key);
      if (hit != null && !hit.isBlank()) {
        return hit;
      }
      return template == null ? null : template.expand(values);
    }
  }

  private static @Nullable PageTreeResolver pageTreeResolver(
      ResolverOptions resolvers, CliJson json) {
    var path = resolvers.pageTreeMap;
    if (path == null) {
      return null;
    }
    var flag = "--page-tree-map";
    var root = CliJson.requireObject(json.readFile(Path.of(path), flag), flag);
    var macros = PageTreeMacro.values();
    CliJson.rejectUnknownKeys(
        root, Arrays.stream(macros).map(CliJson::kebabCase).collect(Collectors.toSet()), flag);
    var byMacro = new LinkedHashMap<PageTreeMacro, Map<String, List<PageTreeEntry>>>();
    for (var macro : macros) {
      var name = CliJson.kebabCase(macro);
      byMacro.put(macro, readPageTreeBucket(root.get(name), flag + " '" + name + "'"));
    }

    return request -> {
      var reference = request.reference();
      var key = reference.root() == null ? "" : reference.root();
      // Absent key declines (null); a present bucket, even empty, answers.
      return byMacro.getOrDefault(reference.macro(), Map.of()).get(key);
    };
  }

  private static Map<String, List<PageTreeEntry>> readPageTreeBucket(
      @Nullable JsonNode bucketNode, String context) {
    var bucket = new LinkedHashMap<String, List<PageTreeEntry>>();
    if (bucketNode == null || bucketNode.isNull()) {
      return bucket;
    }
    for (var root : CliJson.requireObject(bucketNode, context).properties()) {
      var rootContext = context + " root '" + root.getKey() + "'";
      var entryContext = rootContext + " entry";
      var entries = new ArrayList<PageTreeEntry>();
      for (var item : CliJson.entries(root.getValue(), rootContext, PAGE_TREE_KEYS)) {
        entries.add(
            PageTreeEntry.of(
                    CliJson.integer(item, "depth", entryContext),
                    CliJson.string(item, "title", entryContext))
                .withPageId(CliJson.string(item, "pageNodeId", entryContext)));
      }
      bucket.put(root.getKey(), List.copyOf(entries));
    }
    return bucket;
  }

  private static List<ExtensionRenderer> extensionRenderers(
      ResolverOptions resolvers, CliJson json) {
    return Stream.of(templateRenderer(resolvers, json), excerptRenderer(resolvers, json))
        .filter(Objects::nonNull)
        .toList();
  }

  private static @Nullable ExtensionRenderer templateRenderer(
      ResolverOptions resolvers, CliJson json) {
    var path = resolvers.extensionMap;
    if (path == null) {
      return null;
    }
    var flag = "--extension-map";
    var context = flag + " entry";
    var entries = new ArrayList<ExtensionEntry>();
    for (var entry : json.readEntries(path, flag, EXTENSION_KEYS)) {
      entries.add(
          new ExtensionEntry(
              CliJson.string(entry, "type", context),
              CliJson.requireString(entry, "key", context),
              requireNonNullElse(CliJson.string(entry, "template", context), "")));
    }
    return (extension, _) -> {
      for (var entry : entries) {
        if (entry.key().equals(extension.extensionKey())
            && (entry.type() == null || entry.type().equals(extension.extensionType()))) {
          // Verbatim per the ExtensionRenderer contract; unknown {tokens} become empty.
          var macroParams = extension.macroParams();
          return Placeholders.render(
              entry.template(), name -> requireNonNullElse(macroParams.value(name), ""));
        }
      }
      return null;
    };
  }

  // The map holds Markdown, which an ExcerptResolver can't return, so a renderer inserts it.
  private static @Nullable ExtensionRenderer excerptRenderer(
      ResolverOptions resolvers, CliJson json) {
    var path = resolvers.excerptMap;
    if (path == null) {
      return null;
    }
    var flag = "--excerpt-map";
    var context = flag + " entry";
    var byKey = new LinkedHashMap<ExcerptKey, String>();
    for (var entry : json.readEntries(path, flag, EXCERPT_KEYS)) {
      var page = CliJson.requireString(entry, "page", context);
      var excerptName = CliJson.string(entry, "name", context); // null: the unnamed excerpt
      byKey.put(
          new ExcerptKey(page, excerptName),
          requireNonNullElse(CliJson.string(entry, "markdown", context), ""));
    }
    return (extension, _) ->
        "com.atlassian.confluence.macro.core".equals(extension.extensionType())
                && "excerpt-include".equals(extension.extensionKey())
                && !(extension instanceof BodiedExtension)
            ? byKey.get(new ExcerptKey(macroParam(extension, ""), macroParam(extension, "name")))
            : null;
  }

  private static @Nullable String macroParam(AdfExtension extension, String name) {
    var value = extension.macroParams().value(name);
    return value == null || value.isBlank() ? null : value.strip();
  }

  private static @Nullable UrlTemplate template(
      @Nullable String value, Set<String> allowed, String flag) {
    return value == null ? null : new UrlTemplate(value, allowed, flag);
  }

  private static Map<String, String> readStringMap(
      @Nullable String path, CliJson json, String flag) {
    if (path == null) {
      return Map.of();
    }
    var object = CliJson.requireObject(json.readFile(Path.of(path), flag), flag);
    var map = new LinkedHashMap<String, String>();
    for (var entry : object.properties()) {
      var key = entry.getKey();
      map.put(key, requireNonNullElse(CliJson.string(object, key, flag), ""));
    }
    return map;
  }

  private record ExcerptKey(@Nullable String page, @Nullable String name) {}

  private record ExtensionEntry(@Nullable String type, String key, String template) {}
}
