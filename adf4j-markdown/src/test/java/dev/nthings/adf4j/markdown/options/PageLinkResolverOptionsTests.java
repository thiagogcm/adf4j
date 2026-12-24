package dev.nthings.adf4j.markdown.options;

import static dev.nthings.adf4j.ast.Adf.blockCard;
import static dev.nthings.adf4j.ast.Adf.doc;
import static dev.nthings.adf4j.ast.Adf.extension;
import static dev.nthings.adf4j.ast.Adf.link;
import static dev.nthings.adf4j.ast.Adf.paragraph;
import static dev.nthings.adf4j.ast.Adf.text;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.options.PageLinkRequest;
import dev.nthings.adf4j.options.PageLinkResolver;
import dev.nthings.adf4j.options.PageTreeEntry;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PageLinkResolverOptionsTests {

  private static final AdfDocument PAGE_TEXT_LINK =
      doc(
          paragraph(
              text(
                  "See the spec",
                  link("https://example.atlassian.net/wiki/spaces/OF/pages/12345"))));

  private static final AdfDocument PAGE_BLOCK_CARD =
      doc(blockCard("https://example.atlassian.net/wiki/spaces/OF/pages/54321"));

  private static AdfToMarkdown resolving(PageLinkResolver resolver) {
    return AdfToMarkdown.builder().resolvers(r -> r.pageLinks(resolver)).build();
  }

  @Test
  void resolver_rewrites_a_page_card_destination_keeping_the_url_as_label() {
    var converter = resolving(link -> "pages/" + link.pageId() + ".md");

    assertThat(converter.convert(PAGE_BLOCK_CARD).body())
        .isEqualTo("[https://example.atlassian.net/wiki/spaces/OF/pages/54321](pages/54321.md)");
  }

  @Test
  void default_renders_a_page_card_as_an_autolink() {
    assertThat(AdfToMarkdown.create().convert(PAGE_BLOCK_CARD).body())
        .isEqualTo("<https://example.atlassian.net/wiki/spaces/OF/pages/54321>");
  }

  @Test
  void resolver_is_not_consulted_for_external_links() {
    var converter = resolving(link -> "SHOULD_NOT_APPEAR");

    assertThat(
            converter
                .convert(doc(paragraph(text("docs", link("https://example.com/docs")))))
                .body())
        .isEqualTo("[docs](https://example.com/docs)");
  }

  @Test
  void resolver_that_throws_is_contained_and_leaves_the_original_href() {
    var converter =
        resolving(
            link -> {
              throw new RuntimeException("boom");
            });

    assertThat(converter.convert(PAGE_TEXT_LINK).body())
        .isEqualTo("[See the spec](https://example.atlassian.net/wiki/spaces/OF/pages/12345)");
  }

  @Test
  void a_rewritten_destination_is_still_scheme_sanitized() {
    var converter = resolving(link -> "javascript:alert(1)");

    assertThat(converter.convert(PAGE_TEXT_LINK).body())
        .isEqualTo("[See the spec](javascript%3Aalert(1))");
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
    var converter =
        resolving(
            link -> {
              requests.add(link);
              return "pages/" + link.pageId() + ".md" + link.fragment();
            });

    var body = converter.convert(doc(paragraph(text("a", link(href))))).body();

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
    var converter = resolving(link -> "pages/" + link.pageId() + ".md");

    var body = converter.convert(doc(paragraph(text("a", link(href))))).body();

    assertThat(body).isEqualTo("[a](pages/12345.md)");
  }

  @Test
  void a_page_tree_entry_has_no_original_url_or_fragment() {
    var requests = new ArrayList<PageLinkRequest>();
    var converter =
        resolving(
                link -> {
                  requests.add(link);
                  return "pages/" + link.pageId() + ".md" + link.fragment();
                })
            .toBuilder()
            .resolvers(
                r -> r.pageTrees(tree -> List.of(PageTreeEntry.of(0, "Child").withPageId("7"))))
            .build();

    var body =
        converter.convert(doc(extension("com.atlassian.confluence.macro.core", "pagetree"))).body();

    assertThat(body).isEqualTo("- [Child](pages/7.md)");
    assertThat(requests.getFirst().href()).isNull();
    assertThat(requests.getFirst().fragment()).isEmpty();
    assertThat(requests.getFirst().path()).isEqualTo("/content/0");
  }
}
