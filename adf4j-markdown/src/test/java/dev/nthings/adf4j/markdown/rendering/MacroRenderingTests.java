package dev.nthings.adf4j.markdown.rendering;

import static dev.nthings.adf4j.markdown.testing.AdfSnippets.anchor;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.atom;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.doc;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.heading;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.macro;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.node;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.paragraph;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.text;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.toc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import dev.nthings.adf4j.ast.AdfMedia;
import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.testing.TestResources;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.options.PageTreeEntry;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.UnresolvedResource;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.FieldSource;
import org.junit.jupiter.params.provider.ValueSource;

/// Confluence macros and extensions: bodied and sync blocks, excerpts, page trees, TOC, charts,
/// viewpdf and inline media images.
class MacroRenderingTests {

  private static final String CHART_TITLE = "{\"title\":{\"value\":\"Monthly visits\"}}";

  // Modern chart shape: bodyless extension; the data table sits elsewhere via a dataConsumer.
  private static final String MODERN_CHART =
      modernChart(
          """
          {"chartType":"BAR","extensionTitle":"Gráfico",
           "chartGroup":{"customizeTab":{"titlesField":{"chartTitle":"Resoluções por mês"}}}}""");

  // Editor-migration shape: media identity sits directly under parameters, not macroParams.
  private static final String INLINE_MEDIA_IMAGE =
      doc(
          paragraph(
              text("logo "),
              inlineMediaImage(
                  """
                  {"id":"7e62545e-7cdc-42a6-8760-137006ae963b",
                   "collection":"contentId-326931860","width":"20","height":""}""")));

  private static final List<Arguments> page_tree_tokens =
      List.of(
          argumentSet("pagetree", "pagetree", "{}", "{{pagetree}}"),
          argumentSet("self-rooted", "pagetree", "{\"root\":\"@self\"}", "{{pagetree}}"),
          argumentSet(
              "named root",
              "pagetree",
              "{\"root\":\"Getting Started\"}",
              "{{pagetree:Getting Started}}"),
          // Newlines and braces in the title must not break out of the token.
          argumentSet("hostile root", "pagetree", "{\"root\":\"a {b}\\nc\"}", "{{pagetree:a b c}}"),
          argumentSet(
              "root with a link",
              "pagetree",
              "{\"root\":\"[x](javascript:alert(1))\"}",
              "{{pagetree:\\[x\\](javascript:alert(1))}}"),
          argumentSet("children", "children", "{\"page\":\"Guides\"}", "{{children}}"),
          argumentSet("children to a depth", "children", "{\"depth\":\"2\"}", "{{children:2}}"),
          argumentSet(
              "all children", "children", "{\"depth\":\"2\",\"all\":\"true\"}", "{{children}}"));

  @Test
  void convert_resolves_db_derived_viewpdf_cases_with_attachment_context() throws Exception {
    var context =
        DocumentContext.empty()
            .withAttachments(
                List.of(
                    AttachmentEntry.of("file-pdf-123")
                        .withTitle("Open_Finance_cadastro_diretorio_passo_a_passo.pdf")
                        .withMediaType("application/pdf")));

    var result =
        AdfToMarkdown.create().convert(TestResources.spec("lista-participantes-viewpdf"), context);

    assertThat(result.body())
        .contains(
            "[PDF: Open_Finance_cadastro_diretorio_passo_a_passo.pdf](attachment:file-pdf-123)");
    assertThat(result.metadata().attachments())
        .singleElement()
        .satisfies(
            ref -> {
              assertThat(ref.fileId()).isEqualTo("file-pdf-123");
              assertThat(ref.title())
                  .isEqualTo("Open_Finance_cadastro_diretorio_passo_a_passo.pdf");
            });
  }

  @Test
  void convert_renders_bodied_extension_header_then_body_and_escapes_marker_text() {
    // Attribute-derived text does not become a Markdown heading.
    var attrs =
        "{\"extensionType\":\"com.example\",\"extensionKey\":\"callout\",\"text\":\"# Important\"}";

    assertThat(convert(node("bodiedExtension", attrs, paragraph(text("Body text")))))
        .isEqualTo("\\# Important\n\nBody text");
  }

