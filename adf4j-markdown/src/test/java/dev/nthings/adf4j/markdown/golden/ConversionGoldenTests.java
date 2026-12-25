package dev.nthings.adf4j.markdown.golden;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;

import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import dev.nthings.adf4j.AdfAnalysis;
import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.ast.Adf;
import dev.nthings.adf4j.ast.AdfExtension;
import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.ExtensionRenderer;
import dev.nthings.adf4j.markdown.MarkdownResult;
import dev.nthings.adf4j.markdown.TableFallback;
import dev.nthings.adf4j.markdown.testing.TestResources;
import dev.nthings.adf4j.metadata.ExcerptDefinition;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.options.PageLink;
import dev.nthings.adf4j.options.PageTreeEntry;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import dev.nthings.adf4j.result.OperationResult;
import dev.nthings.adf4j.result.ResultJson;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import tools.jackson.databind.json.JsonMapper;

/// Every fixture under `adf/spec` and every off-spec case in `adf/corpus.tsv` converts
/// under an option matrix. The golden pins the body, diagnostics with impact, path and details,
/// unresolved dependencies, metadata, excerpts, and ADF schema conformance of the written
/// document. A fixture's sibling `.md` holds the default body in readable form. Every result
/// serializes to JSON that conforms to `operation-result.schema.json`.
///
/// Accept an intended change with `-Dadf4j.updateGoldens=true` and review the diff.
class ConversionGoldenTests {

  private static final String GOLDEN = "adf/golden/";
  private static final Path SOURCE = Path.of("src/test/resources");
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final boolean UPDATE = Boolean.getBoolean("adf4j.updateGoldens");

  // Non-default presets store only the cases that differ from `defaults`.
  private static final Map<String, AdfToMarkdown> PRESETS = presets();

  // For the `resolvers` preset. The others leave the inventory unknown.
  private static final DocumentContext INVENTORY =
      DocumentContext.empty()
          .withAttachments(
              List.of(AttachmentEntry.of("1").withTitle("a.pdf").withMediaType("application/pdf")));

  private static Map<String, AdfToMarkdown> presets() {
    var presets = new LinkedHashMap<String, AdfToMarkdown>();
    presets.put("defaults", AdfToMarkdown.create());
    presets.put(
        "visual",
        AdfToMarkdown.builder()
            .markdown(
                m ->
                    m.htmlVisualMarks(true)
                        .imageSizeAttributes(true)
                        .tableFallback(TableFallback.HTML))
            .build());
    presets.put(
        "layout",
        AdfToMarkdown.builder()
            .markdown(
                m ->
                    m.tableFallback(TableFallback.GFM_EMPTY_HEADER)
                        .collapseHardBreaks(true)
                        .escapeParentheses(true))
            .build());
    presets.put(
        "unknown-skip", AdfToMarkdown.builder().unknownNodes(UnknownNodePolicy.SKIP).build());
    presets.put(
        "unknown-raw",
        AdfToMarkdown.builder().unknownNodes(UnknownNodePolicy.PRESERVE_RAW).build());
    presets.put(
        "unknown-fail", AdfToMarkdown.builder().unknownNodes(UnknownNodePolicy.FAIL).build());
    presets.put("resolvers", resolvers());
    return presets;
  }

  private static AdfToMarkdown resolvers() {
    ExtensionRenderer dumpingRenderer =
        (extension, context) ->
            "x".equals(extension.extensionType())
                ? describe(ExtensionView.of(extension)) + "\n\n" + context.renderBody()
                : null;
    return AdfToMarkdown.builder()
        .resolvers(
            r ->
                r.files(
                        request ->
                            (request.media() == null
                                    ? "https://attach.example/"
                                    : "https://media.example/")
                                + request.fileId())
                    .pageLinks(
                        request ->
                            PageLink.of(
                                "https://page.example/" + request.pageId() + request.fragment()))
                    .pageTrees(request -> List.of(PageTreeEntry.of(0, "Child").withPageId("1")))
                    .excerpts(
                        request ->
                            new ExcerptDefinition(
                                null,
                                List.of(Adf.paragraph("excerpt:" + request.reference().page()))))
                    .extensions(dumpingRenderer))
        .build();
  }

