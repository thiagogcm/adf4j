package dev.nthings.adf4j.markdown.options;

import static dev.nthings.adf4j.markdown.testing.AdfSnippets.atom;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.doc;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.link;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.macro;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.node;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.paragraph;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.text;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.options.PageLink;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/// Each callback learns which document it answers for, so that one converter serves many.
class DocumentInRequestsTests {

  private static final String EVERY_REQUEST =
      doc(
          node(
              "mediaSingle",
              "{}",
              atom("media", "{\"id\":\"f1\",\"type\":\"file\",\"collection\":\"c\"}")),
          paragraph(text("by title", link("https://x.atlassian.net/wiki/display/S/The+plan"))),
          macro("extension", "children", "{}"),
          macro("extension", "excerpt-include", "{\"\":{\"value\":\"Shared\"}}"),
          macro("extension", "report", "{}"));

  @Test
  void every_request_holds_the_document_passed_to_the_converter() {
    var seen = new LinkedHashMap<String, DocumentContext>();
    var converter =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.files(request -> record(seen, "files", request.document()))
                        .pageIds(request -> record(seen, "pageIds", request.document()))
                        .pageLinks(
                            request -> PageLink.of(record(seen, "pageLinks", request.document())))
                        .pageTrees(
                            request -> {
                              record(seen, "pageTrees", request.document());
                              return List.of();
                            })
                        .excerpts(
                            request -> {
                              record(seen, "excerpts", request.document());
                              return null;
                            })
                        .extensions(
                            (extension, context) ->
                                "report".equals(extension.extensionKey())
                                    ? record(seen, "extensions", context.document())
                                    : null))
            .build();
    var pages =
        List.of(
            DocumentContext.empty().withId("1"),
            DocumentContext.of("Two", List.of()).withId("2"),
            DocumentContext.empty());

    for (var page : pages) {
      seen.clear();
      converter.convert(EVERY_REQUEST, page);

      assertThat(seen)
          .containsOnlyKeys("files", "pageIds", "pageLinks", "pageTrees", "excerpts", "extensions")
          .allSatisfy((_, document) -> assertThat(document).isEqualTo(page));
    }
  }

  @Test
  void one_converter_writes_links_relative_to_each_page() {
    var folders = Map.of("1", "", "2", "../");
    var converter =
        AdfToMarkdown.builder()
            .resolvers(
                r ->
                    r.pageLinks(
                        request ->
                            PageLink.of(
                                folders.get(request.document().id()) + request.pageId() + ".md")))
            .build();
    var adf = doc(paragraph(text("Plan", link("https://x.atlassian.net/wiki/spaces/S/pages/9"))));

    assertThat(converter.convert(adf, DocumentContext.empty().withId("1")).body())
        .isEqualTo("[Plan](9.md)");
    assertThat(converter.convert(adf, DocumentContext.empty().withId("2")).body())
        .isEqualTo("[Plan](../9.md)");
  }

  private static String record(
      Map<String, DocumentContext> seen, String hook, DocumentContext document) {
    seen.put(hook, document);
    return hook;
  }
}
