package dev.nthings.adf4j.markdown.reporting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.testing.Outcome;
import dev.nthings.adf4j.options.PageTreeEntry;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.FieldSource;

/// A conversion reports diagnostics and unresolved dependencies. Severity decides `isSuccess`
/// and `hasWarnings`, and each scenario pins the outcome so an extra report fails.
class ReportingTests {

  private static final String MACROS = "com.atlassian.confluence.macro.core";
  private static final String HI = paragraph(text("Hi"));
  private static final String UNKNOWN_BLOCK = "{\"type\":\"mysteryBlock\"}";
  private static final String UNKNOWN_MARK =
      paragraph("{\"type\":\"text\",\"text\":\"hi\",\"marks\":[{\"type\":\"futureMark\"}]}");
  private static final String SPANNED_CELL =
      "{\"type\":\"tableCell\",\"attrs\":{\"colspan\":2},\"content\":[" + HI + "]}";
  private static final String ROOTED_PAGETREE =
      macro("extension", "pagetree", "{\"root\":{\"value\":\"Docs Home\"}}");
  private static final String PAGE_LINK =
      paragraph(
          "{\"type\":\"text\",\"text\":\"spec\",\"marks\":[{\"type\":\"link\",\"attrs\":"
              + "{\"href\":\"https://x.example/wiki/spaces/S/pages/12345/Spec\"}}]}");

  record Scenario(String json, AdfToMarkdown converter, String outcome) {}

