package dev.nthings.adf4j.markdown.api;

import static dev.nthings.adf4j.ast.Adf.bodiedExtension;
import static dev.nthings.adf4j.ast.Adf.doc;
import static dev.nthings.adf4j.ast.Adf.extension;
import static dev.nthings.adf4j.ast.Adf.macroParameters;
import static dev.nthings.adf4j.ast.Adf.media;
import static dev.nthings.adf4j.ast.Adf.mediaInline;
import static dev.nthings.adf4j.ast.Adf.mediaSingle;
import static dev.nthings.adf4j.ast.Adf.paragraph;
import static dev.nthings.adf4j.ast.Adf.table;
import static dev.nthings.adf4j.ast.Adf.tableCell;
import static dev.nthings.adf4j.ast.Adf.tableRow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.ConversionOptions;
import dev.nthings.adf4j.metadata.ExcerptDefinition;
import dev.nthings.adf4j.metadata.ExcerptIncludeReference;
import dev.nthings.adf4j.metadata.PageTreeReference;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.options.PageLink;
import dev.nthings.adf4j.options.PageTreeEntry;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.UnresolvedResource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/// End-to-end caller workflows: file resolution, extension replacement, and portable options.
class WorkflowTests {
  @Test
  void one_file_resolver_serves_media_and_attachment_macros() {
    var converter =
        AdfToMarkdown.builder()
            .resolvers(r -> r.files(request -> "downloads/" + request.fileId()))
            .build();
    var context =
        DocumentContext.empty()
            .withAttachments(
                List.of(
                    AttachmentEntry.of("file-1")
                        .withTitle("guide.pdf")
                        .withMediaType("application/pdf")));
    var doc =
        doc(
            mediaSingle(media("file-1", "collection")),
            extension(
                "com.atlassian.confluence.macro.core",
                "viewpdf",
                macroParameters(Map.of("name", "guide.pdf"))));
    var result = converter.convert(doc, context);
    assertThat(result.body())
        .isEqualTo(
            """
            [guide.pdf](downloads/file-1)

            [PDF: guide.pdf](downloads/file-1)""");
    assertThat(result.unresolved().isEmpty()).isTrue();
  }