  @Test
  void conversions_match_their_goldens() throws IOException {
    var cases = cases();
    var adfSchema = schema("../docs/spec/adf-schema.json", SpecificationVersion.DRAFT_4);
    var resultSchema =
        schema(
            "../docs/schemas/v2/operation-result.schema.json", SpecificationVersion.DRAFT_2020_12);
    // Conformance and analysis do not depend on the preset.
    var conformance = new LinkedHashMap<String, String>();
    var contract = new ArrayList<String>();
    for (var entry : cases.entrySet()) {
      conformance.put(entry.getKey(), conformance(entry.getValue(), adfSchema));
      for (var context : List.of(DocumentContext.empty(), INVENTORY)) {
        checkContract(
            resultSchema,
            "analysis " + entry.getKey(),
            AdfAnalysis.analyze(entry.getValue(), context),
            contract);
      }
    }
    var actual = new LinkedHashMap<String, Map<String, String>>();
    var bodies = new TreeMap<String, String>();
    for (var preset : PRESETS.entrySet()) {
      var converter = preset.getValue();
      var context = preset.getKey().equals("resolvers") ? INVENTORY : DocumentContext.empty();
      var entries = new LinkedHashMap<String, String>();
      for (var entry : cases.entrySet()) {
        var name = entry.getKey();
        var adf = entry.getValue();
        var result = converter.convert(adf, context);
        entries.put(name, conformance.get(name) + characterize(converter, context, result));
        checkContract(resultSchema, preset.getKey() + " " + name, result, contract);
        if (preset.getKey().equals("defaults") && name.endsWith(".json")) {
          bodies.put(name, result.body());
        }
      }
      actual.put(preset.getKey(), entries);
    }

    if (UPDATE) {
      write(actual, bodies);
    }

    var checks = new ArrayList<Executable>();
    checks.add(() -> assertThat(contract).as("results violating the JSON contract").isEmpty());
    for (var preset : actual.keySet()) {
      var expected = TestResources.read(GOLDEN + preset + ".txt");
      checks.add(
          () -> assertThat(render(actual, preset)).as("preset %s", preset).isEqualTo(expected));
    }
    for (var body : bodies.entrySet()) {
      var markdown = markdownPath(body.getKey());
      if (TestResources.exists(markdown)) {
        var expected = TestResources.stripFinalNewline(TestResources.read(markdown));
        checks.add(
            () ->
                assertThat(body.getValue())
                    .as("default body of %s", body.getKey())
                    .isEqualToNormalizingNewlines(expected));
      }
    }
    assertAll(checks);
  }

  private static void write(Map<String, Map<String, String>> actual, Map<String, String> bodies)
      throws IOException {
    for (var preset : actual.keySet()) {
      Files.writeString(SOURCE.resolve(GOLDEN + preset + ".txt"), render(actual, preset));
    }
    for (var body : bodies.entrySet()) {
      var markdown = SOURCE.resolve(markdownPath(body.getKey()));
      if (Files.exists(markdown)) {
        Files.writeString(markdown, body.getValue() + "\n");
      }
    }
  }

  private static String markdownPath(String fixture) {
    return "adf/spec/" + fixture.substring(0, fixture.length() - ".json".length()) + ".md";
  }

  private static String render(Map<String, Map<String, String>> actual, String preset) {
    var defaults = actual.get("defaults");
    var builder = new StringBuilder();
    for (var entry : actual.get(preset).entrySet()) {
      if (preset.equals("defaults") || !entry.getValue().equals(defaults.get(entry.getKey()))) {
        builder.append("### ").append(entry.getKey()).append('\n').append(entry.getValue());
      }
    }
    return builder.toString();
  }

  // Spec fixtures keep their `.json` suffix; corpus cases are bare names.
  private static Map<String, String> cases() throws IOException {
    var cases = new TreeMap<String, String>();
    for (var file : TestResources.specFixtures()) {
      cases.put(file.substring("adf/spec/".length()), TestResources.read(file));
    }
    cases.putAll(TestResources.corpus());
    return cases;
  }

  private static String conformance(String adf, Schema adfSchema) {
    var builder = new StringBuilder();
    var document = AdfJson.parse(adf).document();
    if (document != null) {
      var written = JSON.readTree(AdfJson.write(document));
      line(builder, "schema", adfSchema.validate(written).isEmpty() ? "conforms" : "off-schema");
    }
    return builder.toString();
  }

  private static String characterize(
      AdfToMarkdown converter, DocumentContext context, MarkdownResult result) {
    var builder = new StringBuilder();
    line(builder, "body", result.body());
    line(builder, "warnings", result.hasWarnings());
    for (var diagnostic : result.diagnostics()) {
      line(
          builder,
          "diagnostic",
          String.join(
              "|",
              diagnostic.code().name(),
              diagnostic.severity().name(),
              diagnostic.impact().name(),
              diagnostic.path(),
              diagnostic.message(),
              describe(diagnostic.details())));
    }
    line(builder, "unresolved", describe(result.unresolved()));
    var metadata = result.metadata();
    line(builder, "pages", describe(metadata.pages()));
    line(builder, "links", describe(metadata.links()));
    line(builder, "mentions", describe(metadata.mentions()));
    line(builder, "attachments", describe(metadata.attachments()));
    line(builder, "pageTrees", describe(metadata.pageTrees()));
    line(builder, "excerptIncludes", describe(metadata.excerptIncludes()));
    line(builder, "headings", describe(metadata.headings()));
    for (var excerpt : metadata.excerpts()) {
      line(builder, "excerpt", excerpt.name() + ":" + converter.convert(excerpt, context).body());
    }
    return builder.toString();
  }

