package dev.nthings.adf4j.validation;

import static dev.nthings.adf4j.ast.Adf.alignment;
import static dev.nthings.adf4j.ast.Adf.bulletList;
import static dev.nthings.adf4j.ast.Adf.code;
import static dev.nthings.adf4j.ast.Adf.doc;
import static dev.nthings.adf4j.ast.Adf.link;
import static dev.nthings.adf4j.ast.Adf.listItem;
import static dev.nthings.adf4j.ast.Adf.panel;
import static dev.nthings.adf4j.ast.Adf.paragraph;
import static dev.nthings.adf4j.ast.Adf.text;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.ast.PanelType;
import dev.nthings.adf4j.ast.TextAlign;
import dev.nthings.adf4j.ast.UnknownBlock;
import dev.nthings.adf4j.result.AdfException;
import dev.nthings.adf4j.result.Diagnostic;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/// Documents validate before submission, and unreadable input reports the parser's errors.
class AdfValidationTests {

  @Test
  void editing_a_parsed_document_can_be_checked_before_submission() {
    var input = AdfJson.write(doc(panel(PanelType.INFO, paragraph("Read this"))));
    var parsed = AdfJson.parse(input).requireDocument();
    var edited = parsed.append(paragraph("Reviewed"));
    assertThat(AdfValidation.validate(edited).isSuccess()).isTrue();

    var invalid =
        doc(panel(PanelType.INFO, paragraph("Read this").withMarks(alignment(TextAlign.CENTER))));
    var json = AdfJson.write(invalid);
    // The parser must preserve imported data, even when a product would reject it.
    assertThat(AdfJson.write(AdfJson.parse(json).requireDocument())).isEqualTo(json);
    var validation = AdfValidation.validate(json);
    assertThat(validation.isSuccess()).isFalse();
    assertThat(validation.diagnostics())
        .anySatisfy(d -> assertThat(d.path()).isEqualTo("/content/0/content/0/marks"));
    assertThatThrownBy(() -> AdfValidation.requireValid(invalid)).isInstanceOf(AdfException.class);
  }

  @Test
  void a_code_mark_may_combine_with_a_link() {
    var document = doc(paragraph(text("code", code(), link("https://example.com"))));

    assertThat(AdfValidation.validate(document).isSuccess()).isTrue();
    assertThat(AdfValidation.requireValid(document)).isSameAs(document);
  }

  @Test
  void multi_branch_marked_nodes_validate_in_both_json_and_document_forms() {
    var json =
        documentOf(
            "{'type':'expand','attrs':{'title':'Details'},'marks':[{'type':'breakout','attrs':{'mode':'wide'}}],"
                + "'content':[{'type':'paragraph','content':[{'type':'text','text':'hi','marks':[{'type':'code'}]}]}]},"
                + "{'type':'paragraph','marks':[{'type':'indentation','attrs':{'level':1}}],'content':[{'type':'text','text':'x'}]},"
                + "{'type':'heading','attrs':{'level':2},'marks':[{'type':'alignment','attrs':{'align':'center'}}],'content':[{'type':'text','text':'H'}]}");
    var parsed = AdfJson.parse(json).requireDocument();

    assertThat(AdfValidation.validate(json).isSuccess()).isTrue();
    assertThat(AdfValidation.validate(parsed).isSuccess()).isTrue();
  }

  @Test
  void requiring_valid_json_returns_the_parsed_document_or_throws_what_validate_reports() {
    var valid = AdfJson.write(doc(paragraph("Read this")));
    var invalid =
        AdfJson.write(
            doc(
                panel(
                    PanelType.INFO,
                    paragraph("Read this").withMarks(alignment(TextAlign.CENTER)))));

    assertThat(AdfValidation.requireValid(valid)).isEqualTo(AdfJson.parse(valid).document());
    for (var json : new String[] {invalid, "{ not json", " ", null}) {
      assertThatThrownBy(() -> AdfValidation.requireValid(json))
          .isInstanceOfSatisfying(
              AdfException.class,
              failure ->
                  assertThat(failure.diagnostics())
                      .isNotEmpty()
                      .extracting(Diagnostic::code)
                      .isEqualTo(
                          AdfValidation.validate(json).diagnostics().stream()
                              .map(Diagnostic::code)
                              .toList()));
    }
  }

  @Test
  void a_successful_validation_returns_itself() {
    var validation = AdfValidation.validate(AdfJson.write(doc(paragraph("Read this"))));

    assertThat(validation.requireSuccess()).isSameAs(validation);
  }

