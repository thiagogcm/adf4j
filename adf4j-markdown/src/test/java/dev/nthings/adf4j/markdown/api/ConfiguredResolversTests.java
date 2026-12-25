package dev.nthings.adf4j.markdown.api;

import static dev.nthings.adf4j.markdown.testing.AdfSnippets.MACRO_TYPE;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.atom;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.doc;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.link;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.node;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.paragraph;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.quote;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.text;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.ast.Adf;
import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.ConversionOptions;
import dev.nthings.adf4j.markdown.MarkdownResult;
import dev.nthings.adf4j.markdown.testing.AdfSnippets;
import dev.nthings.adf4j.metadata.ExcerptDefinition;
import dev.nthings.adf4j.result.UnresolvedResource;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

/// The `resolvers` section of the portable configuration answers as the callbacks of Java do.
class ConfiguredResolversTests {

  @Test
  void media_and_attachments_each_use_their_own_urls() {
    var document =
        doc(
            node(
                "mediaSingle",
                "{}",
                atom("media", "{\"type\":\"file\",\"id\":\"f1\",\"collection\":\"c/1\"}")),
            fileMedia("f2"),
            macro("viewpdf", "\"fileId\":{\"value\":\"f1\"}"));

    assertThat(
            convert(
                    """
                    {"files":{
                      "media":{"urls":{"f2":"listed/f2"},"template":"media/{collection}/{id}"},
                      "attachments":{"template":"files/{fileId}"}}}
                    """,
                    document)
                .body())
        .isEqualTo("[f1](media/c%2F1/f1)\n\n[f2](listed/f2)\n\n[PDF](files/f1)");
    assertThat(
            convert("{\"files\":{\"media\":{\"urls\":{\"f1\":\"a\",\"f2\":\"b\"}}}}", document)
                .body())
        .isEqualTo("[a](a)\n\n[b](b)\n\n[PDF](attachment:f1)");
  }

  @Test
  void a_blank_url_leaves_the_resource_to_the_template() {
    var document = doc(fileMedia("f1"));

    assertThat(
            convert(
                    "{\"files\":{\"media\":{\"urls\":{\"f1\":\" \"},\"template\":\"m/{id}\"}}}",
                    document)
                .body())
        .isEqualTo("[f1](m/f1)");
    assertThat(convert("{\"files\":{\"media\":{\"urls\":{\"f1\":\"\"}}}}", document).unresolved())
        .hasOnlyElementsOfType(UnresolvedResource.Media.class)
        .hasSize(1);
  }

  @Test
  void a_template_declines_a_resource_that_lacks_one_of_its_values() {
    var document =
        doc(
            node(
                "mediaSingle",
                "{}",
                atom("media", "{\"type\":\"file\",\"id\":\"f1\",\"collection\":\"\"}")),
            macro("viewpdf", "\"fileId\":{\"value\":\"f2\"}"));

    var result =
        convert(
            """
            {"files":{"media":{"template":"media/{collection}/{id}"},
                      "attachments":{"template":"files/{fileId}/{title}"}}}
            """,
            document);

    assertThat(result.body()).isEqualTo("[file](media:f1)\n\n[PDF](attachment:f2)");
    assertThat(result.unresolved())
        .extracting(UnresolvedResource::reason)
        .containsExactly(UnresolvedResource.Reason.NO_ANSWER, UnresolvedResource.Reason.NO_ANSWER);
  }

  /// The values come from the document, so they must not add a path, a query, or a scheme.
  @ParameterizedTest
  @CsvSource({
    "../escape, https://cdn/..%2Fescape",
    "a?b#c&d,   https://cdn/a%3Fb%23c%26d",
    "$1\uD83D\uDE00, https://cdn/%241%F0%9F%98%80"
  })
  void a_template_percent_encodes_its_values(String id, String url) {
    var document = doc(fileMedia(id));

    assertThat(
            convert("{\"files\":{\"media\":{\"template\":\"https://cdn/{id}\"}}}", document).body())
        .endsWith("(" + url + ")");
  }

  @Test
  void an_unsafe_scheme_in_a_configured_url_is_neutralized() {
    var document = doc(fileMedia("f1"));

    assertThat(
            convert("{\"files\":{\"media\":{\"urls\":{\"f1\":\"javascript:alert(1)\"}}}}", document)
                .body())
        .endsWith("](javascript%3Aalert(1))");
  }

