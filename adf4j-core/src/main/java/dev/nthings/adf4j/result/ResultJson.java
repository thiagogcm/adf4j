package dev.nthings.adf4j.result;

import dev.nthings.adf4j.ast.AdfMedia;
import dev.nthings.adf4j.internal.json.JsonWriter;
import dev.nthings.adf4j.metadata.AttachmentReference;
import dev.nthings.adf4j.metadata.ContentMetadata;
import dev.nthings.adf4j.metadata.ExcerptDefinition;
import dev.nthings.adf4j.metadata.ExcerptIncludeReference;
import dev.nthings.adf4j.metadata.MentionReference;
import dev.nthings.adf4j.metadata.OutlineHeading;
import dev.nthings.adf4j.metadata.PageTreeReference;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// Writes a result as the portable JSON that the CLI and the WASM build also emit. {@link #SCHEMA}
/// describes it. Exceptions and the content of excerpts stay Java-only. Thread-safe.
///
/// Keys and enum values have the names of the Java API.
public final class ResultJson {

  /// The URL of the JSON Schema, which every result states in its `$schema` key.
  public static final String SCHEMA =
      "https://raw.githubusercontent.com/thiagogcm/adf4j/main/docs/schemas/v2/operation-result.schema.json";

  /// The keys of the `metadata` object, in output order.
  public static final List<String> METADATA_SECTIONS =
      List.copyOf(metadata(ContentMetadata.empty()).keySet());

  /// Writes a result on one line.
  public static String write(OperationResult result) {
    return write(result, false);
  }

  /// Writes a result. `pretty` indents by two spaces and uses `\n` on every platform.
  ///
  /// The keys are `$schema`, `ok`, `body`, `hasWarnings`, `diagnostics`, `metadata`, `unresolved`
  /// and `error`, in that order. Each is there only for the results that carry it.
  public static String write(OperationResult result, boolean pretty) {
    var output = new LinkedHashMap<String, @Nullable Object>();
    output.put("$schema", SCHEMA);
    output.put("ok", result.isSuccess());
    if (result instanceof ConversionResult converted) {
      output.put("body", converted.body());
    }
    output.put("hasWarnings", result.hasWarnings());
    output.put("diagnostics", diagnostics(result.diagnostics()));
    switch (result) {
      case ConversionResult converted -> {
        output.put("metadata", metadata(converted.metadata()));
        output.put("unresolved", nodes(converted.unresolved(), ResultJson::node));
      }
      case AnalysisResult analyzed -> output.put("metadata", metadata(analyzed.metadata()));
      case ParseResult _, ValidationResult _ -> {}
    }
    if (!result.isSuccess()) {
      output.put("error", result.errorMessage());
    }
    return pretty ? JsonWriter.writePretty(output) : JsonWriter.write(output);
  }

  private ResultJson() {}

  private static Map<String, @Nullable Object> metadata(ContentMetadata metadata) {
    var node = new LinkedHashMap<String, @Nullable Object>();
    node.put("pages", List.copyOf(metadata.pages()));
    node.put("links", List.copyOf(metadata.links()));
    node.put("mentions", nodes(metadata.mentions(), ResultJson::node));
    node.put("attachments", nodes(metadata.attachments(), ResultJson::node));
    node.put("referencedFileIds", List.copyOf(metadata.referencedFileIds()));
    node.put("unlistedAttachments", List.copyOf(metadata.unlistedAttachments()));
    node.put("pageTrees", nodes(metadata.pageTrees(), ResultJson::node));
    node.put("excerptIncludes", nodes(metadata.excerptIncludes(), ResultJson::node));
    node.put("excerpts", nodes(metadata.excerpts(), ResultJson::node));
    node.put("headings", nodes(metadata.headings(), ResultJson::node));
    return node;
  }

