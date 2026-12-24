package dev.nthings.adf4j.markdown.options;

import static dev.nthings.adf4j.markdown.testing.AdfSnippets.doc;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.macro;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.paragraph;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.text;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.ConversionOptions;
import dev.nthings.adf4j.markdown.ExtensionRenderer;
import dev.nthings.adf4j.markdown.MarkdownResult;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import dev.nthings.adf4j.result.Diagnostic;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ExtensionRendererOptionsTests {

  private static final String BLOCK_EXTENSION =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "extension",
            "attrs": {
              "extensionType": "com.acme.macros",
              "extensionKey": "jira-issue",
              "parameters": { "macroParams": { "key": { "value": "PROJ-42" } } }
            }
          }
        ]
      }
      """;

  private static final String INLINE_EXTENSION =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "paragraph",
            "content": [
              { "type": "text", "text": "See " },
              {
                "type": "inlineExtension",
                "attrs": {
                  "extensionType": "com.acme.macros",
                  "extensionKey": "jira-issue",
                  "parameters": { "macroParams": { "key": { "value": "PROJ-7" } } }
                }
              }
            ]
          }
        ]
      }
      """;

  private static final String REPORT =
      macro("bodiedExtension", "report", "{}", paragraph(text("Body")));

  private static final String UNKNOWN = "{\"type\":\"mystery\"}";

  private static ExtensionRenderer jiraIssue(String body) {
    return (extension, _) ->
        "com.acme.macros".equals(extension.extensionType())
                && "jira-issue".equals(extension.extensionKey())
            ? body.formatted(extension.macroParams().value("key"))
            : null;
  }

  @Test
  void without_a_renderer_an_unknown_extension_falls_back_to_a_placeholder() {
    var markdown = AdfToMarkdown.create().convert(BLOCK_EXTENSION).body().strip();

    assertThat(markdown).isEqualTo("\\[Extension: com.acme.macros/jira-issue\\]");
  }

  @Test
  void a_custom_renderer_renders_a_block_extension() {
    var options =
        ConversionOptions.defaults()
            .withExtensionRenderers(
                List.of(jiraIssue("[%1$s](https://jira.example.com/browse/%1$s)")));
    var markdown = AdfToMarkdown.with(options).convert(BLOCK_EXTENSION).body().strip();

    assertThat(markdown).isEqualTo("[PROJ-42](https://jira.example.com/browse/PROJ-42)");
  }

  @Test
  void a_custom_renderer_renders_an_inline_extension() {
    var options = ConversionOptions.defaults().withExtensionRenderers(List.of(jiraIssue("#%s")));
    var markdown = AdfToMarkdown.with(options).convert(INLINE_EXTENSION).body().strip();

    assertThat(markdown).isEqualTo("See #PROJ-7");
  }

  @Test
  void a_renderer_that_declines_falls_through_to_the_default() {
    var options = ConversionOptions.defaults().withExtensionRenderers(List.of((_, _) -> null));
    var markdown = AdfToMarkdown.with(options).convert(BLOCK_EXTENSION).body().strip();

    assertThat(markdown).isEqualTo("\\[Extension: com.acme.macros/jira-issue\\]");
  }

  @Test
  void a_renderer_that_throws_is_contained_and_falls_through_to_the_default() {
    ExtensionRenderer throwing =
        (_, _) -> {
          throw new RuntimeException("boom");
        };
    var options = ConversionOptions.defaults().withExtensionRenderers(List.of(throwing));
    var markdown = AdfToMarkdown.with(options).convert(BLOCK_EXTENSION).body().strip();

    assertThat(markdown).isEqualTo("\\[Extension: com.acme.macros/jira-issue\\]");
  }

  @Test
  void renderers_are_consulted_in_order_and_the_first_match_wins() {
    var options =
        ConversionOptions.defaults()
            .withExtensionRenderers(List.of(jiraIssue("first:%s"), jiraIssue("second:%s")));
    var markdown = AdfToMarkdown.with(options).convert(BLOCK_EXTENSION).body().strip();

    assertThat(markdown).isEqualTo("first:PROJ-42");
  }

  @Test
  void an_answer_replaces_the_whole_extension_and_an_empty_one_suppresses_it() {
    var bodied = doc(REPORT, paragraph(text("after")));

    assertThat(convert(bodied, (_, _) -> "Custom").body()).isEqualTo("Custom\n\nafter");
    assertThat(convert(bodied, (_, _) -> "").body()).isEqualTo("after");
  }

  @Test
  void a_renderer_places_the_body_where_it_wants() {
    var result =
        convert(
            doc(REPORT), (_, context) -> "**Header**\n\n" + context.renderBody() + "\n\n*Footer*");

    assertThat(result.body()).isEqualTo("**Header**\n\nBody\n\n*Footer*");
  }

  @Test
  void a_multi_bodied_extension_renders_all_its_bodies() {
    var frame = "{\"type\":\"extensionFrame\",\"content\":[%s]}";
    var tabs =
        macro(
            "multiBodiedExtension",
            "tabs",
            "{}",
            frame.formatted(paragraph(text("One"))),
            frame.formatted(paragraph(text("Two"))));

    var result = convert(doc(tabs), (_, context) -> "Tabs\n\n" + context.renderBody());

    assertThat(result.body()).isEqualTo("Tabs\n\nOne\n\nTwo");
  }

  @Test
  void an_extension_without_a_body_has_an_empty_one() {
    var bodies = new ArrayList<String>();
    ExtensionRenderer recording =
        (_, context) -> {
          bodies.add(context.renderBody());
          return "x";
        };

    convert(BLOCK_EXTENSION, recording);
    convert(INLINE_EXTENSION, recording);

    assertThat(bodies).containsExactly("", "");
  }

  @Test
  void a_body_that_several_ask_for_renders_once() {
    var lossy = doc(macro("bodiedExtension", "report", "{}", UNKNOWN));
    ExtensionRenderer peeking =
        (_, context) -> {
          assertThat(context.renderBody()).isEqualTo(context.renderBody());
          return null;
        };

    var result = convert(lossy, peeking, peeking);

    assertThat(result.body())
        .isEqualTo(
            """
            \\[Extension: com.atlassian.confluence.macro.core/report\\]

            \\[Unsupported: mystery\\]""");
    assertThat(result.diagnostics())
        .extracting(Diagnostic::code)
        .containsExactlyInAnyOrder(
            Diagnostic.Code.UNKNOWN_NODE_PLACEHOLDER, Diagnostic.Code.UNSUPPORTED_MACRO);
  }

  @Test
  void a_body_that_nobody_asks_for_reports_nothing() {
    var lossy = doc(macro("bodiedExtension", "report", "{}", UNKNOWN));

    assertThat(convert(lossy, (_, _) -> "Custom").diagnostics()).isEmpty();
  }

  @Test
  void a_rejected_node_in_the_body_fails_the_conversion_even_when_the_renderer_catches_it() {
    var lossy = doc(macro("bodiedExtension", "report", "{}", UNKNOWN));
    ExtensionRenderer catching =
        (_, context) -> {
          try {
            return context.renderBody();
          } catch (RuntimeException swallowed) {
            return "swallowed";
          }
        };

    for (var renderer : List.<ExtensionRenderer>of((_, c) -> c.renderBody(), catching)) {
      var options =
          ConversionOptions.defaults()
              .withUnknownNodePolicy(UnknownNodePolicy.FAIL)
              .withExtensionRenderers(List.of(renderer));
      var result = AdfToMarkdown.with(options).convert(lossy);

      assertThat(result.isSuccess()).isFalse();
      assertThat(result.body()).isEmpty();
      assertThat(result.diagnostics())
          .singleElement()
          .satisfies(
              diagnostic -> {
                assertThat(diagnostic.code()).isEqualTo(Diagnostic.Code.UNKNOWN_NODE_REJECTED);
                assertThat(diagnostic.path()).isEqualTo("/content/0/content/0");
              });
    }
  }

  @Test
  void escaped_text_never_reads_as_markdown() {
    var hostile = "# *a* [b](c) <i>\n- d";

    var result = convert(BLOCK_EXTENSION, (_, context) -> context.escape(hostile));

    assertThat(result.body()).isEqualTo("\\# \\*a\\* \\[b\\](c) \\<i>\n\\- d");
  }

  @Test
  void the_context_locates_the_extension() {
    var paths = new ArrayList<String>();
    ExtensionRenderer recording =
        (_, context) -> {
          paths.add(context.path());
          return null;
        };

    convert(BLOCK_EXTENSION, recording);
    convert(INLINE_EXTENSION, recording);

    assertThat(paths).containsExactly("/content/0", "/content/0/content/1");
  }

  @Test
  void a_renderer_inserts_verbatim_markdown_for_an_excerpt_include() {
    // Documented recipe: an ExcerptResolver answers with ADF, a renderer with Markdown.
    var include =
        doc(macro("extension", "excerpt-include", "{\"\":{\"value\":\"Shared Notices\"}}"));
    ExtensionRenderer excerpts =
        (extension, _) ->
            "excerpt-include".equals(extension.extensionKey())
                    && "Shared Notices".equals(extension.macroParams().value(""))
                ? "**Shared** notice body"
                : null;

    var result = convert(include, excerpts);

    assertThat(result.body()).isEqualTo("**Shared** notice body");
    assertThat(result.unresolved()).isEmpty();
    assertThat(result.diagnostics()).isEmpty();
  }

  @Test
  void a_bodied_excerpt_stays_transparent_when_every_renderer_declines() {
    var excerpt = doc(macro("bodiedExtension", "excerpt", "{}", paragraph(text("Body"))));

    assertThat(convert(excerpt, (_, _) -> null).body()).isEqualTo("Body");
  }

  private static MarkdownResult convert(String adf, ExtensionRenderer... renderers) {
    var options = ConversionOptions.defaults().withExtensionRenderers(List.of(renderers));
    return AdfToMarkdown.with(options).convert(adf);
  }
}
