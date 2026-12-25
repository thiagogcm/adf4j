package dev.nthings.adf4j.markdown.options;

import static dev.nthings.adf4j.markdown.testing.AdfSnippets.doc;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.macro;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.paragraph;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.text;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.metadata.PageTreeMacro;
import dev.nthings.adf4j.metadata.PageTreeReference;
import dev.nthings.adf4j.options.PageLink;
import dev.nthings.adf4j.options.PageLinkResolver;
import dev.nthings.adf4j.options.PageTreeEntry;
import dev.nthings.adf4j.options.PageTreeResolver;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/// Page trees that a resolver answers. `ReportingTests` covers the answers that leave the token.
class PageTreeResolverOptionsTests {

  private static final String PAGETREE = doc(macro("extension", "pagetree", "{}"));

  private static final String ROOTED_CHILDREN =
      doc(
          macro(
              "extension",
              "children",
              "{\"page\":{\"value\":\"Guides\"},\"depth\":{\"value\":\"2\"}}"));

  private static final PageLinkResolver PAGES =
      link -> PageLink.of("pages/" + link.pageId() + ".md");

  private static String expand(String adf, PageLinkResolver links, PageTreeEntry... entries) {
    return AdfToMarkdown.builder()
        .resolvers(r -> r.pageTrees(request -> List.of(entries)).pageLinks(links))
        .build()
        .convert(adf)
        .requireSuccess()
        .body();
  }

  private static PageTreeReference requested(String adf) {
    var references = new ArrayList<PageTreeReference>();
    PageTreeResolver recording =
        request -> {
          references.add(request.reference());
          return List.of();
        };
    AdfToMarkdown.builder().resolvers(r -> r.pageTrees(recording)).build().convert(adf);
    return references.getFirst();
  }

  @Test
  void resolver_expands_the_tree_resolving_each_page_id_via_the_page_link_resolver() {
    var body =
        expand(
            PAGETREE,
            PAGES,
            PageTreeEntry.of(0, "Getting Started").withPageId("111"),
            PageTreeEntry.of(1, "Install").withPageId("222"),
            PageTreeEntry.of(0, "API Reference").withPageId("333"));

    assertThat(body)
        .isEqualTo(
            """
            - [Getting Started](pages/111.md)
              - [Install](pages/222.md)
            - [API Reference](pages/333.md)""");
  }

  @Test
  void resolver_expands_an_inline_pagetree_into_a_block_list() {
    // Confluence stores pagetree as an inlineExtension inside a paragraph.
    var inline = doc(paragraph(macro("inlineExtension", "pagetree", "{}")));

    assertThat(expand(inline, PAGES, PageTreeEntry.of(0, "Home").withPageId("1")))
        .isEqualTo("- [Home](pages/1.md)");
  }

  @Test
  void the_same_resolver_expands_the_children_macro() {
    assertThat(expand(ROOTED_CHILDREN, PAGES, PageTreeEntry.of(0, "First").withPageId("1")))
        .isEqualTo("- [First](pages/1.md)");
  }

  @Test
  void entry_labels_are_escaped_and_destinations_scheme_sanitized() {
    assertThat(
            expand(
                PAGETREE,
                link -> PageLink.of("javascript:alert(1)"),
                PageTreeEntry.of(0, "A & B").withPageId("111")))
        .isEqualTo("- [A \\& B](javascript%3Aalert(1))");
  }

  @Test
  void an_entry_without_a_page_id_or_a_destination_renders_as_plain_text() {
    assertThat(
            expand(
                PAGETREE,
                link -> null,
                PageTreeEntry.of(0, "*Orphan*").withPageId("999"),
                PageTreeEntry.of(0, "Label")))
        .isEqualTo("- \\*Orphan\\*\n- Label");
  }

  @Test
  void an_untitled_entry_shows_its_destination_or_leaves_the_output() {
    assertThat(
            expand(
                PAGETREE,
                PAGES,
                PageTreeEntry.of(0, null).withPageId("1"),
                PageTreeEntry.of(0, null)))
        .isEqualTo("- [pages/1.md](pages/1.md)");
  }

