package dev.nthings.adf4j.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import dev.nthings.adf4j.ast.Attributes;
import dev.nthings.adf4j.options.AttachmentEntry;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.FieldSource;
import org.junit.jupiter.params.provider.ValueSource;

/// Confluence heuristics shared by analysis and rendering: page ids of links, attachment matching
/// for macros, and media types from file names.
class ConfluenceHelpersTests {

  private static final List<Arguments> confluence_page_id_urls =
      List.of(
          argumentSet(
              "canonical page URL",
              "https://example.atlassian.net/wiki/spaces/OF/pages/12345",
              "12345"),
          argumentSet(
              "edit URL",
              "https://example.atlassian.net/wiki/spaces/OF/pages/edit-v2/67890?draftShareId=abc",
              "67890"),
          argumentSet(
              "relative URL with fragment", "/wiki/spaces/OF/pages/54321/Runbook#details", "54321"),
          argumentSet(
              "folder URL",
              "https://example.atlassian.net/wiki/spaces/OF/folder/2468?atlOrigin=abc",
              "2468"),
          argumentSet(
              "viewpage URL",
              "https://example.atlassian.net/wiki/pages/viewpage.action?pageId=13579",
              "13579"),
          argumentSet(
              "viewpage URL with other parameters",
              "/wiki/pages/viewpage.action?spaceKey=OF&pageId=13579&src=search#details",
              "13579"),
          argumentSet(
              "viewpage URL that names no id",
              "/wiki/pages/viewpage.action?spaceKey=OF&title=Runbook#&pageId=13579",
              null),
          argumentSet("short URL", "https://example.atlassian.net/wiki/x/AfIFKgE", "5000000001"),
          argumentSet("short URL with fragment", "/wiki/x/OTA/?src=mail#details", "12345"),
          argumentSet("short URL with - for /", "/wiki/x/--8", "65535"),
          argumentSet("short URL with _ for +", "/wiki/x/____", "12513275"),
          argumentSet("short URL of id zero", "/wiki/x/A", null),
          argumentSet("short URL past the largest id", "/wiki/x/-----------", null),
          argumentSet("key too long for an id", "/wiki/x/AfIFKgEAAAAA", null),
          argumentSet("short path of another site", "https://example.com/x/AfIFKgE", null),
          argumentSet("share URL", "https://example.atlassian.net/l/cp/AfIFKgE1", null),
          argumentSet("external URL", "https://external.example.com/docs", null));

  private static final List<Arguments> media_type_inference =
      List.of(
          argumentSet("plain filename", "diagram.png", "image/png"),
          argumentSet(
              "url with query string",
              "https://example.com/diagram.png?width=200&v=2",
              "image/png"),
          argumentSet("url with fragment", "https://example.com/diagram.png#fig1", "image/png"),
          argumentSet(
              "extension only in query string is ignored",
              "https://cdn.example.com/media/abc123?token=x.pdf",
              null),
          argumentSet("url without an extension", "https://cdn.example.com/v1.2/photo", null),
          argumentSet("name that ends with a dot", "diagram.", null),
          argumentSet("tiff image", "scan.tif", "image/tiff"),
          argumentSet("tiff long extension", "scan.tiff", "image/tiff"),
          argumentSet("jfif image", "scan.jfif", "image/jpeg"),
          argumentSet(
              "office document",
              "report.docx",
              "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
          argumentSet("video", "demo.mp4", "video/mp4"),
          argumentSet("archive", "backup.7z", "application/x-7z-compressed"),
          argumentSet("type known only to the JVM is not guessed", "module.wasm", null));

  @ParameterizedTest(name = "{argumentSetName}")
  @FieldSource("confluence_page_id_urls")
  void a_page_url_names_its_page(String url, String pageId) {
    assertThat(ConfluenceSupport.pageNodeId(url, Attributes.empty())).isEqualTo(pageId);
  }

  @ParameterizedTest
  @CsvSource({
    "https://example.atlassian.net/wiki/display/DOCS/Release+notes, DOCS, Release notes",
    "/wiki/display/DOCS/R%26D+100%25+C%2B%2B/?src=mail#R&D-Scope, DOCS, R&D 100% C++",
    "/wiki/display/%7Eana/Caf%C3%A9, ~ana, Café",
    "/wiki/pages/viewpage.action?spaceKey=DOCS&title=What%3F#Scope, DOCS, What?",
    "/wiki/pages/viewpage.action?src=mail&title=Release+notes&spaceKey=DOCS, DOCS, Release notes"
  })
  void a_url_without_an_id_names_its_page_by_title(String url, String spaceKey, String title) {
    assertThat(ConfluenceSupport.linkedPage(url, Attributes.empty()))
        .isEqualTo(new LinkedPage.ByTitle(spaceKey, title, url));
    assertThat(ConfluenceSupport.pageNodeId(url, Attributes.empty())).isNull();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "/wiki/display/DOCS",
        "/wiki/display/DOCS/2026/12/24/News",
        "/wiki/display/DOCS/100%",
        "/wiki/display/DOCS/+",
        "/wiki/pages/viewpage.action?title=Release+notes",
        "/wiki/pages/viewpage.action?spaceKey=DOCS&title=",
        "/wiki/pages/createpage.action?spaceKey=DOCS&title=Release+notes",
        "https://example.com/display/DOCS/Release+notes"
      })
  void a_url_that_names_no_single_page_is_not_a_page(String url) {
    assertThat(ConfluenceSupport.linkedPage(url, Attributes.empty())).isNull();
  }

