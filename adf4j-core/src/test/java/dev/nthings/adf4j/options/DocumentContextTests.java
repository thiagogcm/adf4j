package dev.nthings.adf4j.options;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class DocumentContextTests {

  @Test
  void attachments_distinguish_unknown_from_empty_and_are_copied_in_order() {
    var attachments =
        new ArrayList<>(
            List.of(AttachmentEntry.of("b").withTitle("b.pdf"), AttachmentEntry.of("a")));
    var expected = List.copyOf(attachments);

    var context = DocumentContext.of("Guide", attachments);
    attachments.clear();

    assertThat(context.attachments()).containsExactlyElementsOf(expected);
    assertThat(context.withAttachments(List.of()).attachments()).isEmpty();
    assertThat(context.withAttachments(null).attachments()).isNull();
    assertThat(DocumentContext.empty().attachments()).isNull();
  }

  @Test
  void withers_change_one_field() {
    var attachments = List.of(AttachmentEntry.of("a"));

    var context =
        DocumentContext.empty().withId("7").withTitle("Guide").withAttachments(attachments);

    assertThat(context.id()).isEqualTo("7");
    assertThat(context.withId(null)).isEqualTo(DocumentContext.of("Guide", attachments));
    assertThat(context.withTitle(null))
        .isEqualTo(DocumentContext.of(null, attachments).withId("7"));
    assertThat(DocumentContext.empty().id()).isNull();
    assertThat(DocumentContext.empty().title()).isNull();
  }
}
