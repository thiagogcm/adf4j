package dev.nthings.adf4j.markdown.options;

import static dev.nthings.adf4j.markdown.testing.AdfSnippets.doc;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.macro;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.MarkdownResult;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.result.Diagnostic;
import java.util.List;
import org.junit.jupiter.api.Test;

class AttachmentsMacroOptionsTests {

  private static final String ATTACHMENTS_MACRO = doc(macro("extension", "attachments", "{}"));

  private static MarkdownResult convert(AdfToMarkdown converter, AttachmentEntry... attachments) {
    return converter.convert(
        ATTACHMENTS_MACRO, DocumentContext.empty().withAttachments(List.of(attachments)));
  }

  @Test
  void a_supplied_inventory_expands_to_a_list_of_attachment_links() {
    var result =
        convert(
            AdfToMarkdown.create(),
            AttachmentEntry.of("file-1").withTitle("spec.pdf"),
            AttachmentEntry.of("file-2")
                .withTitle("diagram.png")
                .withDownloadUrl("https://cdn.example.com/2"));

    assertThat(result.body())
        .isEqualTo(
            """
            - [spec.pdf](attachment:file-1)
            - [diagram.png](https://cdn.example.com/2)""");
    assertThat(result.diagnostics())
        .extracting(Diagnostic::code)
        .containsExactly(Diagnostic.Code.ATTACHMENT_UNRESOLVED);
  }

  @Test
  void a_file_resolver_supplies_the_link_destinations() {
    var converter =
        AdfToMarkdown.builder()
            .resolvers(r -> r.files(request -> "files/" + request.attachment().title()))
            .build();

    assertThat(convert(converter, AttachmentEntry.of("file-1").withTitle("spec.pdf")).body())
        .isEqualTo("- [spec.pdf](files/spec.pdf)");
  }

  @Test
  void an_authoritative_empty_inventory_renders_as_nothing() {
    var result = convert(AdfToMarkdown.create());

    assertThat(result.body()).isEmpty();
    assertThat(result.diagnostics()).isEmpty();
  }

  @Test
  void every_entry_is_listed_and_referenced_even_untitled_or_sharing_a_title() {
    var result =
        convert(
            AdfToMarkdown.create(),
            AttachmentEntry.of("file-1").withTitle("report.pdf"),
            AttachmentEntry.of("file-2").withTitle(" REPORT.pdf "),
            AttachmentEntry.of("file-3"),
            AttachmentEntry.of("file-4").withTitle("  "));

    assertThat(result.body())
        .isEqualTo(
            """
            - [report.pdf](attachment:file-1)
            - [ REPORT.pdf ](attachment:file-2)
            - [file-3](attachment:file-3)
            - [file-4](attachment:file-4)""");
    assertThat(result.metadata().referencedFileIds())
        .containsExactly("file-1", "file-2", "file-3", "file-4");
  }

  @Test
  void without_an_inventory_the_macro_contributes_no_attachment_refs() {
    var metadata = AdfToMarkdown.create().convert(ATTACHMENTS_MACRO).metadata();

    assertThat(metadata.attachments()).isEmpty();
  }
}
