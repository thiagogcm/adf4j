package dev.nthings.adf4j.markdown.api;

import static dev.nthings.adf4j.ast.Adf.doc;
import static dev.nthings.adf4j.ast.Adf.paragraph;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.entry;
import static org.assertj.core.api.Assertions.tuple;

import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import dev.nthings.adf4j.internal.json.JsonException;
import dev.nthings.adf4j.markdown.ConversionOptions;
import dev.nthings.adf4j.markdown.MarkdownResult;
import dev.nthings.adf4j.markdown.TableFallback;
import dev.nthings.adf4j.markdown.internal.ConversionOptionsRecord;
import dev.nthings.adf4j.markdown.internal.MarkdownOptions;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import dev.nthings.adf4j.result.AdfException;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.ResultJson;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

/// The portable JSON configuration becomes a converter and a document context.
class ConversionOptionsTests {

  static final Schema SCHEMA = schema();

  @Test
  void blank_configuration_is_the_defaults() {
    for (var json : new String[] {null, "  ", "{}"}) {
      assertThat(ConversionOptions.fromJson(json))
          .isEqualTo(
              new ConversionOptionsRecord(
                  UnknownNodePolicy.PLACEHOLDER,
                  new MarkdownOptions(false, TableFallback.GFM_EMPTY_HEADER, false, false, false),
                  ConversionOptionsRecord.DEFAULTS.resolvers(),
                  DocumentContext.empty()));
    }
  }

  @Test
  void every_key_of_the_configuration_is_read() {
    var json =
        """
            {
              "$schema": "%s",
              "unknownNodes": "SKIP",
              "markdown": {
                "imageSizeAttributes": true,
                "tableFallback": "HTML",
                "htmlVisualMarks": true,
                "collapseHardBreaks": true,
                "escapeParentheses": true
              },
              "context": {
                "title": "Guide",
                "attachments": [
                  {
                    "fileId": "a",
                    "title": "a.pdf",
                    "mediaType": "application/pdf",
                    "downloadUrl": "files/a.pdf"
                  }
                ]
              }
            }
            """
            .formatted(ConversionOptions.SCHEMA);

    var options = ConversionOptions.fromJson(json);

    assertThat(SCHEMA.validate(JsonMapper.shared().readTree(json))).isEmpty();
    assertThat(SCHEMA.getSchemaNode().path("$id").asString()).isEqualTo(ConversionOptions.SCHEMA);
    assertThat(options)
        .isEqualTo(
            new ConversionOptionsRecord(
                UnknownNodePolicy.SKIP,
                new MarkdownOptions(true, TableFallback.HTML, true, true, true),
                ConversionOptionsRecord.DEFAULTS.resolvers(),
                DocumentContext.of(
                    "Guide",
                    List.of(
                        AttachmentEntry.of("a")
                            .withTitle("a.pdf")
                            .withMediaType("application/pdf")
                            .withDownloadUrl("files/a.pdf")))));
  }

  @Test
  void the_configured_converter_takes_the_configured_context() {
    var options =
        ConversionOptions.fromJson(
            """
            {"markdown":{"escapeParentheses":true},"context":{"title":"Guide"}}
            """);
    var document = doc(paragraph("f(x)"));

    var converter = options.toBuilder().build();

    assertThat(converter.convert(document, options.context()).body())
        .isEqualTo("# Guide\n\nf\\(x\\)");
    assertThat(converter.convert(document).body()).isEqualTo("f\\(x\\)");
  }

