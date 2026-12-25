package dev.nthings.adf4j.metadata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import dev.nthings.adf4j.AdfAnalysis;
import dev.nthings.adf4j.internal.AttachmentReferenceRecord;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.DocumentContext;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ContentMetadataTests {

  private static ContentMetadata metadata(String adf) {
    return metadata(adf, DocumentContext.empty());
  }

  private static ContentMetadata metadata(String adf, List<AttachmentEntry> inventory) {
    return metadata(adf, DocumentContext.of(null, inventory));
  }

  private static ContentMetadata metadata(String adf, DocumentContext context) {
    return AdfAnalysis.analyze(adf, context).metadata();
  }

  private static String spec(String name) throws IOException {
    return Files.readString(Path.of("src/test/resources/adf/spec", name + ".json"));
  }

  @Test
  void extract_collects_external_refs_and_durable_attachment_refs_from_db_derived_viewpdf_case()
      throws Exception {
    var inventory =
        List.of(
            AttachmentEntry.of("file-pdf-123")
                .withTitle("Open_Finance_cadastro_diretorio_passo_a_passo.pdf")
                .withMediaType("application/pdf"));

    var metadata = metadata(spec("lista-participantes-viewpdf"), inventory);

    assertThat(metadata.pages()).isEmpty();
    assertThat(metadata.links())
        .containsExactly(
            "https://data.directory.openbankingbrasil.org.br/participants",
            "https://github.com/OpenBanking-Brasil/specs-directory/blob/main/swagger_participants.yaml",
            "https://openfinancebrasil.atlassian.net/wiki/download/attachments/7996604/Open_Finance_cadastro_diretorio_passo_a_passo.pdf?api=v2");
    assertThat(metadata.attachments())
        .singleElement()
        .isEqualTo(
            new AttachmentReferenceRecord(
                "file-pdf-123",
                "Open_Finance_cadastro_diretorio_passo_a_passo.pdf",
                "application/pdf",
                null));
  }

  @Test
  void extract_deduplicates_repeated_refs_and_preserves_first_seen_encounter_order()
      throws Exception {
    var adf = spec("deduplicate-references");
    var inventory =
        List.of(
            AttachmentEntry.of("file-pdf-1")
                .withTitle("guide.pdf")
                .withMediaType("application/pdf"));

    var metadata = metadata(adf, inventory);

    assertThat(metadata.pages()).containsExactly("12345", "67890");
    assertThat(metadata.links())
        .containsExactly(
            "https://external.example.com/docs", "https://cdn.example.com/diagram.png");
    assertThat(metadata.attachments())
        .containsExactly(
            new AttachmentReferenceRecord("asset-22", "diagram.png", "image/png", null),
            new AttachmentReferenceRecord("file-pdf-1", "guide.pdf", "application/pdf", null));
  }

  @Test
  void a_media_node_in_the_inventory_is_enriched_with_what_it_lacks() {
    // A Confluence file node: the only hint at its kind is the coarse `type`.
    var inventory =
        List.of(
            AttachmentEntry.of("f1")
                .withTitle("plan.pdf")
                .withMediaType("application/pdf")
                .withDownloadUrl("https://x/1"));

    var metadata = metadata(media("f1", ""), inventory);

    assertThat(metadata.attachments())
        .containsExactly(
            new AttachmentReferenceRecord("f1", "plan.pdf", "application/pdf", "https://x/1"));
  }

  @Test
  void a_media_node_keeps_what_it_has_over_the_inventory() {
    var inventory =
        List.of(
            AttachmentEntry.of("f1")
                .withTitle("plan.pdf")
                .withMediaType("application/pdf")
                .withDownloadUrl("https://x/1"));
    var ownFields = ", \"__fileName\": \"own.png\", \"__fileMimeType\": \"image/png\"";

    var metadata = metadata(media("f1", ownFields), inventory);

    assertThat(metadata.attachments())
        .containsExactly(
            new AttachmentReferenceRecord("f1", "own.png", "image/png", "https://x/1"));
  }

  @Test
  void a_repeated_media_node_lacking_fields_does_not_replace_the_ones_another_node_set() {
    var inventory =
        List.of(
            AttachmentEntry.of("f1")
                .withTitle("plan.pdf")
                .withMediaType("application/pdf")
                .withDownloadUrl("https://x/1"));
    var repeated =
        """
        {"type": "doc", "version": 1, "content": [
          {"type": "mediaGroup", "content": [
            {"type": "media", "attrs": {"type": "file", "id": "f1", "__fileName": "own.pdf"}},
            {"type": "media", "attrs": {"type": "file", "id": "f1"}}
          ]}
        ]}
        """;

    var metadata = metadata(repeated, inventory);

    assertThat(metadata.attachments())
        .containsExactly(
            new AttachmentReferenceRecord("f1", "own.pdf", "application/pdf", "https://x/1"));
  }

  @Test
  void inventory_lookup_ignores_case_and_surrounding_whitespace_of_the_file_id() {
    var inventory =
        List.of(AttachmentEntry.of("F1").withTitle("plan.pdf").withDownloadUrl("https://x/1"));

    var metadata = metadata(media("f1", ""), inventory);

    assertThat(metadata.attachments())
        .containsExactly(
            new AttachmentReferenceRecord("F1", "plan.pdf", "application/pdf", "https://x/1"));
  }

  @Test
  void a_media_node_outside_the_inventory_is_left_as_it_is() {
    var inventory =
        List.of(AttachmentEntry.of("f2").withTitle("plan.pdf").withDownloadUrl("https://x/2"));

    var metadata = metadata(media("f1", ""), inventory);

    assertThat(metadata.attachments())
        .containsExactly(new AttachmentReferenceRecord("f1", null, null, null));
  }

  @Test
  void attachment_macros_carry_the_inventory_download_url() {
    var inventory =
        List.of(
            AttachmentEntry.of("f1")
                .withTitle("guide.pdf")
                .withMediaType("application/pdf")
                .withDownloadUrl("https://x/1"));

    var metadata = metadata(viewPdf("guide.pdf"), inventory);

    assertThat(metadata.attachments())
        .containsExactly(
            new AttachmentReferenceRecord("f1", "guide.pdf", "application/pdf", "https://x/1"));
  }

  @Test
  void attachment_macros_infer_the_media_type_that_the_inventory_lacks() {
    var inventory = List.of(AttachmentEntry.of("f1").withTitle("guide.pdf"));

    var metadata = metadata(viewPdf("guide.pdf"), inventory);

    assertThat(metadata.attachments())
        .containsExactly(new AttachmentReferenceRecord("f1", "guide.pdf", "application/pdf", null));
  }

  @Test
  void a_file_that_a_macro_only_names_is_listed_by_name_until_the_inventory_has_it() {
    var document =
        """
        {"type": "doc", "version": 1, "content": [%s, %s, %s, %s]}
        """
            .formatted(
                viewPdfNode("\"name\": {\"value\": \"guide.pdf\"}"),
                viewPdfNode("\"name\": {\"value\": \" guide.pdf \"}"),
                viewPdfNode("\"name\": {\"value\": \"plan.pdf\"}"),
                viewPdfNode(""));

    var unknown = metadata(document);
    assertThat(unknown.unlistedAttachments()).containsExactly("guide.pdf", "plan.pdf");
    assertThat(unknown.referencedFileIds()).isEmpty();

    var listed = metadata(document, List.of(AttachmentEntry.of("f1").withTitle("Guide.pdf")));
    assertThat(listed.unlistedAttachments()).containsExactly("plan.pdf");
    assertThat(listed.referencedFileIds()).containsExactly("f1");
  }

  @Test
  void a_file_that_a_macro_names_with_its_id_is_not_unlisted() {
    var macro =
        viewPdfNode("\"name\": {\"value\": \"guide.pdf\"}, \"fileId\": {\"value\": \"f1\"}");

    var metadata = metadata("{\"type\": \"doc\", \"version\": 1, \"content\": [" + macro + "]}");

    assertThat(metadata.unlistedAttachments()).isEmpty();
    assertThat(metadata.referencedFileIds()).containsExactly("f1");
  }

  @Test
  void a_media_type_inferred_for_a_macro_does_not_replace_one_that_a_media_node_states() {
    var document =
        """
        {"type": "doc", "version": 1, "content": [
          {"type": "mediaGroup", "content": [
            {"type": "media", "attrs": {"type": "file", "id": "f1", "__fileMimeType": "text/x-own"}}
          ]},
          {"type": "extension", "attrs": {
            "extensionType": "com.atlassian.confluence.macro.core", "extensionKey": "viewpdf",
            "parameters": {"macroParams": {
              "name": {"value": "guide.pdf"}, "fileId": {"value": "f1"}}}}}
        ]}
        """;

    var metadata = metadata(document, List.of());

    assertThat(metadata.attachments())
        .containsExactly(new AttachmentReferenceRecord("f1", "guide.pdf", "text/x-own", null));
  }

  @Test
  void a_media_node_keeps_its_name_when_a_later_macro_lists_the_inventory() {
    var inventory = List.of(AttachmentEntry.of("f1").withTitle("plan.pdf"));
    var document =
        """
        {"type": "doc", "version": 1, "content": [
          {"type": "mediaGroup", "content": [
            {"type": "media", "attrs": {"type": "file", "id": "f1", "__fileName": "own.png"}}
          ]},
          {"type": "extension", "attrs": {
            "extensionType": "com.atlassian.confluence.macro.core", "extensionKey": "attachments",
            "parameters": {"macroParams": {}}}}
        ]}
        """;

    var metadata = metadata(document, inventory);

    assertThat(metadata.attachments())
        .containsExactly(new AttachmentReferenceRecord("f1", "own.png", "image/png", null));
  }

  private static String media(String id, String extraAttrs) {
    return """
        {"type": "doc", "version": 1, "content": [
          {"type": "mediaSingle", "content": [
            {"type": "media", "attrs": {"type": "file", "id": "%s"%s}}
          ]}
        ]}
        """
        .formatted(id, extraAttrs);
  }

  private static String viewPdf(String name) {
    return "{\"type\": \"doc\", \"version\": 1, \"content\": ["
        + viewPdfNode("\"name\": {\"value\": \"" + name + "\"}")
        + "]}";
  }

  private static String viewPdfNode(String macroParams) {
    return """
        {"type": "extension", "attrs": {
          "extensionType": "com.atlassian.confluence.macro.core",
          "extensionKey": "viewpdf",
          "parameters": {"macroParams": {%s}}
        }}
        """
        .formatted(macroParams);
  }

  @Test
  void referenced_file_ids_expose_only_the_attachments_the_body_embeds() {
    var metadata =
        metadata(
            """
                {
                  "type": "doc",
                  "version": 1,
                  "content": [
                    {
                      "type": "mediaSingle",
                      "attrs": { "layout": "center" },
                      "content": [
                        { "type": "media", "attrs": { "type": "file", "id": "asset-1", "alt": "a" } }
                      ]
                    },
                    {
                      "type": "mediaGroup",
                      "content": [
                        { "type": "media", "attrs": { "type": "file", "id": "asset-2", "fileName": "b.png" } },
                        { "type": "media", "attrs": { "type": "external", "url": "https://cdn.example.com/c.png" } }
                      ]
                    }
                  ]
                }
                """);

    // The external media contributes no file id; only the two embedded attachments are referenced.
    assertThat(metadata.referencedFileIds()).containsExactly("asset-1", "asset-2");
  }

  @Test
  void extract_lists_each_page_tree_macro_occurrence_with_its_normalized_root() {
    var metadata =
        metadata(
            """
                {
                  "type": "doc",
                  "version": 1,
                  "content": [
                    {
                      "type": "extension",
                      "attrs": {
                        "extensionType": "com.atlassian.confluence.macro.core",
                        "extensionKey": "pagetree",
                        "parameters": { "macroParams": { "root": { "value": "Docs Home" } } }
                      }
                    },
                    {
                      "type": "paragraph",
                      "content": [
                        {
                          "type": "inlineExtension",
                          "attrs": {
                            "extensionType": "com.atlassian.confluence.macro.core",
                            "extensionKey": "children",
                            "parameters": { "macroParams": { "page": { "value": "@self" } } }
                          }
                        }
                      ]
                    }
                  ]
                }
                """);

    assertThat(metadata.pageTrees())
        .containsExactly(
            new PageTreeReference(PageTreeMacro.PAGETREE, Map.of("root", "Docs Home")),
            new PageTreeReference(PageTreeMacro.CHILDREN, Map.of("page", "@self")));
    assertThat(metadata.pageTrees())
        .extracting(PageTreeReference::root)
        .containsExactly("Docs Home", "@self");
  }

  @Test
  void extract_collects_mentions_with_first_non_blank_id() {
    var metadata =
        metadata(
            """
                {
                  "type": "doc",
                  "version": 1,
                  "content": [
                    {
                      "type": "paragraph",
                      "content": [
                        {"type": "text", "text": "Owner: "},
                        {"type": "mention", "attrs": {"id": "user-9", "text": "@Ada"}}
                      ]
                    }
                  ]
                }
                """);

    assertThat(metadata.mentions()).containsExactly(new MentionReference("user-9", "@Ada"));
  }

  @Test
  void extract_populates_the_heading_outline_with_levels_text_and_anchors() throws IOException {
    var metadata = metadata(spec("anchor-macros"));

    assertThat(metadata.headings())
        .containsExactly(new OutlineHeading(2, "Section A", "custom-section"));
  }

  @Test
  void extract_lists_each_excerpt_include_occurrence() {
    var metadata =
        metadata(
            """
            {"type": "doc", "version": 1, "content": [
              {"type": "extension", "attrs": {
                "extensionType": "com.atlassian.confluence.macro.core",
                "extensionKey": "excerpt-include",
                "parameters": {"macroParams": {"": {"value": "Source Page"}}}
              }},
              {"type": "paragraph", "content": [
                {"type": "inlineExtension", "attrs": {
                  "extensionType": "com.atlassian.confluence.macro.core",
                  "extensionKey": "excerpt-include",
                  "parameters": {"macroParams": {
                    "": {"value": "Source Page"}, "name": {"value": "Known Issues"}
                  }}
                }}
              ]}
            ]}
            """);

    assertThat(metadata.excerptIncludes())
        .extracting(ExcerptIncludeReference::page, ExcerptIncludeReference::excerptName)
        .containsExactly(tuple("Source Page", null), tuple("Source Page", "Known Issues"));
    // Title-based references stay out of pages, which carries page node ids.
    assertThat(metadata.pages()).isEmpty();
  }

  @Test
  void an_excerpt_definition_exposes_its_name_and_marked_region() {
    assertThat(metadata(excerpt("\"name\": {\"value\": \"Known Issues\"}")).excerpts())
        .singleElement()
        .satisfies(
            excerpt -> {
              assertThat(excerpt.name()).isEqualTo("Known Issues");
              assertThat(excerpt.content()).hasSize(1);
            });
  }

  @Test
  void an_unnamed_excerpt_definition_has_a_null_name() {
    assertThat(metadata(excerpt("")).excerpts())
        .singleElement()
        .satisfies(excerpt -> assertThat(excerpt.name()).isNull());
  }

  private static String excerpt(String macroParams) {
    return """
        {"type": "doc", "version": 1, "content": [
          {"type": "bodiedExtension", "attrs": {
            "extensionType": "com.atlassian.confluence.macro.core",
            "extensionKey": "excerpt",
            "parameters": {"macroParams": {%s}}
          }, "content": [
            {"type": "paragraph", "content": [{"type": "text", "text": "shared"}]}
          ]}
        ]}
        """
        .formatted(macroParams);
  }
}
