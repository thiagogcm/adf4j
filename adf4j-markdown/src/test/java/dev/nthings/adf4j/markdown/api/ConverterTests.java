package dev.nthings.adf4j.markdown.api;

import static dev.nthings.adf4j.ast.Adf.PanelType;
import static dev.nthings.adf4j.ast.Adf.bulletList;
import static dev.nthings.adf4j.ast.Adf.codeBlock;
import static dev.nthings.adf4j.ast.Adf.date;
import static dev.nthings.adf4j.ast.Adf.doc;
import static dev.nthings.adf4j.ast.Adf.extension;
import static dev.nthings.adf4j.ast.Adf.heading;
import static dev.nthings.adf4j.ast.Adf.link;
import static dev.nthings.adf4j.ast.Adf.listItem;
import static dev.nthings.adf4j.ast.Adf.macroParameters;
import static dev.nthings.adf4j.ast.Adf.media;
import static dev.nthings.adf4j.ast.Adf.mediaSingle;
import static dev.nthings.adf4j.ast.Adf.mention;
import static dev.nthings.adf4j.ast.Adf.panel;
import static dev.nthings.adf4j.ast.Adf.paragraph;
import static dev.nthings.adf4j.ast.Adf.strong;
import static dev.nthings.adf4j.ast.Adf.table;
import static dev.nthings.adf4j.ast.Adf.tableCell;
import static dev.nthings.adf4j.ast.Adf.tableHeader;
import static dev.nthings.adf4j.ast.Adf.tableRow;
import static dev.nthings.adf4j.ast.Adf.text;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import dev.nthings.adf4j.AdfAnalysis;
import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.metadata.ContentMetadata;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.result.AdfException;
import dev.nthings.adf4j.result.Diagnostic;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/// The `AdfToMarkdown` entry points: every input form converts the same way, failures
/// come back as diagnostics, and a converter is bound to its options.
class ConverterTests {

  private static final AdfToMarkdown CONVERTER = AdfToMarkdown.create();

  // A file media node with an id but no url, so the output depends on the media resolver.
  private static final String FILE_MEDIA =
      """
      {"type": "doc", "version": 1, "content": [
        {"type": "mediaSingle", "attrs": {"layout": "center"}, "content": [
          {"type": "media", "attrs": {"type": "file", "id": "abc-123", "alt": "diagram",
                                      "__fileName": "diagram.png"}}
        ]}
      ]}
      """;

  // A media node plus a viewpdf macro that names its attachment only by title.
  private static final String MEDIA_AND_MACRO =
      AdfJson.write(
          doc(
              mediaSingle(media("asset-1", "c")),
              extension(
                  "com.atlassian.confluence.macro.core",
                  "viewpdf",
                  macroParameters(Map.of("name", "guide.pdf")))));

  @Test
  void json_parse_results_and_documents_convert_identically() {
    var parsed = AdfJson.parse(MEDIA_AND_MACRO);

    var fromJson = CONVERTER.convert(MEDIA_AND_MACRO);

    assertThat(fromJson.isSuccess()).isTrue();
    assertThat(fromJson.body()).isEqualTo("[file](media:c/asset-1)\n\n\\[PDF: guide.pdf\\]");
    assertThat(CONVERTER.convert(parsed)).isEqualTo(fromJson);
    assertThat(CONVERTER.convert(parsed.document())).isEqualTo(fromJson);
  }

  @Test
  void blank_and_invalid_input_fail_with_an_empty_body_and_a_located_error() {
    var blank = CONVERTER.convert("   ");
    var notADocument = CONVERTER.convert("{\"type\":\"paragraph\",\"version\":1,\"content\":[]}");

    assertThat(blank.isSuccess()).isFalse();
    assertThat(blank.body()).isEmpty();
    assertThat(blank.metadata()).isEqualTo(ContentMetadata.empty());
    assertThat(blank.diagnostics())
        .extracting(Diagnostic::code)
        .containsExactly(Diagnostic.Code.EMPTY_INPUT);
    assertThat(CONVERTER.convert((String) null)).isEqualTo(blank);

    assertThat(notADocument.body()).isEmpty();
    assertThat(notADocument.diagnostics())
        .singleElement()
        .satisfies(
            issue -> {
              assertThat(issue.code()).isEqualTo(Diagnostic.Code.INVALID_ROOT_NODE);
              assertThat(issue.path()).isEqualTo("/type");
            });
  }

  @Test
  void require_success_returns_the_result_or_throws_the_failure_it_reports() {
    var converted = CONVERTER.convert(MEDIA_AND_MACRO);
    var parsed = AdfJson.parse(MEDIA_AND_MACRO);
    var blank = CONVERTER.convert("");

    assertThat(converted.requireSuccess()).isSameAs(converted);
    assertThat(parsed.requireSuccess()).isSameAs(parsed);
    assertThatExceptionOfType(AdfException.class)
        .isThrownBy(blank::requireSuccess)
        .isNotInstanceOf(IllegalArgumentException.class)
        .satisfies(failure -> assertThat(failure.diagnostics()).isEqualTo(blank.diagnostics()));
  }

  @Test
  void null_input_fails_like_blank_input() {
    String missing = null;

    assertThat(CONVERTER.convert(missing)).isEqualTo(CONVERTER.convert(""));
  }

  @Test
  void a_document_parsed_once_renders_repeatedly_under_different_options() {
    var parsed = AdfJson.parse(FILE_MEDIA);

    var was = withFileResolver("v1/").convert(parsed);
    var is = withFileResolver("v2/").convert(parsed);

    assertThat(was.body()).isEqualTo("![diagram](v1/abc-123)");
    assertThat(is.body()).isEqualTo("![diagram](v2/abc-123)");
  }

