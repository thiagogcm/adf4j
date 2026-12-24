package dev.nthings.adf4j.markdown.oracle;

import static dev.nthings.adf4j.markdown.oracle.CommonMarkTestSupport.parsed;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.anchor;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.atom;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.bulletList;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.doc;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.heading;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.item;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.mark;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.node;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.paragraph;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.quote;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.text;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.markdown.AdfToMarkdown;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/// Text of the document stays text, whatever carries it and wherever it sits: it opens no heading,
/// list, link, or HTML element.
class LiteralTextOracleTests {

  private static final List<String> PAYLOADS =
      List.of(
          "# a",
          "1. a",
          "a | b",
          "a\n# b",
          "a\n\n# b",
          "a\n\n- b",
          "a\r\n\r\n> b",
          "a\n\n    b",
          "a\n===",
          "a\n  = ",
          "| a | b |\n| --- | :-: |\n| c | d |",
          "a | b\n---|---",
          "a | b\n :-- | --:",
          "a\n\n[b](javascript:alert(1))",
          "a\n\n<script>alert(1)</script>",
          "a\"><script>alert(1)</script>");

  /// What carries the text. An inline goes in a paragraph where the place takes blocks.
  private enum Carrier {
    TEXT(true, value -> text(value)),
    CODE(true, value -> text(value, mark("code"))),
    LINK_TITLE(
        true,
        value ->
            text("x", mark("link", "{\"href\":\"https://e.com\",\"title\":" + quote(value) + "}"))),
    MENTION(true, value -> atom("mention", "{\"text\":" + quote(value) + "}")),
    STATUS(true, value -> atom("status", "{\"text\":" + quote(value) + "}")),
    ANCHOR(true, value -> anchor(value)),
    IMAGE_ALT(
        true,
        value ->
            atom(
                "mediaInline",
                "{\"type\":\"external\",\"url\":\"https://e.com/a.png\",\"alt\":"
                    + quote(value)
                    + "}")),
    EXTENSION_TEXT(
        true,
        value ->
            atom(
                "inlineExtension",
                "{\"extensionType\":\"x\",\"extensionKey\":\"y\",\"text\":" + quote(value) + "}")),
    EXPAND_TITLE(
        false, value -> node("expand", "{\"title\":" + quote(value) + "}", paragraph(text("x")))),
    CODE_BLOCK(false, value -> node("codeBlock", "{}", text(value)));

    private final boolean inline;
    private final UnaryOperator<String> json;

    Carrier(boolean inline, UnaryOperator<String> json) {
      this.inline = inline;
      this.json = json;
    }

    String block(String value) {
      return inline ? paragraph(json.apply(value)) : json.apply(value);
    }
  }

  @ParameterizedTest
  @EnumSource
  void document_text_adds_no_structure(Carrier carrier) {
    for (var payload : PAYLOADS) {
      var block = carrier.block(payload);
      var harmless = carrier.block("x");
      assertSameStructure(doc(block), doc(harmless), payload);
      assertSameStructure(doc(bulletList(item(block))), doc(bulletList(item(harmless))), payload);
      assertSameStructure(blockTask(block), blockTask(harmless), payload);
      assertSameStructure(table("tableHeader", block), table("tableHeader", harmless), payload);
      // A span makes it an HTML table.
      assertSameStructure(spanned(block), spanned(harmless), payload);
      if (carrier.inline) {
        assertSameStructure(
            doc(heading(2, carrier.json.apply(payload))),
            doc(heading(2, carrier.json.apply("x"))),
            payload);
      }
    }
  }

  private static void assertSameStructure(String adf, String harmless, String payload) {
    var markdown = AdfToMarkdown.create().convert(adf).body();

    assertThat(elements(markdown))
        .as("elements of %s, for %s", markdown, payload)
        .isEqualTo(elements(AdfToMarkdown.create().convert(harmless).body()));
  }

  // Line breaks in the text may add breaks and paragraphs.
  private static Set<String> elements(String markdown) {
    return parsed(markdown).body().getAllElements().stream()
        .map(element -> element.tagName() + (element.hasAttr("href") ? "[href]" : ""))
        .filter(element -> !element.equals("br") && !element.equals("p"))
        .collect(Collectors.toSet());
  }

  private static String blockTask(String block) {
    return doc(node("taskList", "{}", node("blockTaskItem", "{\"state\":\"TODO\"}", block)));
  }

  private static String table(String cellType, String block) {
    return doc(node("table", "{}", node("tableRow", "{}", node(cellType, "{}", block))));
  }

  private static String spanned(String block) {
    return doc(
        node("table", "{}", node("tableRow", "{}", node("tableCell", "{\"colspan\":2}", block))));
  }
}