  private static final List<Arguments> diagnostics =
      List.of(
          scenario("a clean document reports nothing", doc(HI), "Hi"),
          scenario(
              "an unsupported version is a warning on the root",
              "{\"type\":\"doc\",\"version\":2,\"content\":[" + HI + "]}",
              """
              Hi
              == diagnostics
              WARNING UNSUPPORTED_VERSION NONE /version"""),
          scenario(
              "unreadable JSON is an error with an empty body",
              "{",
              """

              == diagnostics
              ERROR INVALID_JSON NONE"""),
          scenario(
              "an unknown node becomes a placeholder by default",
              doc(HI, UNKNOWN_BLOCK),
              """
              Hi

              \\[Unsupported: mysteryBlock\\]
              == diagnostics
              WARNING UNKNOWN_NODE_PLACEHOLDER PLACEHOLDER /content/1"""),
          scenario(
              "a skipped unknown node is dropped content",
              doc(HI, UNKNOWN_BLOCK),
              policy(UnknownNodePolicy.SKIP),
              """
              Hi
              == diagnostics
              WARNING UNKNOWN_NODE_SKIPPED CONTENT_DROPPED /content/1"""),
          scenario(
              "a preserved unknown node is only noted",
              doc(HI, UNKNOWN_BLOCK),
              policy(UnknownNodePolicy.PRESERVE_RAW),
              """
              Hi

              ```json
              {"type":"mysteryBlock"}
              ```
              == diagnostics
              INFO UNKNOWN_NODE_PRESERVED NONE /content/1"""),
          scenario(
              "a rejected unknown node fails the conversion",
              doc(HI, UNKNOWN_BLOCK),
              policy(UnknownNodePolicy.FAIL),
              """

              == diagnostics
              ERROR UNKNOWN_NODE_REJECTED NONE /content/1"""),
          scenario(
              "an unknown mark is dropped while its text renders",
              doc(UNKNOWN_MARK),
              """
              hi
              == diagnostics
              WARNING UNKNOWN_MARK_DROPPED CONTENT_DROPPED /content/0/content/0/marks/0"""),
          scenario(
              "preserving raw nodes still reports dropped marks",
              doc(UNKNOWN_BLOCK, UNKNOWN_MARK),
              policy(UnknownNodePolicy.PRESERVE_RAW),
              """
              ```json
              {"type":"mysteryBlock"}
              ```

              hi
              == diagnostics
              INFO UNKNOWN_NODE_PRESERVED NONE /content/0
              WARNING UNKNOWN_MARK_DROPPED CONTENT_DROPPED /content/1/content/0/marks/0"""),
          scenario(
              "a blank-typed unknown block and inline still render their placeholders",
              doc("{\"type\":\"\"}", paragraph("{\"type\":\"\"}")),
              """
              \\[Unsupported\\]

              \\[Unsupported inline\\]
              == diagnostics
              WARNING UNKNOWN_NODE_PLACEHOLDER PLACEHOLDER /content/0
              WARNING UNKNOWN_NODE_PLACEHOLDER PLACEHOLDER /content/1/content/0"""),
          scenario(
              "a known node in a parent that cannot hold it is dropped content",
              doc(node("bulletList", node("listItem", HI), HI)),
              """
              - Hi
              == diagnostics
              WARNING MISPLACED_NODE_DROPPED CONTENT_DROPPED /content/0/content/1"""),
          scenario(
              "an unknown node with no place for a placeholder is dropped content",
              doc(node("bulletList", UNKNOWN_BLOCK, node("listItem", HI))),
              """
              - Hi
              == diagnostics
              WARNING UNKNOWN_NODE_SKIPPED CONTENT_DROPPED /content/0/content/0"""),
          scenario(
              "an unknown node with no place for a placeholder still fails under FAIL",
              doc(node("layoutSection", node("layoutColumn", HI), UNKNOWN_BLOCK)),
              policy(UnknownNodePolicy.FAIL),
              """

              == diagnostics
              ERROR UNKNOWN_NODE_REJECTED NONE /content/0/content/1"""),
          scenario(
              "a table without cells reports only the content it drops",
              doc(node("table", node("tableRow", HI), HI)),
              """

              == diagnostics
              WARNING MISPLACED_NODE_DROPPED CONTENT_DROPPED /content/0/content/1
              WARNING MISPLACED_NODE_DROPPED CONTENT_DROPPED /content/0/content/0/content/0"""),
          scenario(
              "an HTML table reports the content its rows drop",
              doc(node("table", node("tableRow", HI), node("tableRow", SPANNED_CELL, HI))),
              """
              <table><tr><td colspan="2">Hi</td></tr></table>
              == diagnostics
              WARNING MISPLACED_NODE_DROPPED CONTENT_DROPPED /content/0/content/0/content/0
              WARNING MISPLACED_NODE_DROPPED CONTENT_DROPPED /content/0/content/1/content/1"""),
          scenario(
              "a layout with one column changes nothing",
              doc(node("layoutSection", node("layoutColumn", HI))),
              "Hi"),
          scenario(
              "marks beside code lose their style",
              doc(
                  paragraph(
                      "{\"type\":\"text\",\"text\":\"x\",\"marks\":[{\"type\":\"code\"},"
                          + "{\"type\":\"strong\"},{\"type\":\"textColor\",\"attrs\":"
                          + "{\"color\":\"#ff0000\"}}]}")),
              AdfToMarkdown.builder().markdown(m -> m.htmlVisualMarks(true)).build(),
              """
              `x`
              == diagnostics
              INFO VISUAL_MARK_OMITTED STYLE_OMITTED /content/0/content/0/marks/1
              INFO VISUAL_MARK_OMITTED STYLE_OMITTED /content/0/content/0/marks/2"""),
          scenario(
              "each unsupported macro occurrence has its own diagnostic",
              doc(
                  macro("extension", "widget", "{}"),
                  paragraph(text("See "), macro("inlineExtension", "widget", "{}")),
                  macro("extension", "detailssummary", "{}")),
              """
              \\[Extension: com.atlassian.confluence.macro.core/widget\\]

              See \\[Extension: com.atlassian.confluence.macro.core/widget\\]

              \\[Extension: com.atlassian.confluence.macro.core/detailssummary\\]
              == diagnostics
              WARNING UNSUPPORTED_MACRO PLACEHOLDER /content/0
              WARNING UNSUPPORTED_MACRO PLACEHOLDER /content/1/content/1
              WARNING UNSUPPORTED_MACRO PLACEHOLDER /content/2"""),
          scenario(
              "a macro with fallback text is not unsupported",
              doc(
                  "{\"type\":\"extension\",\"attrs\":{\"extensionType\":\""
                      + MACROS
                      + "\",\"extensionKey\":\"detailssummary\",\"text\":\"Static fallback\"}}"),
              "Static fallback"),
          scenario(
              "an excerpt raises no diagnostic; a children tree without a resolver is unresolved",
              doc(
                  macro("extension", "children", "{}"),
                  macro("bodiedExtension", "excerpt", "{}", HI)),
              """
              {{children}}

              Hi
              == diagnostics
              WARNING PAGE_TREE_UNRESOLVED PLACEHOLDER /content/0
              == unresolved
              PageTree NO_ANSWER /content/0 fallback={{children}}"""),
          scenario(
              "a custom renderer takes over an unsupported macro",
              doc(macro("extension", "detailssummary", "{}")),
              AdfToMarkdown.builder().resolvers(r -> r.extensions((_, _) -> "- a row")).build(),
              "- a row"));