  @Test
  void every_unresolved_kind_matches_the_contract() throws IOException {
    var macros = "com.atlassian.confluence.macro.core";
    var adf =
        AdfJson.write(
            Adf.doc(
                Adf.mediaSingle(Adf.media("file-1", "collection")),
                Adf.extension(macros, "viewpdf", Adf.macroParameters(Map.of("fileId", "file-2"))),
                Adf.extension(macros, "viewpdf", Adf.macroParameters(Map.of("name", "a.pdf"))),
                Adf.extension(macros, "attachments", Map.of()),
                Adf.extension(macros, "children", Map.of()),
                Adf.extension(macros, "pagetree", Adf.macroParameters(Map.of("root", "Docs"))),
                Adf.extension(
                    macros, "excerpt-include", Adf.macroParameters(Map.of("", "Source")))));
    var converter =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.pageTrees(
                        request ->
                            request.reference().root().startsWith("@")
                                ? null
                                : List.of(PageTreeEntry.of(0, "Child").withPageId("1"))))
            .build();
    var result = converter.convert(adf);
    var violations = new ArrayList<String>();

    checkContract(
        schema(
            "../docs/schemas/v2/operation-result.schema.json", SpecificationVersion.DRAFT_2020_12),
        "unresolved",
        result,
        violations);

    assertThat(violations).isEmpty();
    var unresolved = JSON.readTree(ResultJson.write(result)).path("unresolved");
    assertThat(unresolved)
        .extracting(item -> item.path("kind").asString())
        .containsExactly(
            "MEDIA",
            "ATTACHMENT",
            "UNLISTED_ATTACHMENT",
            "ATTACHMENT_INVENTORY",
            "PAGE_TREE",
            "PAGE",
            "EXCERPT");
  }

  // Convert and analyze results alike must serialize to the published result schema.
  private static void checkContract(
      Schema schema, String label, OperationResult result, List<String> violations) {
    var errors = schema.validate(JSON.readTree(ResultJson.write(result)));
    if (!errors.isEmpty()) {
      violations.add(label + ": " + errors);
    }
  }

  private static Schema schema(String path, SpecificationVersion version) throws IOException {
    return SchemaRegistry.withDefaultDialect(version).getSchema(Files.readString(Path.of(path)));
  }

  // An extension renderer reads these fields, kept off `attrs` so the dump pins the accessors.
  private record ExtensionView(
      String extensionType,
      String extensionKey,
      String text,
      Object macroParams,
      Object parameters) {

    static ExtensionView of(AdfExtension extension) {
      return new ExtensionView(
          extension.extensionType(),
          extension.extensionKey(),
          extension.text(),
          extension.macroParams(),
          extension.parameters());
    }
  }

  private static void line(StringBuilder builder, String key, Object value) {
    var text = String.valueOf(value).replace("\\", "\\\\").replace("\n", "\\n");
    builder.append(key).append(":");
    if (!text.isEmpty()) {
      builder.append(' ').append(text);
    }
    builder.append('\n');
  }

  // Deterministic rendering: some maps use salted iteration order, so toString varies per JVM.
  private static String describe(Object value) {
    return switch (value) {
      case null -> "null";
      case Map<?, ?> map -> {
        var sorted = new TreeMap<String, String>();
        map.forEach((key, item) -> sorted.put(String.valueOf(key), describe(item)));
        yield sorted.toString();
      }
      case Collection<?> items -> {
        var described = new ArrayList<String>();
        items.forEach(item -> described.add(describe(item)));
        yield described.toString();
      }
      case Record record -> describeRecord(record);
      default -> value.toString();
    };
  }

  private static String describeRecord(Record record) {
    var fields = new LinkedHashMap<String, String>();
    for (var component : record.getClass().getRecordComponents()) {
      try {
        var accessor = component.getAccessor();
        accessor.setAccessible(true);
        fields.put(component.getName(), describe(accessor.invoke(record)));
      } catch (IllegalAccessException | InvocationTargetException failure) {
        throw new IllegalStateException(failure);
      }
    }
    return record.getClass().getSimpleName() + fields;
  }
}