  @Test
  void a_document_with_an_unknown_node_is_a_schema_violation() {
    var document = new AdfDocument(1, List.of(UnknownBlock.of("{\"type\":\"mystery\"}")));

    var validation = AdfValidation.validate(document);

    assertThat(validation.diagnostics())
        .isNotEmpty()
        .extracting(Diagnostic::code)
        .containsOnly(Diagnostic.Code.SCHEMA_VIOLATION);
  }

  @Test
  void a_document_nested_too_deeply_to_be_read_back_is_invalid() {
    var list = bulletList(listItem("x"));
    for (var i = 0; i < 30; i++) {
      list = bulletList(listItem(list));
    }

    assertThat(AdfValidation.validate(doc(list)).diagnostics())
        .extracting(Diagnostic::code)
        .containsExactly(Diagnostic.Code.INVALID_JSON);
  }

  /// Each document has one mistake, so it gets one diagnostic: the mistake itself.
  @ParameterizedTest
  @MethodSource
  void one_mistake_gives_one_diagnostic(String content, String path, String message) {
    var validation = AdfValidation.validate(documentOf(content));

    assertThat(validation.diagnostics())
        .extracting(Diagnostic::path, Diagnostic::message)
        .containsExactly(tuple(path, message));
  }

  static Stream<Arguments> one_mistake_gives_one_diagnostic() {
    return Stream.of(
        arguments(
            "{'type':'paragraph','content':[{'type':'text'}]}",
            "/content/0/content/0",
            "required property 'text' not found"),
        arguments(
            "{'type':'paragraph'},{'type':'mystery'}",
            "/content/1/type",
            "\"mystery\" is not allowed here. Allowed: blockCard, blockquote, bodiedExtension,"
                + " bodiedSyncBlock, bulletList, codeBlock, decisionList, embedCard, expand,"
                + " extension, heading, layoutSection, mediaGroup, mediaSingle, orderedList, panel,"
                + " paragraph, rule, syncBlock, table, taskList."),
        arguments("7", "/content/0", "integer found, object expected"),
        arguments("{'content':[]}", "/content/0", "required property 'type' not found"),
        arguments(
            "{'type':'paragraph','marks':[{'type':'alignment'}]}",
            "/content/0/marks/0",
            "required property 'attrs' not found"),
        arguments(
            "{'type':'mediaSingle','attrs':{'layout':'center'},'content':["
                + "{'type':'media','attrs':{'type':'video'}}]}",
            "/content/0/content/0/attrs/type",
            "\"video\" is not allowed here. Allowed: external, file, link."));
  }

  @Test
  void alternatives_that_are_equally_close_are_all_reported() {
    var strongCode =
        documentOf(
            "{'type':'paragraph','content':[{'type':'text','text':'x',"
                + "'marks':[{'type':'strong'},{'type':'code'}]}]}");

    assertThat(AdfValidation.validate(strongCode).diagnostics())
        .extracting(Diagnostic::path)
        .containsExactly("/content/0/content/0/marks/1/type", "/content/0/content/0/marks/0/type");
  }

  @Test
  void nested_nodes_without_a_type_are_rejected_at_the_outermost_one() {
    var depth = 40;
    var nested = "{'content':[".repeat(depth) + "]}".repeat(depth);

    var validation =
        assertTimeoutPreemptively(
            Duration.ofSeconds(10), () -> AdfValidation.validate(documentOf(nested)));

    assertThat(validation.diagnostics())
        .extracting(Diagnostic::path, Diagnostic::message)
        .containsExactly(tuple("/content/0", "required property 'type' not found"));
  }

  @Test
  void messages_are_in_english_whatever_the_default_locale() {
    var before = Locale.getDefault();
    Locale.setDefault(Locale.GERMAN);
    try {
      assertThat(AdfValidation.validate(documentOf("7")).diagnostics())
          .extracting(Diagnostic::message)
          .containsExactly("integer found, object expected");
    } finally {
      Locale.setDefault(before);
    }
  }

  private static String documentOf(String content) {
    return "{'type':'doc','version':1,'content':[%s]}".formatted(content).replace('\'', '"');
  }

  @Test
  void unreadable_input_reports_the_parse_errors() {
    for (var missing : new String[] {null, ""}) {
      assertThat(AdfValidation.validate(missing).diagnostics())
          .extracting(Diagnostic::code)
          .containsExactly(Diagnostic.Code.EMPTY_INPUT);
    }
    assertThat(AdfValidation.validate("{ not json").diagnostics())
        .extracting(Diagnostic::code)
        .containsExactly(Diagnostic.Code.INVALID_JSON);
    assertThat(
            AdfValidation.validate("{\"type\":\"paragraph\",\"version\":1,\"content\":[]}")
                .diagnostics())
        .extracting(Diagnostic::code)
        .containsExactly(Diagnostic.Code.INVALID_ROOT_NODE);
  }
}