  private static List<Map<String, @Nullable Object>> diagnostics(List<Diagnostic> diagnostics) {
    return nodes(
        diagnostics,
        diagnostic -> {
          var item = new LinkedHashMap<String, @Nullable Object>();
          item.put("code", diagnostic.code().name());
          item.put("severity", diagnostic.severity().name());
          item.put("impact", diagnostic.impact().name());
          item.put("path", diagnostic.path());
          item.put("message", diagnostic.message());
          item.put("details", diagnostic.details());
          return item;
        });
  }

  private static Map<String, @Nullable Object> node(UnresolvedResource resource) {
    var item = new LinkedHashMap<String, @Nullable Object>();
    switch (resource) {
      case UnresolvedResource.Media missing -> {
        item.put("kind", "MEDIA");
        item.put("media", identity(missing.media()));
      }
      case UnresolvedResource.Attachment missing -> {
        item.put("kind", "ATTACHMENT");
        item.put("reference", node(missing.reference()));
      }
      case UnresolvedResource.UnlistedAttachment missing -> {
        item.put("kind", "UNLISTED_ATTACHMENT");
        item.put("name", missing.name());
      }
      case UnresolvedResource.AttachmentInventory _ -> item.put("kind", "ATTACHMENT_INVENTORY");
      case UnresolvedResource.Page missing -> {
        item.put("kind", "PAGE");
        item.put("pageId", missing.pageId());
      }
      case UnresolvedResource.PageTree missing -> {
        item.put("kind", "PAGE_TREE");
        item.put("reference", node(missing.reference()));
      }
      case UnresolvedResource.Excerpt missing -> {
        item.put("kind", "EXCERPT");
        item.put("reference", node(missing.reference()));
      }
    }
    item.put("path", resource.path());
    item.put("reason", resource.reason().name());
    item.put("fallback", resource.fallback());
    return item;
  }

  // What a media lookup needs; the rest of the node stays in the source at `path`.
  private static Map<String, @Nullable Object> identity(AdfMedia media) {
    var item = new LinkedHashMap<String, @Nullable Object>();
    item.put("id", media.id());
    item.put("collection", media.collection());
    item.put("localId", media.localId());
    return item;
  }

  private static Map<String, @Nullable Object> node(MentionReference mention) {
    var item = new LinkedHashMap<String, @Nullable Object>();
    item.put("id", mention.id());
    item.put("text", mention.text());
    return item;
  }

  private static Map<String, @Nullable Object> node(AttachmentReference attachment) {
    var item = new LinkedHashMap<String, @Nullable Object>();
    item.put("fileId", attachment.fileId());
    item.put("title", attachment.title());
    item.put("mediaType", attachment.mediaType());
    item.put("downloadUrl", attachment.downloadUrl());
    return item;
  }

  private static Map<String, @Nullable Object> node(PageTreeReference reference) {
    var item = new LinkedHashMap<String, @Nullable Object>();
    item.put("macro", reference.macro().name());
    item.put("root", reference.root());
    var depth = reference.depth();
    item.put("depth", depth.isPresent() ? depth.getAsInt() : null);
    item.put("parameters", reference.parameters());
    return item;
  }

  private static Map<String, @Nullable Object> node(ExcerptIncludeReference reference) {
    var item = new LinkedHashMap<String, @Nullable Object>();
    item.put("page", reference.page());
    item.put("excerptName", reference.excerptName());
    item.put("parameters", reference.parameters());
    return item;
  }

  private static Map<String, @Nullable Object> node(ExcerptDefinition excerpt) {
    var item = new LinkedHashMap<String, @Nullable Object>();
    item.put("name", excerpt.name());
    return item;
  }

  private static Map<String, @Nullable Object> node(OutlineHeading heading) {
    var item = new LinkedHashMap<String, @Nullable Object>();
    item.put("level", heading.level());
    item.put("text", heading.text());
    item.put("anchor", heading.anchor());
    return item;
  }

  private static <T> List<Map<String, @Nullable Object>> nodes(
      Collection<T> values, Function<T, Map<String, @Nullable Object>> project) {
    var nodes = new ArrayList<Map<String, @Nullable Object>>(values.size());
    values.forEach(value -> nodes.add(project.apply(value)));
    return nodes;
  }
}