  @Test
  void link_metadata_with_an_id_wins_over_the_title_in_the_url() {
    var url = "/wiki/display/DOCS/Release+notes";

    assertThat(ConfluenceSupport.linkedPage(url, metadata(Map.of("contentId", "42"))))
        .isEqualTo(new LinkedPage.ById("42"));
  }

  @Test
  void a_hostile_page_url_is_matched_in_linear_time() {
    var tail = "/pages/1?" + "#".repeat(200_000) + "\nx";
    var query = "/wiki/pages/viewpage.action?" + "pageId=1x&".repeat(20_000);

    assertTimeoutPreemptively(
        Duration.ofSeconds(5),
        () -> {
          assertThat(ConfluenceSupport.pageNodeId(tail, Attributes.empty())).isEqualTo("1");
          assertThat(ConfluenceSupport.pageNodeId(query, Attributes.empty())).isNull();
        });
  }

  @Test
  void link_metadata_names_the_page_of_other_urls() {
    var url = "https://example.com/other";
    var pageId = metadata(Map.of("pageId", "p", "contentId", "c", "id", "i"));

    assertThat(ConfluenceSupport.pageNodeId(url, pageId)).isEqualTo("p");
    assertThat(ConfluenceSupport.pageNodeId(url, metadata(Map.of("contentId", "c", "id", "i"))))
        .isEqualTo("c");
    assertThat(ConfluenceSupport.pageNodeId(url, metadata(Map.of("id", "i")))).isEqualTo("i");
    assertThat(ConfluenceSupport.pageNodeId(url, metadata(Map.of("linkType", "page")))).isNull();

    assertThat(ConfluenceSupport.pageNodeId("/wiki/spaces/S/pages/42/Title", pageId))
        .isEqualTo("42");
    assertThat(ConfluenceSupport.pageNodeId("#", pageId)).isNull();
  }

  @Test
  void a_macro_matches_an_attachment_by_title_when_its_file_id_is_not_listed() {
    var guide =
        AttachmentEntry.of("resolved-id").withTitle("Guide.PDF").withMediaType("application/pdf");

    assertThat(
            AttachmentReferences.resolve(
                "unlisted-id", "guide.pdf", AttachmentInventory.from(List.of(guide))))
        .isEqualTo(AttachmentReferenceRecord.of(guide));
  }

  @Test
  void a_macro_matches_by_file_id_when_titles_collide() {
    var inventory =
        AttachmentInventory.from(
            List.of(
                AttachmentEntry.of("first").withTitle("report.pdf"),
                AttachmentEntry.of("second").withTitle("report.pdf")));

    assertThat(AttachmentReferences.resolve("second", "report.pdf", inventory).fileId())
        .isEqualTo("second");
  }

  @Test
  void a_title_less_entry_takes_the_name_the_macro_gives() {
    var inventory =
        AttachmentInventory.from(
            List.of(AttachmentEntry.of("file-1").withDownloadUrl("https://cdn.example.com/1")));

    assertThat(AttachmentReferences.resolve("file-1", "guide.pdf", inventory))
        .isEqualTo(
            new AttachmentReferenceRecord(
                "file-1", "guide.pdf", "application/pdf", "https://cdn.example.com/1"));
  }

  @Test
  void a_macro_with_a_file_id_needs_no_inventory_and_one_without_does() {
    var unknown = AttachmentInventory.from(null);

    assertThat(AttachmentReferences.resolve("file-99", "diagram.png", unknown))
        .isEqualTo(new AttachmentReferenceRecord("file-99", "diagram.png", "image/png", null));
    assertThat(AttachmentReferences.resolve(null, "diagram.png", unknown)).isNull();
  }

  @ParameterizedTest(name = "{argumentSetName}")
  @FieldSource("media_type_inference")
  void infer_media_type_reads_the_extension_from_a_url_path_only(
      String fileNameOrUrl, String mediaType) {
    assertThat(AttachmentReferences.inferMediaType(fileNameOrUrl)).isEqualTo(mediaType);
  }

  private static Attributes metadata(Map<String, String> values) {
    return new Attributes(Map.of("__confluenceMetadata", values));
  }
}
