package dev.nthings.adf4j.result;

import dev.nthings.adf4j.ast.AdfMedia;
import dev.nthings.adf4j.metadata.AttachmentReference;
import dev.nthings.adf4j.metadata.ContentMetadata;
import dev.nthings.adf4j.metadata.ExcerptDefinition;
import dev.nthings.adf4j.metadata.ExcerptIncludeReference;
import dev.nthings.adf4j.metadata.MentionReference;
import dev.nthings.adf4j.metadata.OutlineHeading;
import dev.nthings.adf4j.metadata.PageTreeReference;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import tools.jackson.core.util.DefaultIndenter;
import tools.jackson.core.util.DefaultPrettyPrinter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/// Writes a result as the portable JSON that the CLI and the WASM build also emit. {@link #SCHEMA}
/// describes it. Exceptions and the content of excerpts stay Java-only. Thread-safe.
///
/// Keys and enum values have the names of the Java API.
public final class ResultJson {

  /// The URL of the JSON Schema, which every result states in its `$schema` key.
  public static final String SCHEMA =
      "https://raw.githubusercontent.com/thiagogcm/adf4j/main/docs/schemas/v2/operation-result.schema.json";

  private static final JsonMapper JSON = JsonMapper.builder().build();

  // `\n` newlines, not System.lineSeparator(): pretty output matches across platforms.
  private static final DefaultPrettyPrinter PRETTY =
      new DefaultPrettyPrinter().withObjectIndenter(new DefaultIndenter("  ", "\n"));

  /// Writes a result on one line.
  public static String write(OperationResult result) {
    return write(result, false);
  }

  /// Writes a result. `pretty` indents by two spaces and uses `\n` on every platform.
  ///
  /// The keys are `$schema`, `ok`, `body`, `hasWarnings`, `diagnostics`, `metadata`, `unresolved`
  /// and `error`, in that order. Each is there only for the results that carry it.
  public static String write(OperationResult result, boolean pretty) {
    var output = JSON.createObjectNode();
    output.put("$schema", SCHEMA);
    output.put("ok", result.isSuccess());
    if (result instanceof ConversionResult converted) {
      output.put("body", converted.body());
    }
    output.put("hasWarnings", result.hasWarnings());
    output.set("diagnostics", diagnostics(result.diagnostics()));
    switch (result) {
      case ConversionResult converted -> {
        output.set("metadata", metadata(converted.metadata()));
        output.set("unresolved", nodes(converted.unresolved(), ResultJson::node));
      }
      case AnalysisResult analyzed -> output.set("metadata", metadata(analyzed.metadata()));
      case ParseResult _, ValidationResult _ -> {}
    }
    if (!result.isSuccess()) {
      output.put("error", result.errorMessage());
    }
    return pretty
        ? JSON.writer().with(PRETTY).writeValueAsString(output)
        : JSON.writeValueAsString(output);
  }

  private record Section(String name, Function<ContentMetadata, JsonNode> project) {}

  private static final List<Section> SECTIONS =
      List.of(
          new Section("pages", metadata -> strings(metadata.pages())),
          new Section("links", metadata -> strings(metadata.links())),
          new Section("mentions", metadata -> nodes(metadata.mentions(), ResultJson::node)),
          new Section("attachments", metadata -> nodes(metadata.attachments(), ResultJson::node)),
          new Section("referencedFileIds", metadata -> strings(metadata.referencedFileIds())),
          new Section("pageTrees", metadata -> nodes(metadata.pageTrees(), ResultJson::node)),
          new Section(
              "excerptIncludes", metadata -> nodes(metadata.excerptIncludes(), ResultJson::node)),
          new Section("excerpts", metadata -> nodes(metadata.excerpts(), ResultJson::node)),
          new Section("headings", metadata -> nodes(metadata.headings(), ResultJson::node)));

  /// The keys of the `metadata` object, in output order.
  public static final List<String> METADATA_SECTIONS =
      SECTIONS.stream().map(Section::name).toList();

  private ResultJson() {}

  private static ObjectNode metadata(ContentMetadata metadata) {
    var node = JSON.createObjectNode();
    for (var section : SECTIONS) {
      node.set(section.name(), section.project().apply(metadata));
    }
    return node;
  }

