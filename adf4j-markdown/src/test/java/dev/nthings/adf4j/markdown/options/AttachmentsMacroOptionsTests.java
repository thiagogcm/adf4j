package dev.nthings.adf4j.markdown.options;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.ConversionOptions;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.result.Diagnostic;
import java.util.List;
import org.junit.jupiter.api.Test;

class AttachmentsMacroOptionsTests {

  private static final String ATTACHMENTS_MACRO =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "extension",
            "attrs": {
              "extensionType": "com.atlassian.confluence.macro.core",
              "extensionKey": "attachments",
              "parameters": { "macroParams": {} }
            }
          }
        ]
      }
      """;

  private static final List<AttachmentEntry> INVENTORY =
      List.of(
          AttachmentEntry.of("file-1").withTitle("spec.pdf").withMediaType("application/pdf"),
          AttachmentEntry.of("file-2").withTitle("diagram.png").withMediaType("image/png"));

  private static ConversionOptions withInventory(List<AttachmentEntry> references) {
    return ConversionOptions.defaults().withAttachments(references);
  }

  @Test
  void without_an_attachment_context_the_macro_keeps_its_placeholder() {
    var result = AdfToMarkdown.create().convert(ATTACHMENTS_MACRO);

    assertThat(result.body())
        .contains("\\[Extension: com.atlassian.confluence.macro.core/attachments\\]");
    assertThat(result.diagnostics())
        .singleElement()
        .satisfies(
            d -> {
              assertThat(d.code()).isEqualTo(Diagnostic.Code.ATTACHMENT_INVENTORY_MISSING);
              assertThat(d.impact()).isEqualTo(Diagnostic.Impact.PLACEHOLDER);
            });
  }

  @Test
  void a_supplied_inventory_expands_to_a_list_of_attachment_links() {
    var result = AdfToMarkdown.with(withInventory(INVENTORY)).convert(ATTACHMENTS_MACRO);

    assertThat(result.body())
        .isEqualTo(
            """
        - [spec.pdf](attachment:file-1)
        - [diagram.png](attachment:file-2)""");
    assertThat(result.diagnostics())
        .extracting(Diagnostic::code)
        .containsOnly(Diagnostic.Code.ATTACHMENT_UNRESOLVED);
  }

  @Test
  void a_file_resolver_supplies_the_link_destinations() {
    var options =
        withInventory(INVENTORY)
            .withFileResolver(request -> "files/" + request.attachment().title());

    var result = AdfToMarkdown.with(options).convert(ATTACHMENTS_MACRO);

    assertThat(result.body())
        .isEqualTo(
            """
        - [spec.pdf](files/spec.pdf)
        - [diagram.png](files/diagram.png)""");
  }

  @Test
  void an_authoritative_empty_inventory_renders_as_nothing() {
    var result = AdfToMarkdown.with(withInventory(List.of())).convert(ATTACHMENTS_MACRO);

    assertThat(result.body()).isEmpty();
    assertThat(result.diagnostics()).isEmpty();
  }

  @Test
  void a_title_less_entry_is_listed_and_referenced_under_its_file_id() {
    var inventory =
        List.of(
            AttachmentEntry.of("file-1").withDownloadUrl("https://cdn.example.com/1"),
            AttachmentEntry.of("file-2").withTitle("  "));
    var converter = AdfToMarkdown.with(withInventory(inventory));

    var result = converter.convert(ATTACHMENTS_MACRO);

    assertThat(result.body())
        .isEqualTo(
            """
            - [file-1](https://cdn.example.com/1)
            - [file-2](attachment:file-2)""");
    assertThat(result.metadata().referencedFileIds()).containsExactly("file-1", "file-2");
  }

  @Test
  void attachments_sharing_a_title_are_both_listed() {
    var inventory =
        List.of(
            AttachmentEntry.of("file-1").withTitle("report.pdf").withMediaType("application/pdf"),
            AttachmentEntry.of("file-2")
                .withTitle(" REPORT.pdf ")
                .withMediaType("application/pdf"));

    var result = AdfToMarkdown.with(withInventory(inventory)).convert(ATTACHMENTS_MACRO);

    assertThat(result.body())
        .isEqualTo(
            """
            - [report.pdf](attachment:file-1)
            - [ REPORT.pdf ](attachment:file-2)""");
    assertThat(result.metadata().referencedFileIds()).containsExactly("file-1", "file-2");
  }

  @Test
  void without_a_context_the_macro_contributes_no_attachment_refs() {
    var metadata = AdfToMarkdown.create().analyze(AdfJson.parse(ATTACHMENTS_MACRO)).metadata();

    assertThat(metadata.attachments()).isEmpty();
  }
}
