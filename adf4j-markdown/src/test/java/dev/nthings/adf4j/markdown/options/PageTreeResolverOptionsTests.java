package dev.nthings.adf4j.markdown.options;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.ConversionOptions;
import dev.nthings.adf4j.metadata.PageTreeMacro;
import dev.nthings.adf4j.metadata.PageTreeReference;
import dev.nthings.adf4j.options.PageTreeEntry;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PageTreeResolverOptionsTests {

  private static final String PAGETREE =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "extension",
            "attrs": {
              "extensionType": "com.atlassian.confluence.macro.core",
              "extensionKey": "pagetree"
            }
          }
        ]
      }
      """;

  // Confluence stores pagetree as an inlineExtension inside a paragraph. Expansion yields a
  // block list, and the {{pagetree}} token does not remain.
  private static final String INLINE_PAGETREE =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "paragraph",
            "content": [
              {
                "type": "inlineExtension",
                "attrs": {
                  "extensionType": "com.atlassian.confluence.macro.core",
                  "extensionKey": "pagetree",
                  "parameters": { "macroParams": {} }
                }
              }
            ]
          }
        ]
      }
      """;

  private static final String ROOTED_PAGETREE =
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
              "parameters": {
                "macroParams": { "root": { "value": "Docs Home" }, "startDepth": { "value": "2" } }
              }
            }
          }
        ]
      }
      """;

  private static final String SELF_ROOTED_PAGETREE =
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
              "parameters": { "macroParams": { "root": { "value": "@self" } } }
            }
          }
        ]
      }
      """;

  private static final String CHILDREN =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "extension",
            "attrs": {
              "extensionType": "com.atlassian.confluence.macro.core",
              "extensionKey": "children"
            }
          }
        ]
      }
      """;

  private static final String ROOTED_CHILDREN =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "extension",
            "attrs": {
              "extensionType": "com.atlassian.confluence.macro.core",
              "extensionKey": "children",
              "parameters": {
                "macroParams": { "page": { "value": "Guides" }, "depth": { "value": "2" } }
              }
            }
          }
        ]
      }
      """;

  @Test
  void default_leaves_the_pagetree_token() {
    assertThat(AdfToMarkdown.create().convert(PAGETREE).body()).isEqualTo("{{pagetree}}");
  }

  @Test
  void resolver_expands_the_tree_resolving_each_page_id_via_the_page_link_resolver() {
    var options =
        ConversionOptions.defaults()
            .withPageTreeResolver(
                request ->
                    List.of(
                        PageTreeEntry.of(0, "Getting Started").withPageId("111"),
                        PageTreeEntry.of(1, "Install").withPageId("222"),
                        PageTreeEntry.of(0, "API Reference").withPageId("333")))
            .withPageLinkResolver(link -> "pages/" + link.pageId() + ".md");

    assertThat(AdfToMarkdown.with(options).convert(PAGETREE).body())
        .isEqualTo(
            """
            - [Getting Started](pages/111.md)
              - [Install](pages/222.md)
            - [API Reference](pages/333.md)""");
  }

  @Test
  void resolver_expands_an_inline_pagetree_into_a_block_list() {
    var options =
        ConversionOptions.defaults()
            .withPageTreeResolver(
                request -> List.of(PageTreeEntry.of(0, "Home").withPageId("home")))
            .withPageLinkResolver(link -> "h.md");

    assertThat(AdfToMarkdown.with(options).convert(INLINE_PAGETREE).body())
        .isEqualTo("- [Home](h.md)");
  }

  @Test
  void resolver_escapes_entry_labels() {
    var options =
        ConversionOptions.defaults()
            .withPageTreeResolver(
                request -> List.of(PageTreeEntry.of(0, "A & B").withPageId("111")))
            .withPageLinkResolver(link -> "https://x/a");

    assertThat(AdfToMarkdown.with(options).convert(PAGETREE).body())
        .isEqualTo("- [A \\& B](https://x/a)");
  }

  @Test
  void resolver_destinations_are_scheme_sanitized() {
    // A resolved destination is untrusted: a dangerous scheme is neutralized.
    var options =
        ConversionOptions.defaults()
            .withPageTreeResolver(request -> List.of(PageTreeEntry.of(0, "x").withPageId("111")))
            .withPageLinkResolver(link -> "javascript:alert(1)");

    assertThat(AdfToMarkdown.with(options).convert(PAGETREE).body())
        .isEqualTo("- [x](javascript%3Aalert(1))");
  }

  @Test
  void an_entry_without_a_resolvable_destination_renders_as_plain_text() {
    // A page id with no PageLinkResolver to resolve it leaves the (escaped) title, not a link.
    var options =
        ConversionOptions.defaults()
            .withPageTreeResolver(
                request -> List.of(PageTreeEntry.of(0, "Orphan").withPageId("999")));

    assertThat(AdfToMarkdown.with(options).convert(PAGETREE).body()).isEqualTo("- Orphan");
  }

  @Test
  void entry_depth_is_normalized_so_the_shallowest_entry_sits_at_column_zero() {
    var options =
        ConversionOptions.defaults()
            .withPageTreeResolver(
                request ->
                    List.of(
                        PageTreeEntry.of(2, "Top").withPageId("top"),
                        PageTreeEntry.of(3, "Child").withPageId("child")))
            .withPageLinkResolver(link -> link.pageId().equals("top") ? "t" : "c");

    assertThat(AdfToMarkdown.with(options).convert(PAGETREE).body())
        .isEqualTo(
            """
            - [Top](t)
              - [Child](c)""");
  }

  @Test
  void the_request_carries_the_named_root_and_the_full_parameter_map() {
    var captured = new PageTreeReference[1];
    var options =
        ConversionOptions.defaults()
            .withPageTreeResolver(
                request -> {
                  captured[0] = request.reference();
                  return List.of(PageTreeEntry.of(0, "x").withPageId("x"));
                });

    AdfToMarkdown.with(options).convert(ROOTED_PAGETREE).body();

    assertThat(captured[0].macro()).isEqualTo(PageTreeMacro.PAGETREE);
    assertThat(captured[0].root()).isEqualTo("Docs Home");
    assertThat(captured[0].parameters())
        .containsEntry("root", "Docs Home")
        .containsEntry("startDepth", "2");
  }

  @Test
  void the_request_root_is_null_for_a_keyword_root_but_the_keyword_stays_in_the_parameters() {
    var captured = new PageTreeReference[1];
    var options =
        ConversionOptions.defaults()
            .withPageTreeResolver(
                request -> {
                  captured[0] = request.reference();
                  return List.of();
                });

    AdfToMarkdown.with(options).convert(SELF_ROOTED_PAGETREE).body();

    assertThat(captured[0].root()).isNull();
    assertThat(captured[0].parameters()).containsEntry("root", "@self");
  }

  @Test
  void resolver_returning_null_falls_back_to_the_token() {
    var nulls = ConversionOptions.defaults().withPageTreeResolver(request -> null);
    assertThat(AdfToMarkdown.with(nulls).convert(PAGETREE).body()).isEqualTo("{{pagetree}}");
  }

  @Test
  void resolver_returning_an_empty_list_renders_nothing() {
    // An empty list is an authoritative "no descendants", not a decline — no placeholder leaks.
    var empty = ConversionOptions.defaults().withPageTreeResolver(request -> List.of());
    assertThat(AdfToMarkdown.with(empty).convert(PAGETREE).requireSuccess().body()).isEmpty();
  }

  @Test
  void an_empty_resolution_leaves_the_surrounding_blocks_clean() {
    var adf =
        """
        {
          "type": "doc",
          "version": 1,
          "content": [
            { "type": "paragraph", "content": [{ "type": "text", "text": "before" }] },
            {
              "type": "extension",
              "attrs": {
                "extensionType": "com.atlassian.confluence.macro.core",
                "extensionKey": "pagetree"
              }
            },
            { "type": "paragraph", "content": [{ "type": "text", "text": "after" }] }
          ]
        }
        """;
    var options = ConversionOptions.defaults().withPageTreeResolver(request -> List.of());

    assertThat(AdfToMarkdown.with(options).convert(adf).body())
        .isEqualToNormalizingNewlines("before\n\nafter");
  }

  @Test
  void resolver_that_throws_is_contained_and_falls_back_to_the_token() {
    // A failing lookup must not abort the conversion; it degrades to the token (named root kept).
    var options =
        ConversionOptions.defaults()
            .withPageTreeResolver(
                request -> {
                  throw new RuntimeException("lookup failed");
                });

    assertThat(AdfToMarkdown.with(options).convert(ROOTED_PAGETREE).body())
        .isEqualTo("{{pagetree:Docs Home}}");
  }

  @Test
  void default_leaves_the_children_token() {
    assertThat(AdfToMarkdown.create().convert(CHILDREN).body()).isEqualTo("{{children}}");
  }

  @Test
  void the_same_resolver_expands_the_children_macro() {
    var options =
        ConversionOptions.defaults()
            .withPageTreeResolver(
                request ->
                    List.of(
                        PageTreeEntry.of(0, "First").withPageId("1"),
                        PageTreeEntry.of(0, "Second").withPageId("2")))
            .withPageLinkResolver(link -> link.pageId() + ".md");

    assertThat(AdfToMarkdown.with(options).convert(CHILDREN).body())
        .isEqualTo(
            """
            - [First](1.md)
            - [Second](2.md)""");
  }

  @Test
  void the_children_request_reports_the_macro_its_page_root_and_params() {
    var captured = new PageTreeReference[1];
    var options =
        ConversionOptions.defaults()
            .withPageTreeResolver(
                request -> {
                  captured[0] = request.reference();
                  return List.of(PageTreeEntry.of(0, "x").withPageId("x"));
                });

    AdfToMarkdown.with(options).convert(ROOTED_CHILDREN).body();

    assertThat(captured[0].macro()).isEqualTo(PageTreeMacro.CHILDREN);
    assertThat(captured[0].root()).isEqualTo("Guides");
    assertThat(captured[0].parameters())
        .containsEntry("page", "Guides")
        .containsEntry("depth", "2");
  }

  @Test
  void a_declining_resolver_keeps_the_children_depth_token() {
    // Falling back preserves the existing {{children:<depth>}} token for a bounded depth.
    var options = ConversionOptions.defaults().withPageTreeResolver(request -> null);

    assertThat(AdfToMarkdown.with(options).convert(ROOTED_CHILDREN).body())
        .isEqualTo("{{children:2}}");
  }

  @Test
  void request_depth_is_empty_for_absent_blank_invalid_or_non_positive_values() {
    assertThat(request(Map.of()).depth()).isEmpty();
    assertThat(request(Map.of("depth", "  ")).depth()).isEmpty();
    assertThat(request(Map.of("depth", "deep")).depth()).isEmpty();
    assertThat(request(Map.of("depth", "0")).depth()).isEmpty();
    assertThat(request(Map.of("depth", "-3")).depth()).isEmpty();
    assertThat(request(Map.of("depth", " 4 ")).depth()).hasValue(4);
  }

  @Test
  void request_all_accepts_true_case_insensitively_with_the_legacy_spelling_as_fallback() {
    assertThat(request(Map.of()).all()).isFalse();
    assertThat(request(Map.of("all", "TRUE")).all()).isTrue();
    assertThat(request(Map.of("all", "yes")).all()).isFalse();
    assertThat(request(Map.of("allChildren", "true")).all()).isTrue();
    // A non-blank "all" wins over the legacy spelling.
    assertThat(request(Map.of("all", "false", "allChildren", "true")).all()).isFalse();
    assertThat(request(Map.of("all", " ", "allChildren", "true")).all()).isTrue();
  }

  private static PageTreeReference request(Map<String, String> parameters) {
    return new PageTreeReference(PageTreeMacro.CHILDREN, null, parameters);
  }

  @Test
  void a_null_title_from_a_resolver_does_not_abort_the_conversion() {
    var options =
        ConversionOptions.defaults()
            .withPageLinkResolver(link -> "https://page/" + link.pageId())
            .withPageTreeResolver(
                request ->
                    List.of(PageTreeEntry.of(0, null).withPageId("1"), PageTreeEntry.of(0, null)));

    assertThat(AdfToMarkdown.with(options).convert(PAGETREE).body())
        .isEqualTo("- [https://page/1](https://page/1)");
  }
}