  private static final List<Arguments> unresolved =
      List.of(
          scenario(
              "a page link without a resolver is kept as is",
              doc(PAGE_LINK),
              "[spec](https://x.example/wiki/spaces/S/pages/12345/Spec)"),
          scenario(
              "a declined page link rewrite keeps the original link",
              doc(PAGE_LINK),
              AdfToMarkdown.builder().resolvers(r -> r.pageLinks(request -> null)).build(),
              "[spec](https://x.example/wiki/spaces/S/pages/12345/Spec)"),
          scenario(
              "a resolved page link is rewritten",
              doc(PAGE_LINK),
              AdfToMarkdown.builder()
                  .resolvers(r -> r.pageLinks(request -> "pages/" + request.pageId() + ".md"))
                  .build(),
              "[spec](pages/12345.md)"),
          scenario(
              "a page tree without a resolver leaves its token",
              doc(ROOTED_PAGETREE),
              """
              {{pagetree:Docs Home}}
              == diagnostics
              WARNING PAGE_TREE_UNRESOLVED PLACEHOLDER /content/0
              == unresolved
              PageTree NO_ANSWER /content/0 fallback={{pagetree:Docs Home}}"""),
          scenario(
              "a declined page tree leaves its token",
              doc(ROOTED_PAGETREE),
              AdfToMarkdown.builder().resolvers(r -> r.pageTrees(request -> null)).build(),
              """
              {{pagetree:Docs Home}}
              == diagnostics
              WARNING PAGE_TREE_UNRESOLVED PLACEHOLDER /content/0
              == unresolved
              PageTree NO_ANSWER /content/0 fallback={{pagetree:Docs Home}}"""),
          scenario(
              "an empty page tree is an answer",
              doc(ROOTED_PAGETREE),
              AdfToMarkdown.builder().resolvers(r -> r.pageTrees(request -> List.of())).build(),
              ""),
          scenario(
              "an unresolved page keeps its title, and an untitled one leaves the output",
              doc(ROOTED_PAGETREE),
              AdfToMarkdown.builder()
                  .resolvers(
                      r ->
                          r.pageTrees(
                              request ->
                                  List.of(
                                      PageTreeEntry.of(0, "Intro").withPageId("1"),
                                      PageTreeEntry.of(0, "").withPageId("2"))))
                  .build(),
              """
              - Intro
              == diagnostics
              WARNING PAGE_UNRESOLVED NONE /content/0
              WARNING PAGE_UNRESOLVED CONTENT_DROPPED /content/0
              == unresolved
              Page NO_ANSWER /content/0 fallback=Intro
              Page NO_ANSWER /content/0 fallback="""),
          scenario(
              "an attachments macro without an inventory is unresolved, not unsupported",
              doc(macro("extension", "attachments", "{}")),
              """
              \\[Extension: com.atlassian.confluence.macro.core/attachments\\]
              == diagnostics
              WARNING ATTACHMENT_INVENTORY_MISSING PLACEHOLDER /content/0
              == unresolved
              AttachmentInventory MISSING_INVENTORY /content/0 \
              fallback=\\[Extension: com.atlassian.confluence.macro.core/attachments\\]"""),
          scenario(
              "a page tree answer with a null entry is a failed callback",
              doc(ROOTED_PAGETREE),
              AdfToMarkdown.builder()
                  .resolvers(
                      r ->
                          r.pageTrees(request -> Arrays.asList(PageTreeEntry.of(0, "Intro"), null)))
                  .build(),
              """
              {{pagetree:Docs Home}}
              == diagnostics
              WARNING CALLBACK_FAILED NONE /content/0
              WARNING PAGE_TREE_UNRESOLVED PLACEHOLDER /content/0
              == unresolved
              PageTree CALLBACK_FAILED /content/0 fallback={{pagetree:Docs Home}}"""),
          scenario(
              "a failing page tree resolver is reported with its failure",
              doc(ROOTED_PAGETREE),
              AdfToMarkdown.builder()
                  .resolvers(
                      r ->
                          r.pageTrees(
                              request -> {
                                throw new IllegalStateException("lookup failed");
                              }))
                  .build(),
              """
              {{pagetree:Docs Home}}
              == diagnostics
              WARNING CALLBACK_FAILED NONE /content/0
              WARNING PAGE_TREE_UNRESOLVED PLACEHOLDER /content/0
              == unresolved
              PageTree CALLBACK_FAILED /content/0 fallback={{pagetree:Docs Home}}"""));

  @ParameterizedTest(name = "{argumentSetName}")
  @FieldSource({"diagnostics", "unresolved"})
  void conversion_reports_exactly_what_happened(Scenario scenario) {
    var result = scenario.converter().convert(scenario.json());

    assertThat(Outcome.of(result)).isEqualTo(scenario.outcome());
  }

  private static Arguments scenario(String name, String json, String outcome) {
    return scenario(name, json, AdfToMarkdown.create(), outcome);
  }

  private static Arguments scenario(
      String name, String json, AdfToMarkdown converter, String outcome) {
    return argumentSet(name, new Scenario(json, converter, outcome));
  }

  private static AdfToMarkdown policy(UnknownNodePolicy policy) {
    return AdfToMarkdown.builder().unknownNodes(policy).build();
  }

  private static String doc(String... blocks) {
    return "{\"type\":\"doc\",\"version\":1,\"content\":[" + String.join(",", blocks) + "]}";
  }

  private static String node(String type, String... children) {
    return "{\"type\":\"" + type + "\",\"content\":[" + String.join(",", children) + "]}";
  }

  private static String paragraph(String... inlines) {
    return node("paragraph", inlines);
  }

  private static String text(String value) {
    return "{\"type\":\"text\",\"text\":\"" + value + "\"}";
  }

  private static String macro(String type, String key, String params, String... content) {
    var body = content.length == 0 ? "" : ",\"content\":[" + String.join(",", content) + "]";
    return "{\"type\":\""
        + type
        + "\",\"attrs\":{\"extensionType\":\""
        + MACROS
        + "\",\"extensionKey\":\""
        + key
        + "\",\"parameters\":{\"macroParams\":"
        + params
        + "}}"
        + body
        + "}";
  }
}