  @Test
  void convert_renders_confluence_excerpt_bodied_extension_as_body_only() {
    assertThat(convert(macro("bodiedExtension", "excerpt", "{}", paragraph(text("Only this")))))
        .isEqualTo("Only this");
  }

  @Test
  void a_known_macro_in_a_multi_bodied_extension_keeps_the_generic_header() {
    assertThat(convert(macro("multiBodiedExtension", "excerpt", "{}", paragraph(text("Body")))))
        .isEqualTo("\\[Extension: com.atlassian.confluence.macro.core/excerpt\\]\n\nBody");
  }

  @Test
  void convert_renders_bodied_sync_block_label_then_body() {
    var attrs = "{\"resourceId\":\"abc-123\",\"localId\":\"sync-1\"}";

    assertThat(convert(node("bodiedSyncBlock", attrs, paragraph(text("Synced paragraph")))))
        .isEqualTo("\\[Sync block: abc-123\\]\n\nSynced paragraph");
  }

  @Test
  void convert_escapes_a_toc_anchor_containing_spaces() {
    assertThat(convert(toc(), heading(2, text("H"), anchor("a b")))).contains("(<#a b>)");
  }

  @ParameterizedTest(name = "{argumentSetName}")
  @FieldSource("page_tree_tokens")
  void a_page_tree_without_a_resolver_leaves_its_token(String key, String params, String token) {
    assertThat(convert(macro("extension", key, params))).isEqualTo(token);
  }

  @Test
  void a_page_tree_title_cannot_open_a_block_in_its_list_item() {
    var converter =
        AdfToMarkdown.builder()
            .resolvers(r -> r.pageTrees(_ -> List.of(PageTreeEntry.of(0, "# One"))))
            .build();

    assertThat(converter.convert(doc(macro("extension", "children", "{}"))).body())
        .isEqualTo("- \\# One");
  }

  @Test
  void a_viewpdf_that_matches_no_attachment_is_an_unresolved_label() {
    var viewpdf = doc(macro("extension", "viewpdf", "{\"name\":{\"value\":\"guide.pdf\"}}"));
    var emptyInventory = DocumentContext.empty().withAttachments(List.of());

    var unknown = AdfToMarkdown.create().convert(viewpdf);
    var unlisted = AdfToMarkdown.create().convert(viewpdf, emptyInventory);

    assertThat(unknown.body()).isEqualTo("\\[PDF: guide.pdf\\]");
    assertThat(unknown.unresolved())
        .extracting(UnresolvedResource::reason)
        .containsExactly(UnresolvedResource.Reason.MISSING_INVENTORY);
    assertThat(unlisted.unresolved())
        .extracting(UnresolvedResource::reason)
        .containsExactly(UnresolvedResource.Reason.NO_ANSWER);
  }

  @Test
  void a_bodied_chart_renders_an_italic_caption_and_its_data_table() {
    var table =
        node(
            "table",
            "{}",
            node("tableRow", "{}", node("tableHeader", "{}", paragraph(text("Month")))),
            node("tableRow", "{}", node("tableCell", "{}", paragraph(text("January")))));

    var result =
        AdfToMarkdown.create().convert(doc(macro("bodiedExtension", "chart", CHART_TITLE, table)));

    assertThat(result.body())
        .isEqualTo(
            """
            *Chart: Monthly visits*

            | Month   |
            | ------- |
            | January |""");
    assertThat(result.diagnostics()).isEmpty();
  }

  @Test
  void a_modern_chart_renders_an_italic_caption_from_its_nested_title() {
    var result = AdfToMarkdown.create().convert(MODERN_CHART);

    // The table is a separate node already rendered in place: the chart adds only the caption.
    assertThat(result.body()).isEqualTo("*Chart: Resoluções por mês*");
    assertThat(result.diagnostics()).isEmpty();
  }

  @Test
  void a_modern_chart_without_a_title_renders_a_bare_caption() {
    assertThat(AdfToMarkdown.create().convert(modernChart("{}")).body()).isEqualTo("*Chart*");
  }