  @Test
  void a_parse_result_carries_its_warnings_into_each_render() {
    var parsed =
        AdfJson.parse(
            """
            {"type": "doc", "version": 2, "content": [
              {"type": "paragraph", "content": [{"type": "text", "text": "Hi"}]}
            ]}
            """);

    var result = CONVERTER.convert(parsed);

    assertThat(result.body()).isEqualTo("Hi");
    assertThat(result.isSuccess()).isTrue();
    assertThat(result.hasWarnings()).isTrue();
    assertThat(result.diagnostics())
        .isEqualTo(parsed.diagnostics())
        .extracting(Diagnostic::code)
        .containsExactly(Diagnostic.Code.UNSUPPORTED_VERSION);
  }

  @Test
  void an_invalid_parse_result_converts_to_its_own_diagnostics() {
    var parsed = AdfJson.parse("{\"type\":\"paragraph\",\"version\":1,\"content\":[]}");

    var converted = CONVERTER.convert(parsed);

    assertThat(converted.body()).isEmpty();
    assertThat(converted.diagnostics()).isEqualTo(parsed.diagnostics());
    assertThat(converted.metadata()).isEqualTo(ContentMetadata.empty());
  }

  @Test
  void a_conversion_and_an_analysis_report_the_same_metadata() {
    var json =
        AdfJson.write(
            doc(heading(2, "Files"), mediaSingle(media("asset-1", "c")), paragraph(text("End"))));
    var context =
        DocumentContext.of(
            "Guide", List.of(AttachmentEntry.of("asset-1").withDownloadUrl("files/a.png")));

    var converted = CONVERTER.convert(json, context);

    assertThat(converted.metadata().referencedFileIds()).containsExactly("asset-1");
    assertThat(converted.metadata()).isEqualTo(AdfAnalysis.analyze(json, context).metadata());
  }

  @Test
  void only_convert_reports_what_the_output_loses() {
    var json =
        """
        {"type": "doc", "version": 2, "content": [
          {"type": "mysteryBlock"},
          {"type": "paragraph", "content": [
            {"type": "text", "text": "Hi", "marks": [{"type": "futureMark"}]}]}
        ]}
        """;

    assertThat(AdfAnalysis.analyze(json).diagnostics())
        .extracting(Diagnostic::code)
        .containsExactly(Diagnostic.Code.UNSUPPORTED_VERSION);
    assertThat(CONVERTER.convert(json).diagnostics())
        .extracting(Diagnostic::code)
        .containsExactly(
            Diagnostic.Code.UNSUPPORTED_VERSION,
            Diagnostic.Code.UNKNOWN_NODE_PLACEHOLDER,
            Diagnostic.Code.UNKNOWN_MARK_DROPPED);
  }

  @Test
  void every_input_form_takes_the_same_context() {
    var context =
        DocumentContext.of(
            "Guide", List.of(AttachmentEntry.of("asset-1").withDownloadUrl("files/a.png")));
    var parsed = AdfJson.parse(MEDIA_AND_MACRO);

    var converted = CONVERTER.convert(MEDIA_AND_MACRO, context);
    assertThat(converted.body()).startsWith("# Guide\n\n").contains("(files/a.png)");
    assertThat(CONVERTER.convert(parsed, context)).isEqualTo(converted);
    assertThat(CONVERTER.convert(parsed.document(), context)).isEqualTo(converted);
  }

  private static AdfToMarkdown withFileResolver(String prefix) {
    return AdfToMarkdown.builder()
        .resolvers(r -> r.files(request -> prefix + request.fileId()))
        .build();
  }

  @Test
  void a_built_document_renders_like_a_parsed_one() {
    var document =
        doc(
            heading(2, "Release notes"),
            paragraph(
                text("Shipped by "),
                mention("id", "@Ana"),
                text(" on "),
                date(LocalDate.of(2026, 11, 1))),
            bulletList(
                listItem(paragraph(text("Faster", strong()), text(" search"))),
                listItem(paragraph(text("Docs", link("https://docs.example"))))),
            panel(PanelType.WARNING, paragraph("Restart required")),
            codeBlock("java", "var x = 1;"),
            table(
                tableRow(tableHeader("Task"), tableHeader("Owner")),
                tableRow(tableCell("Search"), tableCell(""))));

    assertThat(AdfToMarkdown.create().convert(document).body())
        .isEqualTo(
            """
            ## Release notes

            Shipped by @Ana on 2026-11-01

            - **Faster** search
            - [Docs](https://docs.example)

            > [!WARNING]
            > Restart required

            ```java
            var x = 1;
            ```

            | Task   | Owner |
            | ------ | ----- |
            | Search |       |""");
  }

  // The nesting cap stops stack overflow in parse and render, and realistic depth converts.
  @Test
  void nesting_past_the_cap_degrades_to_invalid_json_while_realistic_depth_converts() {
    var converter = AdfToMarkdown.create();

    var deep = converter.convert(nestedBlockquotes(700));
    var realistic = converter.convert(nestedBlockquotes(20));

    assertThat(deep.body()).isEmpty();
    assertThat(deep.diagnostics())
        .extracting(Diagnostic::code)
        .containsExactly(Diagnostic.Code.INVALID_JSON);
    assertThat(realistic.diagnostics()).isEmpty();
    assertThat(realistic.body()).isEqualTo("> ".repeat(20) + "deep");
  }

  private static String nestedBlockquotes(int depth) {
    var open = "{\"type\":\"blockquote\",\"content\":[".repeat(depth);
    var leaf = "{\"type\":\"paragraph\",\"content\":[{\"type\":\"text\",\"text\":\"deep\"}]}";
    return "{\"type\":\"doc\",\"version\":1,\"content\":["
        + open
        + leaf
        + "]}".repeat(depth)
        + "]}";
  }
}