  @Test
  void a_null_value_is_an_absent_key() {
    var json =
        """
            {
              "$schema": null, "unknownNodes": null, "markdown": null,
              "resolvers": {
                "files": {"media": {"urls": null, "template": null}, "attachments": null},
                "pageLinks": {"urls": {"1": null}, "titles": {"1": null}},
                "pageIds": null, "pageTrees": null, "excerpts": null, "extensions": null
              },
              "context": {"title": null, "attachments": null}
            }
            """;

    var options = ConversionOptions.fromJson(json);

    assertThat(SCHEMA.validate(JsonMapper.shared().readTree(json))).isEmpty();
    assertThat(options).isEqualTo(ConversionOptions.fromJson("{}"));
    assertThat(ConversionOptions.fromJson("{\"markdown\":{\"tableFallback\":null}}"))
        .isEqualTo(options);
  }

  /// Each error names the full key, and its path points to the value to fix.
  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      quoteCharacter = '`',
      textBlock =
          """
          []                                       |                              | it must be an object
          {"unknownNodePolicy":"SKIP"}             | /unknownNodePolicy           | unknown key unknownNodePolicy
          {"$schema":1}                            | /$schema                     | $schema must be a string
          {"unknownNodes":"skip"}                  | /unknownNodes                | unknownNodes must be one of PLACEHOLDER, SKIP, PRESERVE_RAW, FAIL
          {"markdown":[]}                          | /markdown                    | markdown must be an object
          {"markdown":{"a/b":true}}                | /markdown/a~1b               | unknown key markdown.a/b
          {"markdown":{"htmlVisualMarks":"true"}}  | /markdown/htmlVisualMarks    | markdown.htmlVisualMarks must be a boolean
          {"context":{"attachments":{}}}           | /context/attachments         | context.attachments must be an array
          {"context":{"attachments":[{}]}}         | /context/attachments/0/fileId | context.attachments[0].fileId is required
          {"context":{"attachments":[{"fileId":" "}]}} | /context/attachments/0/fileId | context.attachments[0].fileId must be a string that is not blank
          {"resolvers":{"media":{}}}               | /resolvers/media             | unknown key resolvers.media
          {"resolvers":{"files":{"media":"m/{id}"}}} | /resolvers/files/media     | resolvers.files.media must be an object
          {"resolvers":{"files":{"media":{"template":"{fileId}"}}}} | /resolvers/files/media/template | resolvers.files.media.template has the unknown placeholder {fileId}; allowed: {id}, {collection}, {localId}
          {"resolvers":{"files":{"attachments":{"template":"{id}"}}}} | /resolvers/files/attachments/template | resolvers.files.attachments.template has the unknown placeholder {id}; allowed: {fileId}, {title}
          {"resolvers":{"pageLinks":{"template":"p/{}"}}} | /resolvers/pageLinks/template | resolvers.pageLinks.template has the unknown placeholder {}; allowed: {pageId}
          {"resolvers":{"pageLinks":{"urls":[]}}}  | /resolvers/pageLinks/urls    | resolvers.pageLinks.urls must be an object
          {"resolvers":{"pageLinks":{"urls":{"1":2}}}} | /resolvers/pageLinks/urls/1 | resolvers.pageLinks.urls.1 must be a string
          {"resolvers":{"pageLinks":{"titles":{"1":2}}}} | /resolvers/pageLinks/titles/1 | resolvers.pageLinks.titles.1 must be a string
          {"resolvers":{"pageIds":[{"spaceKey":"A","title":"B"}]}} | /resolvers/pageIds/0/pageId | resolvers.pageIds[0].pageId is required
          {"resolvers":{"pageIds":[{"spaceKey":" ","title":"B","pageId":"1"}]}} | /resolvers/pageIds/0/spaceKey | resolvers.pageIds[0].spaceKey must be a string that is not blank
          {"resolvers":{"files":{"media":{"titles":{}}}}} | /resolvers/files/media/titles | unknown key resolvers.files.media.titles
          {"resolvers":{"pageTrees":{}}}           | /resolvers/pageTrees         | resolvers.pageTrees must be an array
          {"resolvers":{"pageTrees":[{"macro":"pagetree"}]}} | /resolvers/pageTrees/0/macro | resolvers.pageTrees[0].macro must be one of PAGETREE, CHILDREN
          {"resolvers":{"pageTrees":[{"macro":"CHILDREN"}]}} | /resolvers/pageTrees/0/entries | resolvers.pageTrees[0].entries is required
          {"resolvers":{"pageTrees":[{"macro":"CHILDREN","entries":[{"depth":1}]}]}} | /resolvers/pageTrees/0/entries/0/title | resolvers.pageTrees[0].entries[0].title is required
          {"resolvers":{"pageTrees":[{"macro":"CHILDREN","entries":[{"title":"A","depth":1.5}]}]}} | /resolvers/pageTrees/0/entries/0/depth | resolvers.pageTrees[0].entries[0].depth must be an integer that is not negative
          {"resolvers":{"pageTrees":[{"macro":"CHILDREN","entries":[{"title":"A","depth":-1}]}]}} | /resolvers/pageTrees/0/entries/0/depth | resolvers.pageTrees[0].entries[0].depth must be an integer that is not negative
          {"resolvers":{"excerpts":[{"page":" ","markdown":""}]}} | /resolvers/excerpts/0/page | resolvers.excerpts[0].page must be a string that is not blank
          {"resolvers":{"excerpts":[{"page":"A"}]}} | /resolvers/excerpts/0/markdown | resolvers.excerpts[0].markdown is required
          {"resolvers":{"extensions":[{"template":""}]}} | /resolvers/extensions/0/extensionKey | resolvers.extensions[0].extensionKey is required
          {"resolvers":{"extensions":[{"extensionKey":"a"}]}} | /resolvers/extensions/0/template | resolvers.extensions[0].template is required
          """)
  void invalid_configuration_says_what_to_fix_and_where(
      String json, @Nullable String path, String problem) {
    assertThatExceptionOfType(AdfException.class)
        .isThrownBy(() -> ConversionOptions.fromJson(json))
        .withMessage("INVALID_OPTIONS%s: %s".formatted(path == null ? "" : " at " + path, problem))
        .satisfies(
            failure ->
                assertThat(failure.diagnostics())
                    .extracting(Diagnostic::code, Diagnostic::path)
                    .containsExactly(
                        tuple(Diagnostic.Code.INVALID_OPTIONS, path == null ? "" : path)));
    assertThat(SCHEMA.validate(JsonMapper.shared().readTree(json))).isNotEmpty();
  }

  @Test
  void malformed_json_is_an_invalid_configuration() {
    assertThatExceptionOfType(AdfException.class)
        .isThrownBy(() -> ConversionOptions.fromJson("{\n  markdown: {}}"))
        .withMessage("INVALID_OPTIONS: Not readable as JSON at line 2, column 3.")
        .satisfies(
            failure -> {
              var diagnostic = failure.diagnostics().getFirst();
              assertThat(diagnostic.details())
                  .containsExactly(entry("line", "2"), entry("column", "3"));
              assertThat(diagnostic.cause()).isInstanceOf(JsonException.class);
            });
  }

  @Test
  void invalid_configuration_can_be_written_as_a_failed_result() {
    var failure =
        catchThrowableOfType(
            AdfException.class, () -> ConversionOptions.fromJson("{\"markdown\":1}"));

    var result = JsonMapper.shared().readTree(ResultJson.write(MarkdownResult.failed(failure)));

    assertThat(result.path("ok").asBoolean()).isFalse();
    assertThat(result.path("body").asString()).isEmpty();
    assertThat(result.at("/diagnostics/0/path").asString()).isEqualTo("/markdown");
    assertThat(result.path("error").asString())
        .isEqualTo("INVALID_OPTIONS at /markdown: markdown must be an object");
  }

  private static Schema schema() {
    try {
      return SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
          .getSchema(
              Files.readString(Path.of("../docs/schemas/v2/conversion-options.schema.json")));
    } catch (IOException missing) {
      throw new UncheckedIOException(missing);
    }
  }
}
