package dev.nthings.adf4j.internal;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.options.AttachmentEntry;
import java.util.List;
import org.junit.jupiter.api.Test;

class AttachmentInventoryTests {

  @Test
  void titles_match_case_insensitively_and_trimmed_and_the_first_entry_wins() {
    var first =
        AttachmentEntry.of("file-1").withTitle("Guide.PDF").withMediaType("application/pdf");
    var second =
        AttachmentEntry.of("file-2")
            .withTitle(" guide.pdf ")
            .withMediaType("application/octet-stream");

    var inventory = AttachmentInventory.from(List.of(first, second));

    assertThat(inventory.byTitle(" GUIDE.pdf")).isSameAs(first);
  }

  @Test
  void attachments_sharing_a_title_both_stay_reachable_by_file_id() {
    var first = AttachmentEntry.of("file-1").withTitle("report.pdf").withDownloadUrl("https://x/1");
    var second =
        AttachmentEntry.of("file-2").withTitle("report.pdf").withDownloadUrl("https://x/2");

    var inventory = AttachmentInventory.from(List.of(first, second));

    assertThat(inventory.entries()).containsExactly(first, second);
    assertThat(inventory.byFileId("file-1")).isSameAs(first);
    assertThat(inventory.byFileId("file-2")).isSameAs(second);
  }

  @Test
  void a_title_less_entry_is_kept_and_resolves_by_file_id_only() {
    var untitled = AttachmentEntry.of("file-1").withDownloadUrl("https://x/1");
    var blank = AttachmentEntry.of("file-2").withTitle("   ");

    var inventory = AttachmentInventory.from(List.of(untitled, blank));

    assertThat(inventory.entries()).containsExactly(untitled, blank);
    assertThat(inventory.byFileId("file-1")).isSameAs(untitled);
    assertThat(inventory.byFileId("file-2")).isSameAs(blank);
    assertThat(inventory.byTitle("   ")).isNull();
    assertThat(inventory.byTitle(null)).isNull();
  }

  @Test
  void file_ids_are_the_identity_matched_case_insensitively_and_trimmed() {
    var first = AttachmentEntry.of("File-1").withTitle("a.pdf");
    var duplicate = AttachmentEntry.of(" file-1 ").withTitle("b.pdf");

    var inventory = AttachmentInventory.from(List.of(first, duplicate));

    assertThat(inventory.entries()).containsExactly(first);
    assertThat(inventory.byFileId(" FILE-1 ")).isSameAs(first);
    assertThat(inventory.byTitle("b.pdf")).isNull();
    assertThat(inventory.byFileId(null)).isNull();
    assertThat(inventory.byFileId("  ")).isNull();
  }
}
