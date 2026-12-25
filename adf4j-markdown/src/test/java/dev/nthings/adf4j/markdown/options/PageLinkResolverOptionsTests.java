package dev.nthings.adf4j.markdown.options;

import static dev.nthings.adf4j.ast.Adf.blockCard;
import static dev.nthings.adf4j.ast.Adf.doc;
import static dev.nthings.adf4j.ast.Adf.embedCard;
import static dev.nthings.adf4j.ast.Adf.extension;
import static dev.nthings.adf4j.ast.Adf.heading;
import static dev.nthings.adf4j.ast.Adf.inlineCard;
import static dev.nthings.adf4j.ast.Adf.link;
import static dev.nthings.adf4j.ast.Adf.paragraph;
import static dev.nthings.adf4j.ast.Adf.text;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.ast.InlineCard;
import dev.nthings.adf4j.ast.MediaLayout;
import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.options.PageIdRequest;
import dev.nthings.adf4j.options.PageLink;
import dev.nthings.adf4j.options.PageLinkRequest;
import dev.nthings.adf4j.options.PageLinkResolver;
import dev.nthings.adf4j.options.PageTreeEntry;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
    var converter = resolving(link -> PageLink.of("pages/" + link.pageId() + ".md"));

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
    var converter = resolving(link -> PageLink.of("SHOULD_NOT_APPEAR"));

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
    var converter = resolving(link -> PageLink.of("javascript:alert(1)"));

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
              return PageLink.of("pages/" + link.pageId() + ".md" + link.fragment());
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
    var converter = resolving(link -> PageLink.of("pages/" + link.pageId() + ".md"));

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
                  return PageLink.of("pages/" + link.pageId() + ".md" + link.fragment());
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

  @Test
  void a_title_labels_every_kind_of_smart_card() {
    var url = "https://example.atlassian.net/wiki/spaces/OF/pages/54321";
    var document =
        doc(
            paragraph(text("See "), inlineCard(url)),
            blockCard(url),
            embedCard(url, MediaLayout.CENTER));
    var converter =
        resolving(link -> PageLink.of("pages/" + link.pageId() + ".md").withTitle("Plan *B*"));

    assertThat(converter.convert(document).body())
        .isEqualTo(
            """
            See [Plan \\*B\\*](pages/54321.md)

            [Plan \\*B\\*](pages/54321.md)

            [Plan \\*B\\*](pages/54321.md)""");
  }

  @Test
  void a_title_without_a_url_labels_the_original_destination() {
    var converter = resolving(link -> PageLink.of(null).withTitle("Plan"));

    assertThat(converter.convert(PAGE_BLOCK_CARD).body())
        .isEqualTo("[Plan](https://example.atlassian.net/wiki/spaces/OF/pages/54321)");
  }

  @Test
  void a_resolved_title_wins_over_the_one_in_the_card() {
    var card = inlineCard("https://example.atlassian.net/wiki/spaces/OF/pages/54321");
    var titled = new InlineCard(card.attrs().with("data", Map.of("name", "Old title")), List.of());
    var document = doc(paragraph(titled));

    assertThat(resolving(link -> PageLink.of("p.md")).convert(document).body())
        .isEqualTo("[Old title](p.md)");
    assertThat(
            resolving(link -> PageLink.of("p.md").withTitle("New title")).convert(document).body())
        .isEqualTo("[New title](p.md)");
  }

  @Test
  void a_title_does_not_replace_the_text_of_a_link() {
    var converter = resolving(link -> PageLink.of("p.md").withTitle("Plan"));

    assertThat(converter.convert(PAGE_TEXT_LINK).body()).isEqualTo("[See the spec](p.md)");
  }

  @Test
  void a_card_in_a_heading_gives_its_title_to_the_outline_and_asks_once() {
    var document =
        doc(
            extension("com.atlassian.confluence.macro.core", "toc"),
            heading(2, inlineCard("https://example.atlassian.net/wiki/spaces/OF/pages/54321")));
    var paths = new ArrayList<String>();
    var converter =
        resolving(
            link -> {
              paths.add(link.path());
              return PageLink.of("p.md").withTitle("Rollout plan");
            });

    var result = converter.convert(document);

    assertThat(result.body())
        .isEqualTo(
            """
            - [Rollout plan](#rollout-plan)

            <a id="rollout-plan"></a>
            ## [Rollout plan](p.md)""");
    assertThat(result.metadata().headings()).extracting("text").containsExactly("Rollout plan");
    assertThat(paths).containsExactly("/content/1/content/0");
  }

  @ParameterizedTest
  @CsvSource({
    "https://example.atlassian.net/wiki/spaces/OF/folder/77, 77",
    "https://example.atlassian.net/wiki/x/OTA#Plan, 12345",
    "https://example.atlassian.net/wiki/pages/viewpage.action?pageId=12345, 12345"
  })
  void folder_short_and_viewpage_links_reach_the_resolver(String url, String id) {
    var converter =
        resolving(link -> PageLink.of(link.pageId() + ".md" + link.fragment()).withTitle("T"));
    var fragment = url.contains("#") ? "#Plan" : "";

    var result =
        converter.convert(doc(paragraph(text("a", link(url)), text(" "), inlineCard(url))));

    assertThat(result.body())
        .isEqualTo("[a](%1$s.md%2$s) [T](%1$s.md%2$s)".formatted(id, fragment));
    assertThat(result.metadata().pages()).containsExactly(id);
    assertThat(result.metadata().links()).isEmpty();
  }

  @Test
  void a_link_that_names_its_page_by_title_reaches_the_resolver_once_it_has_an_id() {
    var url = "https://example.atlassian.net/wiki/display/OF/Rollout+plan#Scope";
    var document = doc(paragraph(text("a", link(url)), text(" "), inlineCard(url)));
    var untitled =
        resolving(link -> PageLink.of(link.pageId() + ".md" + link.fragment()).withTitle("Plan"));
    var requests = new ArrayList<PageIdRequest>();
    var converter =
        untitled.toBuilder()
            .resolvers(
                r ->
                    r.pageIds(
                        page -> {
                          requests.add(page);
                          return "77";
                        }))
            .build();

    var result = converter.convert(document);

    assertThat(untitled.convert(document).body()).isEqualTo("[a](%1$s) <%1$s>".formatted(url));
    assertThat(result.body()).isEqualTo("[a](77.md#Scope) [Plan](77.md#Scope)");
    assertThat(result.metadata().links()).containsExactly(url);
    assertThat(requests).extracting(PageIdRequest::spaceKey).containsOnly("OF");
    assertThat(requests).extracting(PageIdRequest::title).containsOnly("Rollout plan");
    assertThat(requests).extracting(PageIdRequest::href).containsOnly(url);
    assertThat(requests)
        .extracting(PageIdRequest::path)
        .containsExactly("/content/0/content/0/marks/0", "/content/0/content/2");
  }
}