  @ParameterizedTest
  @ValueSource(strings = {"chart", "chart:default", "chart:bar"})
  void a_legacy_chart_without_a_body_is_a_labelled_placeholder_for_lost_data(String key) {
    var result = AdfToMarkdown.create().convert(doc(macro("extension", key, CHART_TITLE)));

    assertThat(result.body()).isEqualTo("\\[Chart: Monthly visits\\]");
    assertThat(result.diagnostics())
        .extracting(Diagnostic::code)
        .containsExactly(Diagnostic.Code.UNSUPPORTED_MACRO);
  }

  @Test
  void a_legacy_chart_without_a_body_shows_its_authored_text() {
    var chart =
        macro("extension", "chart", CHART_TITLE)
            .replace("\"parameters\"", "\"text\":\"See the report\",\"parameters\"");

    var result = AdfToMarkdown.create().convert(doc(chart));

    assertThat(result.body()).isEqualTo("See the report");
    assertThat(result.diagnostics()).isEmpty();
  }

  @Test
  void a_custom_extension_renderer_still_overrides_the_chart_caption() {
    var converter =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.extensions(
                        (extension, _) ->
                            "com.atlassian.chart".equals(extension.extensionType())
                                ? "custom chart block ("
                                    + extension.parameters().string("extensionTitle")
                                    + ")"
                                : null))
            .build();

    var markdown = converter.convert(MODERN_CHART).body().strip();

    assertThat(markdown).isEqualTo("custom chart block (Gráfico)");
  }

  @Test
  void without_a_resolver_it_renders_an_image_with_the_media_placeholder() {
    var result = AdfToMarkdown.create().convert(INLINE_MEDIA_IMAGE);

    assertThat(result.body())
        .isEqualTo("logo ![media](media:contentId-326931860/7e62545e-7cdc-42a6-8760-137006ae963b)");
    assertThat(result.diagnostics()).noneMatch(d -> d.code() == Diagnostic.Code.UNSUPPORTED_MACRO);
  }

  @Test
  void a_file_resolver_turns_it_into_a_local_image_link() {
    var seen = new AdfMedia[1];
    var converter =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.files(
                        request -> {
                          seen[0] = request.media();
                          return "images/logo.png";
                        }))
            .build();

    var result = converter.convert(INLINE_MEDIA_IMAGE);

    assertThat(result.body()).isEqualTo("logo ![media](images/logo.png)");
    assertThat(seen[0].id()).isEqualTo("7e62545e-7cdc-42a6-8760-137006ae963b");
    assertThat(seen[0].collection()).isEqualTo("contentId-326931860");
    assertThat(seen[0].sourceType()).isEqualTo("file");
    assertThat(seen[0].mediaType()).isEqualTo("image");
  }

  @Test
  void the_media_id_is_referenced_in_metadata_like_a_media_node() {
    var metadata = AdfToMarkdown.create().convert(INLINE_MEDIA_IMAGE).metadata();

    assertThat(metadata.referencedFileIds())
        .containsExactly("7e62545e-7cdc-42a6-8760-137006ae963b");
    assertThat(metadata.attachments())
        .singleElement()
        .satisfies(reference -> assertThat(reference.mediaType()).isEqualTo("image"));
  }

  @Test
  void without_a_media_id_the_macro_keeps_the_generic_placeholder() {
    var result =
        AdfToMarkdown.create().convert(doc(paragraph(inlineMediaImage("{\"width\":\"20\"}"))));

    assertThat(result.body())
        .contains("\\[Extension: com.atlassian.confluence.migration/inline-media-image\\]");
    assertThat(result.diagnostics()).anyMatch(d -> d.code() == Diagnostic.Code.UNSUPPORTED_MACRO);
  }

  private static String convert(String... blocks) {
    return AdfToMarkdown.create().convert(doc(blocks)).body();
  }

  private static String modernChart(String parameters) {
    return doc(
        atom(
            "extension",
            "{\"extensionType\":\"com.atlassian.chart\",\"extensionKey\":\"chart:default\","
                + "\"parameters\":"
                + parameters
                + "}"));
  }

  private static String inlineMediaImage(String parameters) {
    return atom(
        "inlineExtension",
        "{\"extensionType\":\"com.atlassian.confluence.migration\","
            + "\"extensionKey\":\"inline-media-image\",\"parameters\":"
            + parameters
            + "}");
  }
}