  @Test
  void failed_file_lookup_is_actionable_and_inventory_can_still_rescue_the_output() {
    var doc = doc(paragraph(mediaInline("file-1", "collection")));
    var converter =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.files(
                        request -> {
                          throw new IllegalStateException("offline");
                        }))
            .build();
    var result = converter.convert(doc);
    assertThat(result.isSuccess()).isTrue();
    assertThat(result.diagnostics())
        .extracting(Diagnostic::code, Diagnostic::path)
        .containsExactly(
            tuple(Diagnostic.Code.CALLBACK_FAILED, "/content/0/content/0"),
            tuple(Diagnostic.Code.MEDIA_UNRESOLVED, "/content/0/content/0"));
    assertThat(result.unresolved())
        .singleElement()
        .satisfies(
            r -> {
              assertThat(r)
                  .isInstanceOfSatisfying(
                      UnresolvedResource.Media.class,
                      missing -> assertThat(missing.media().id()).isEqualTo("file-1"));
              assertThat(r.reason()).isEqualTo(UnresolvedResource.Reason.CALLBACK_FAILED);
              assertThat(r.fallback()).isEqualTo("media:collection/file-1");
            });
    var rescued =
        converter.convert(
            doc,
            DocumentContext.empty()
                .withAttachments(
                    List.of(
                        AttachmentEntry.of("file-1")
                            .withTitle("guide.pdf")
                            .withDownloadUrl("downloads/guide.pdf"))));
    assertThat(rescued.body()).isEqualTo("[guide.pdf](downloads/guide.pdf)");
    assertThat(rescued.unresolved().isEmpty()).isTrue();
  }

  @Test
  void unresolved_resources_answer_the_resolvers_of_a_second_pass() {
    var macros = "com.atlassian.confluence.macro.core";
    var doc =
        doc(
            mediaSingle(media("file-1", "collection")),
            extension(macros, "viewpdf", macroParameters(Map.of("fileId", "file-2"))),
            extension(macros, "pagetree", macroParameters(Map.of("root", "Docs"))),
            extension(macros, "excerpt-include", macroParameters(Map.of("", "Source"))));
    var urls = new HashMap<String, String>();
    var trees = new HashMap<PageTreeReference, List<PageTreeEntry>>();
    var excerpts = new HashMap<ExcerptIncludeReference, ExcerptDefinition>();

    var first = AdfToMarkdown.create().convert(doc);
    for (var missing : first.unresolved()) {
      switch (missing) {
        case UnresolvedResource.Media media -> urls.put(media.media().id(), "media/1");
        case UnresolvedResource.Attachment attachment ->
            urls.put(attachment.reference().fileId(), "files/2");
        case UnresolvedResource.PageTree tree ->
            trees.put(tree.reference(), List.of(PageTreeEntry.of(0, "Child")));
        case UnresolvedResource.Excerpt excerpt ->
            excerpts.put(
                excerpt.reference(), new ExcerptDefinition(null, List.of(paragraph("shared"))));
        default -> throw new AssertionError(missing);
      }
    }
    var second =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.files(request -> urls.get(request.fileId()))
                        .pageTrees(request -> trees.get(request.reference()))
                        .excerpts(request -> excerpts.get(request.reference())))
            .build()
            .convert(doc);

    assertThat(first.unresolved()).hasSize(4);
    assertThat(second.unresolved()).isEmpty();
    assertThat(second.body())
        .isEqualTo(
            """
            [1](media/1)

            [PDF](files/2)

            - Child

            shared""");
  }

  @Test
  void replacing_an_extension_owns_its_body_but_metadata_still_describes_the_source() {
    var doc = doc(bodiedExtension("app", "report", paragraph(mediaInline("file-1", "collection"))));
    var converter =
        AdfToMarkdown.builder()
            .resolvers(r -> r.extensions((_, _) -> "Report unavailable"))
            .build();
    var result = converter.convert(doc);
    assertThat(result.body()).isEqualTo("Report unavailable");
    assertThat(result.unresolved().isEmpty()).isTrue();
    assertThat(result.diagnostics()).isEmpty();
    assertThat(result.metadata().referencedFileIds()).containsExactly("file-1");
  }

  @Test
  void portable_options_distinguish_presentation_changes_from_warnings() {
    var options =
        ConversionOptions.fromJson(
            """
    {"markdown":{"tableFallback":"GFM_EMPTY_HEADER"},"context":{"title":"Report"}}
    """);
    var doc = doc(table(tableRow(tableCell("first")), tableRow(tableCell("second"))));
    var result = options.toBuilder().build().convert(doc, options.context());
    assertThat(result.isSuccess()).isTrue();
    assertThat(result.hasWarnings()).isFalse();
    assertThat(result.body())
        .isEqualTo(
            """
            # Report

            |        |
            | ------ |
            | first  |
            | second |""");
    assertThat(result.diagnostics())
        .singleElement()
        .satisfies(
            d -> {
              assertThat(d.code()).isEqualTo(Diagnostic.Code.TABLE_RESTRUCTURED);
              assertThat(d.impact()).isEqualTo(Diagnostic.Impact.STRUCTURE_CHANGED);
              assertThat(d.path()).isEqualTo("/content/0");
            });
  }

  @Test
  void a_failed_page_lookup_does_not_taint_other_entries_in_the_same_tree() {
    var converter =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.pageTrees(
                            request ->
                                List.of(
                                    PageTreeEntry.of(0, "Offline").withPageId("1"),
                                    PageTreeEntry.of(0, "Missing").withPageId("2"),
                                    PageTreeEntry.of(0, "Available").withPageId("3")))
                        .pageLinks(
                            request -> {
                              if (request.pageId().equals("1")) {
                                throw new IllegalStateException("offline");
                              }
                              return request.pageId().equals("3") ? PageLink.of("pages/3") : null;
                            }))
            .build();
    var result =
        converter.convert(doc(extension("com.atlassian.confluence.macro.core", "pagetree")));
    assertThat(result.body())
        .isEqualTo(
            """
            - Offline
            - Missing
            - [Available](pages/3)""");
    assertThat(result.unresolved())
        .extracting(UnresolvedResource::reason)
        .containsExactly(
            UnresolvedResource.Reason.CALLBACK_FAILED, UnresolvedResource.Reason.NO_ANSWER);
    // The titles still render, so an unresolved page leaves no gap in the output.
    assertThat(result.diagnostics())
        .extracting(Diagnostic::code, Diagnostic::impact, Diagnostic::path)
        .containsExactly(
            tuple(Diagnostic.Code.CALLBACK_FAILED, Diagnostic.Impact.NONE, "/content/0"),
            tuple(Diagnostic.Code.PAGE_UNRESOLVED, Diagnostic.Impact.NONE, "/content/0"),
            tuple(Diagnostic.Code.PAGE_UNRESOLVED, Diagnostic.Impact.NONE, "/content/0"));
  }
}