  @Test
  void entry_depth_is_normalized_so_the_shallowest_entry_sits_at_column_zero() {
    assertThat(expand(PAGETREE, PAGES, PageTreeEntry.of(2, "Top"), PageTreeEntry.of(3, "Child")))
        .isEqualTo("- Top\n  - Child");
  }

  @Test
  void an_entry_nests_under_the_one_before_it_whatever_depths_they_skip() {
    assertThat(
            expand(
                PAGETREE,
                PAGES,
                PageTreeEntry.of(0, "Home"),
                PageTreeEntry.of(1, null),
                PageTreeEntry.of(2, "Guide"),
                PageTreeEntry.of(5, "Install"),
                PageTreeEntry.of(0, "API")))
        .isEqualTo("- Home\n  - Guide\n    - Install\n- API");
  }

  @Test
  void an_empty_answer_leaves_the_surrounding_blocks_clean() {
    var adf =
        doc(
            paragraph(text("before")),
            macro("extension", "pagetree", "{}"),
            paragraph(text("after")));

    assertThat(expand(adf, PAGES)).isEqualTo("before\n\nafter");
  }

  @Test
  void the_request_carries_the_macro_its_named_root_and_the_full_parameter_map() {
    var rooted =
        requested(
            doc(
                macro(
                    "extension",
                    "pagetree",
                    "{\"root\":{\"value\":\"Docs Home\"},\"startDepth\":{\"value\":\"2\"}}")));

    assertThat(rooted)
        .isEqualTo(
            new PageTreeReference(
                PageTreeMacro.PAGETREE, Map.of("root", "Docs Home", "startDepth", "2")));
    assertThat(requested(ROOTED_CHILDREN))
        .isEqualTo(
            new PageTreeReference(PageTreeMacro.CHILDREN, Map.of("page", "Guides", "depth", "2")));
  }

  @Test
  void the_root_is_a_title_or_a_keyword_and_the_parameters_keep_the_raw_value() {
    var self = requested(doc(macro("extension", "pagetree", "{\"root\":{\"value\":\"@Self\"}}")));

    assertThat(self.root()).isEqualTo("@self");
    assertThat(self.parameters()).containsEntry("root", "@Self");
    assertThat(request(Map.of("page", " DOCS:Home ")).root()).isEqualTo("DOCS:Home");
  }

  @Test
  void a_macro_without_a_root_lists_what_confluence_lists() {
    assertThat(request(Map.of()).root()).isEqualTo("@self");
    assertThat(request(Map.of("page", " ")).root()).isEqualTo("@self");
    assertThat(request(Map.of("page", "/")).root()).isEqualTo("@none");
    assertThat(new PageTreeReference(PageTreeMacro.PAGETREE, Map.of()).root()).isEqualTo("@home");
  }

  @Test
  void children_lists_one_level_unless_the_macro_asks_for_more() {
    assertThat(request(Map.of()).depth()).hasValue(1);
    assertThat(request(Map.of("depth", "  ")).depth()).hasValue(1);
    assertThat(request(Map.of("depth", "deep")).depth()).hasValue(1);
    assertThat(request(Map.of("depth", "0")).depth()).hasValue(1);
    assertThat(request(Map.of("depth", " 4 ")).depth()).hasValue(4);
    assertThat(request(Map.of("all", "yes")).depth()).hasValue(1);
    // Confluence lists only the children for it.
    assertThat(request(Map.of("allChildren", "true")).depth()).hasValue(1);
  }

  @Test
  void an_empty_depth_lists_every_level() {
    assertThat(request(Map.of("all", "TRUE")).depth()).isEmpty();
    // Confluence ignores the depth when it shows all descendants.
    assertThat(request(Map.of("all", "true", "depth", "3")).depth()).isEmpty();
    assertThat(new PageTreeReference(PageTreeMacro.PAGETREE, Map.of("startDepth", "2")).depth())
        .isEmpty();
  }

  private static PageTreeReference request(Map<String, String> parameters) {
    return new PageTreeReference(PageTreeMacro.CHILDREN, parameters);
  }
}