  private static ArrayNode diagnostics(List<Diagnostic> diagnostics) {
    return nodes(
        diagnostics,
        diagnostic -> {
          var item = JSON.createObjectNode();
          item.put("code", diagnostic.code().name());
          item.put("severity", diagnostic.severity().name());
          item.put("impact", diagnostic.impact().name());
          item.put("path", diagnostic.path());
          item.put("message", diagnostic.message());
          var details = item.putObject("details");
          diagnostic.details().forEach(details::put);
          return item;
        });
  }

  private static ObjectNode node(UnresolvedResource resource) {
    var item = JSON.createObjectNode();
    switch (resource) {
      case UnresolvedResource.Media missing ->
          item.put("kind", "MEDIA").set("media", identity(missing.media()));
      case UnresolvedResource.Attachment missing ->
          item.put("kind", "ATTACHMENT").set("reference", node(missing.reference()));
      case UnresolvedResource.UnlistedAttachment missing ->
          item.put("kind", "UNLISTED_ATTACHMENT").put("name", missing.name());
      case UnresolvedResource.AttachmentInventory _ -> item.put("kind", "ATTACHMENT_INVENTORY");
      case UnresolvedResource.Page missing ->
          item.put("kind", "PAGE").put("pageId", missing.pageId());
      case UnresolvedResource.PageTree missing ->
          item.put("kind", "PAGE_TREE").set("reference", node(missing.reference()));
      case UnresolvedResource.Excerpt missing ->
          item.put("kind", "EXCERPT").set("reference", node(missing.reference()));
    }
    return item.put("path", resource.path())
        .put("reason", resource.reason().name())
        .put("fallback", resource.fallback());
  }

  // What a media lookup needs; the rest of the node stays in the source at `path`.
  private static ObjectNode identity(AdfMedia media) {
    return JSON.createObjectNode()
        .put("id", media.id())
        .put("collection", media.collection())
        .put("localId", media.localId());
  }

  private static ObjectNode node(MentionReference mention) {
    var item = JSON.createObjectNode();
    item.put("id", mention.id());
    item.put("text", mention.text());
    return item;
  }

  private static ObjectNode node(AttachmentReference attachment) {
    var item = JSON.createObjectNode();
    item.put("fileId", attachment.fileId());
    item.put("title", attachment.title());
    item.put("mediaType", attachment.mediaType());
    item.put("downloadUrl", attachment.downloadUrl());
    return item;
  }

  private static ObjectNode node(PageTreeReference reference) {
    var item = JSON.createObjectNode();
    item.put("macro", reference.macro().name());
    item.put("root", reference.root());
    var depth = reference.depth();
    if (depth.isPresent()) {
      item.put("depth", depth.getAsInt());
    } else {
      item.putNull("depth");
    }
    item.put("all", reference.all());
    item.set("parameters", stringMap(reference.parameters()));
    return item;
  }

  private static ObjectNode node(ExcerptIncludeReference reference) {
    var item = JSON.createObjectNode();
    item.put("page", reference.page());
    item.put("excerptName", reference.excerptName());
    item.set("parameters", stringMap(reference.parameters()));
    return item;
  }

  private static ObjectNode node(ExcerptDefinition excerpt) {
    var item = JSON.createObjectNode();
    item.put("name", excerpt.name());
    return item;
  }

  private static ObjectNode node(OutlineHeading heading) {
    var item = JSON.createObjectNode();
    item.put("level", heading.level());
    item.put("text", heading.text());
    item.put("anchor", heading.anchor());
    return item;
  }

  private static <T> ArrayNode nodes(Collection<T> values, Function<T, ObjectNode> project) {
    var array = JSON.createArrayNode();
    values.forEach(value -> array.add(project.apply(value)));
    return array;
  }

  private static ArrayNode strings(Collection<String> values) {
    var array = JSON.createArrayNode();
    values.forEach(array::add);
    return array;
  }

  private static ObjectNode stringMap(Map<String, String> values) {
    var node = JSON.createObjectNode();
    values.forEach(node::put);
    return node;
  }
}