  @ParameterizedTest
  @CsvSource({
    "{\"template\":\"pages/{pageId}.md\"},      pages/123.md#Plan",
    "{\"template\":\"pages/{pageId}.md#top\"},  pages/123.md#top",
    "{\"urls\":{\"123\":\"plan.md\"}},          plan.md#Plan"
  })
  void a_page_link_keeps_its_fragment_unless_the_url_has_one(String pageLinks, String expected) {
    var document =
        doc(
            paragraph(
                text("plan", link("https://x.atlassian.net/wiki/spaces/S/pages/123/T#Plan"))));

    assertThat(convert("{\"pageLinks\":" + pageLinks + "}", document).body())
        .isEqualTo("[plan](" + expected + ")");
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "{\"titles\":{\"123\":\"The plan\"}} | [The plan](https://x.atlassian.net/wiki/spaces/S/pages/123)",
        "{\"template\":\"{pageId}.md\",\"titles\":{\"123\":\"The plan\"}} | [The plan](123.md)",
        "{\"template\":\"{pageId}.md\",\"titles\":{\"123\":\" \",\"9\":\"Other\"}} | [https://x.atlassian.net/wiki/spaces/S/pages/123](123.md)"
      })
  void a_page_title_labels_a_smart_card(String pageLinks, String expected) {
    var card = atom("blockCard", "{\"url\":\"https://x.atlassian.net/wiki/spaces/S/pages/123\"}");

    assertThat(convert("{\"pageLinks\":" + pageLinks + "}", doc(card)).body()).isEqualTo(expected);
  }

  @Test
  void a_page_id_answers_for_one_space_and_one_title() {
    var document =
        doc(
            paragraph(
                text("a", link("https://x.atlassian.net/wiki/display/docs/Release+Notes")),
                text("b", link("https://x.atlassian.net/wiki/display/OPS/Release+Notes"))));

    assertThat(
            convert(
                    """
                    {"pageLinks":{"template":"{pageId}.md"},
                     "pageIds":[{"spaceKey":"DOCS","title":" Release notes ","pageId":"7"}]}
                    """,
                    document)
                .body())
        .isEqualTo("[a](7.md)[b](https://x.atlassian.net/wiki/display/OPS/Release+Notes)");
  }

  @Test
  void page_trees_answer_for_one_macro_and_one_root() {
    var document =
        doc(
            macro("pagetree", ""),
            macro("pagetree", "\"root\":{\"value\":\"Home\"}"),
            macro("children", ""),
            macro("children", "\"page\":{\"value\":\"Home\"}"));

    var result =
        convert(
            """
            {"pageLinks":{"template":"{pageId}.md"},
             "pageTrees":[
               {"macro":"PAGETREE","entries":[
                 {"title":"Overview","pageId":"1"},{"depth":1,"title":"Details"}]},
               {"macro":"PAGETREE","root":" Home ","entries":[]},
               {"macro":"CHILDREN","root":"Home","entries":[{"title":"First"}]},
               {"macro":"CHILDREN","root":"Home","entries":[{"title":"Second"}]}]}
            """,
            document);

    assertThat(result.body())
        .isEqualTo("- [Overview](1.md)\n  - Details\n\n{{children}}\n\n- First");
    assertThat(result.unresolved())
        .singleElement()
        .isInstanceOf(UnresolvedResource.PageTree.class)
        .extracting(UnresolvedResource::path)
        .isEqualTo("/content/2");
  }

  @Test
  void a_page_tree_without_a_root_answers_for_the_default_root_of_its_macro() {
    var document =
        doc(
            macro("children", ""),
            macro("children", "\"page\":{\"value\":\"@self\"}"),
            macro("children", "\"page\":{\"value\":\"@parent\"}"),
            macro("pagetree", "\"root\":{\"value\":\"@home\"}"));

    var result =
        convert(
            """
            {"pageTrees":[
               {"macro":"CHILDREN","entries":[{"title":"Child"}]},
               {"macro":"CHILDREN","root":"@parent","entries":[{"title":"Sibling"}]},
               {"macro":"PAGETREE","entries":[{"title":"Top"}]}]}
            """,
            document);

    assertThat(result.body().lines().filter(line -> line.startsWith("- ")))
        .containsExactly("- Child", "- Child", "- Sibling", "- Top");
    assertThat(result.unresolved()).isEmpty();
  }

  @Test
  void excerpts_answer_for_one_page_and_one_name() {
    var document =
        doc(
            macro("excerpt-include", "\"\":{\"value\":\" Notices \"}"),
            macro(
                "excerpt-include", "\"\":{\"value\":\"Notices\"},\"name\":{\"value\":\"summary\"}"),
            macro(
                "excerpt-include",
                "\"\":{\"value\":\"Notices\"},\"name\":{\"value\":\"missing\"}"));

    var result =
        convert(
            """
            {"excerpts":[
              {"page":"Notices","markdown":"**whole**"},
              {"page":"Notices","excerptName":"summary","markdown":"_short_"}]}
            """,
            document);

    assertThat(result.body())
        .isEqualTo("**whole**\n\n_short_\n\n\\[Excerpt include: Notices / missing\\]");
    assertThat(result.unresolved())
        .hasOnlyElementsOfType(UnresolvedResource.Excerpt.class)
        .hasSize(1);
  }

  @Test
  void a_macro_with_a_body_keeps_it_instead_of_the_configured_excerpt() {
    var params = "{\"\":{\"value\":\"Notices\"}}";
    var body = paragraph(text("body"));
    var document =
        doc(
            AdfSnippets.macro("bodiedExtension", "excerpt-include", params, body),
            AdfSnippets.macro(
                "multiBodiedExtension",
                "excerpt-include",
                params,
                node("extensionFrame", "{}", body)));

    var result =
        convert("{\"excerpts\":[{\"page\":\"Notices\",\"markdown\":\"never\"}]}", document);

    assertThat(result.body()).containsSubsequence("body", "body").doesNotContain("never");
  }

  @Test
  void extensions_answer_by_key_and_optional_type_before_excerpts() {
    var document =
        doc(
            macro("chart", "\"src\":{\"value\":\"a_b.png\"}"),
            macro("excerpt-include", "\"\":{\"value\":\"Notices\"}"));

    assertThat(
            convert(
                    """
                    {"excerpts":[{"page":"Notices","markdown":"never"}],
                     "extensions":[
                       {"extensionType":"com.example","extensionKey":"chart","template":"never"},
                       {"extensionKey":"chart","template":"![chart]({src}){missing}"},
                       {"extensionType":"%s","extensionKey":"excerpt-include","template":"See {}"}]}
                    """
                        .formatted(MACRO_TYPE),
                    document)
                .body())
        .isEqualTo("![chart](a_b.png)\n\nSee Notices");
  }

  @Test
  void a_callback_replaces_the_configured_resolver() {
    var options =
        ConversionOptions.fromJson(
            """
            {"resolvers":{"files":{"media":{"template":"configured/{id}"}},
                          "pageLinks":{"template":"pages/{pageId}"}}}
            """);
    var document =
        doc(
            fileMedia("f1"),
            atom("blockCard", "{\"url\":\"https://x.atlassian.net/wiki/spaces/S/pages/123/T\"}"));

    var converter = options.toBuilder().resolvers(r -> r.files(_ -> "callback")).build();

    assertThat(converter.convert(document).body()).contains("(callback)").contains("pages/123");
  }

  @Test
  void excerpts_and_extensions_are_replaced_apart() {
    var options =
        ConversionOptions.fromJson(
            """
            {"resolvers":{"excerpts":[{"page":"Notices","markdown":"configured excerpt"}],
                          "extensions":[{"extensionKey":"chart","template":"configured chart"}]}}
            """);
    var document =
        doc(
            macro("excerpt-include", "\"\":{\"value\":\"Notices\"}"),
            macro("chart", "\"src\":{\"value\":\"a.png\"}"));
    var excerpt = new ExcerptDefinition(null, List.of(Adf.paragraph("callback excerpt")));

    assertThat(body(options, r -> r.excerpts(_ -> excerpt), document))
        .isEqualTo("callback excerpt\n\nconfigured chart");
    assertThat(body(options, r -> r.excerpts(null), document))
        .isEqualTo("\\[Excerpt include: Notices\\]\n\nconfigured chart");
    assertThat(
            body(
                options,
                r ->
                    r.extensions(
                        (node, _) -> "chart".equals(node.extensionKey()) ? "callback chart" : null),
                document))
        .isEqualTo("configured excerpt\n\ncallback chart");
  }

  private static String body(
      ConversionOptions options, Consumer<AdfToMarkdown.Resolvers> section, String document) {
    return options.toBuilder().resolvers(section).build().convert(document).body();
  }

  private static MarkdownResult convert(String resolvers, String document) {
    var json = "{\"resolvers\":" + resolvers + "}";
    assertThat(ConversionOptionsTests.SCHEMA.validate(JsonMapper.shared().readTree(json)))
        .isEmpty();
    return ConversionOptions.fromJson(json).toBuilder().build().convert(document);
  }

  private static String fileMedia(String id) {
    var attrs = "{\"type\":\"file\",\"id\":" + quote(id) + "}";
    return node("mediaSingle", "{}", atom("media", attrs));
  }

  private static String macro(String key, String params) {
    return AdfSnippets.macro("extension", key, "{" + params + "}");
  }
}
