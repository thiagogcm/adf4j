package dev.nthings.adf4j.markdown.options;

import static dev.nthings.adf4j.ast.Adf.doc;
import static dev.nthings.adf4j.ast.Adf.extension;
import static dev.nthings.adf4j.ast.Adf.link;
import static dev.nthings.adf4j.ast.Adf.paragraph;
import static dev.nthings.adf4j.ast.Adf.text;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.ConversionOptions;
import dev.nthings.adf4j.options.PageLinkRequest;
import dev.nthings.adf4j.options.PageLinkResolver;
import dev.nthings.adf4j.options.PageTreeEntry;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PageLinkResolverOptionsTests {

  // A text link whose href is a Confluence page URL (page node id 12345).
  private static final String PAGE_TEXT_LINK =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "paragraph",
            "content": [
              {
                "type": "text",
                "text": "See the spec",
                "marks": [
                  { "type": "link", "attrs": { "href": "https://example.atlassian.net/wiki/spaces/OF/pages/12345" } }
                ]
              }
            ]
          }
        ]
      }
      """;

  // A url-only block smart-card pointing at a Confluence page (page node id 54321).
  private static final String PAGE_BLOCK_CARD =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "blockCard",
            "attrs": { "url": "https://example.atlassian.net/wiki/spaces/OF/pages/54321" }
          }
        ]
      }
      """;

  // An external (non-page) link the resolver must not touch.
  private static final String EXTERNAL_LINK =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "paragraph",
            "content": [
              {
                "type": "text",
                "text": "docs",
                "marks": [{ "type": "link", "attrs": { "href": "https://example.com/docs" } }]
              }
            ]
          }
        ]
      }
      """;

  private static ConversionOptions resolving(PageLinkResolver resolver) {
    return ConversionOptions.defaults().withPageLinkResolver(resolver);
  }

  @Test
  void default_leaves_a_page_text_link_pointing_at_the_live_site() {
    var markdown = AdfToMarkdown.create().convert(PAGE_TEXT_LINK).body().strip();

    assertThat(markdown)
        .isEqualTo("[See the spec](https://example.atlassian.net/wiki/spaces/OF/pages/12345)");
  }

  @Test
  void resolver_rewrites_a_page_text_link_destination_keeping_the_label() {
    var options = resolving(link -> "pages/" + link.pageId() + ".md");

    var markdown = AdfToMarkdown.with(options).convert(PAGE_TEXT_LINK).body().strip();

    assertThat(markdown).isEqualTo("[See the spec](pages/12345.md)");
  }

  @Test
  void resolver_rewrites_a_page_card_destination_keeping_the_url_as_label() {
    var options = resolving(link -> "pages/" + link.pageId() + ".md");

    var markdown = AdfToMarkdown.with(options).convert(PAGE_BLOCK_CARD).body().strip();

    assertThat(markdown)
        .isEqualTo("[https://example.atlassian.net/wiki/spaces/OF/pages/54321](pages/54321.md)");
  }

  @Test
  void default_renders_a_page_card_as_an_autolink() {
    var markdown = AdfToMarkdown.create().convert(PAGE_BLOCK_CARD).body().strip();

    assertThat(markdown).isEqualTo("<https://example.atlassian.net/wiki/spaces/OF/pages/54321>");
  }

  @Test
  void resolver_is_not_consulted_for_external_links() {
    var options = resolving(link -> "SHOULD_NOT_APPEAR");

    var markdown = AdfToMarkdown.with(options).convert(EXTERNAL_LINK).body().strip();

    assertThat(markdown).isEqualTo("[docs](https://example.com/docs)");
  }

  @Test
  void resolver_returning_null_leaves_the_original_href() {
    var options = resolving(link -> null);

    var markdown = AdfToMarkdown.with(options).convert(PAGE_TEXT_LINK).body().strip();

    assertThat(markdown)
        .isEqualTo("[See the spec](https://example.atlassian.net/wiki/spaces/OF/pages/12345)");
  }

  @Test
  void resolver_that_throws_is_contained_and_leaves_the_original_href() {
    var options =
        resolving(
            link -> {
              throw new RuntimeException("boom");
            });

    var markdown = AdfToMarkdown.with(options).convert(PAGE_TEXT_LINK).body().strip();

    assertThat(markdown)
        .isEqualTo("[See the spec](https://example.atlassian.net/wiki/spaces/OF/pages/12345)");
  }

  @Test
  void a_rewritten_destination_is_still_scheme_sanitized() {
    var options = resolving(link -> "javascript:alert(1)");

    var markdown = AdfToMarkdown.with(options).convert(PAGE_TEXT_LINK).body().strip();

    assertThat(markdown).isEqualTo("[See the spec](javascript%3Aalert(1))");
  }

  @ParameterizedTest
  @CsvSource({
    "'', ''",
    "?focusedCommentId=1, ''",
    "#Rollout-plan, #Rollout-plan",
    "?src=search#Rollout-plan, #Rollout-plan",
    "#, ''"
  })
  void request_carries_the_original_url_and_its_fragment(String suffix, String fragment) {
    var href = "https://example.atlassian.net/wiki/spaces/OF/pages/12345" + suffix;
    var requests = new ArrayList<PageLinkRequest>();
    var options =
        resolving(
            link -> {
              requests.add(link);
              return "pages/" + link.pageId() + ".md" + link.fragment();
            });

    var body = AdfToMarkdown.with(options).convert(doc(paragraph(text("a", link(href))))).body();

    assertThat(body).isEqualTo("[a](pages/12345.md" + fragment + ")");
    var request = requests.getFirst();
    assertThat(request.pageId()).isEqualTo("12345");
    assertThat(request.href()).isEqualTo(href);
    assertThat(request.fragment()).isEqualTo(fragment);
    assertThat(request.path()).isEqualTo("/content/0/content/0/marks/0");
  }

  @Test
  void resolver_owns_the_whole_destination_so_an_unused_fragment_is_dropped() {
    var href = "https://example.atlassian.net/wiki/spaces/OF/pages/12345#Rollout-plan";
    var options = resolving(link -> "pages/" + link.pageId() + ".md");

    var body = AdfToMarkdown.with(options).convert(doc(paragraph(text("a", link(href))))).body();

    assertThat(body).isEqualTo("[a](pages/12345.md)");
  }

  @Test
  void a_page_tree_entry_has_no_original_url_or_fragment() {
    var requests = new ArrayList<PageLinkRequest>();
    var options =
        resolving(
                link -> {
                  requests.add(link);
                  return "pages/" + link.pageId() + ".md" + link.fragment();
                })
            .withPageTreeResolver(tree -> List.of(PageTreeEntry.of(0, "Child").withPageId("7")));

    var body =
        AdfToMarkdown.with(options)
            .convert(doc(extension("com.atlassian.confluence.macro.core", "pagetree")))
            .body();

    assertThat(body).isEqualTo("- [Child](pages/7.md)");
    assertThat(requests.getFirst().href()).isNull();
    assertThat(requests.getFirst().fragment()).isEmpty();
    assertThat(requests.getFirst().path()).isEqualTo("/content/0");
  }
}
