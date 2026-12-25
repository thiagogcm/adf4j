package dev.nthings.adf4j.internal.analyze;

import static dev.nthings.adf4j.ast.Adf.heading;
import static dev.nthings.adf4j.ast.Adf.panel;
import static dev.nthings.adf4j.ast.Adf.paragraph;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.ast.PanelType;
import dev.nthings.adf4j.internal.AttachmentInventory;
import dev.nthings.adf4j.metadata.OutlineHeading;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.FieldSource;

class AdfHeadingCollectorTests {

  private static final List<Arguments> heading_outline_documents =
      List.of(
          argumentSet(
              "single heading gets a generated slug anchor",
              new HeadingOutlineCase(
                  adfWithHeading(2, "Getting Started"),
                  List.of(new ExpectedHeading(2, "Getting Started", "getting-started")))),
          argumentSet(
              "repeated headings get stable generated anchor suffixes",
              new HeadingOutlineCase(
                  """
                  {
                    "type": "doc",
                    "version": 1,
                    "content": [
                      {
                        "type": "heading",
                        "attrs": {"level": 2},
                        "content": [{"type": "text", "text": "Section"}]
                      },
                      {
                        "type": "heading",
                        "attrs": {"level": 2},
                        "content": [{"type": "text", "text": "Section"}]
                      },
                      {
                        "type": "heading",
                        "attrs": {"level": 2},
                        "content": [{"type": "text", "text": "Section"}]
                      }
                    ]
                  }
                  """,
                  List.of(
                      new ExpectedHeading(2, "Section", "section"),
                      new ExpectedHeading(2, "Section", "section-1"),
                      new ExpectedHeading(2, "Section", "section-2")))),
          argumentSet(
              "heading text is extracted after inline normalization",
              new HeadingOutlineCase(
                  """
                  {
                    "type": "doc",
                    "version": 1,
                    "content": [
                      {
                        "type": "heading",
                        "attrs": {"level": 2},
                        "content": [
                          {
                            "type": "text",
                            "text": "Bold Title",
                            "marks": [{"type": "strong"}]
                          }
                        ]
                      }
                    ]
                  }
                  """,
                  List.of(new ExpectedHeading(2, "Bold Title", "bold-title")))),
          argumentSet(
              "explicit anchor macros override generated slug anchors",
              new HeadingOutlineCase(
                  """
                  {
                    "type": "doc",
                    "version": 1,
                    "content": [
                      {
                        "type": "heading",
                        "attrs": {"level": 2},
                        "content": [
                          {
                            "type": "inlineExtension",
                            "attrs": {
                              "extensionType": "com.atlassian.confluence.macro.core",
                              "extensionKey": "anchor",
                              "parameters": {
                                "macroParams": {
                                  "": {
                                    "value": "custom-section"
                                  }
                                }
                              }
                            }
                          },
                          {
                            "type": "text",
                            "text": "Section A"
                          }
                        ]
                      }
                    ]
                  }
                  """,
                  List.of(new ExpectedHeading(2, "Section A", "custom-section")))));

  record HeadingOutlineCase(String adfJson, List<ExpectedHeading> expectedHeadings) {}

  record ExpectedHeading(int level, String text, String anchor) {}

  @ParameterizedTest(name = "{argumentSetName}")
  @FieldSource("heading_outline_documents")
  void collect_builds_heading_outline_from_rendered_heading_text(HeadingOutlineCase input)
      throws Exception {
    var document = AdfJson.parse(input.adfJson()).document();
    var outline = outlineOf(document);

    assertThat(outline.headings())
        .extracting("level", "text", "anchor")
        .containsExactlyElementsOf(
            input.expectedHeadings().stream()
                .map(expected -> tuple(expected.level(), expected.text(), expected.anchor()))
                .toList());
  }

  @Test
  void headings_without_any_toc_macro_are_not_toc_referenced() throws Exception {
    var document = AdfJson.parse(adfWithHeading(2, "Getting Started")).document();
    var outline = outlineOf(document);

    assertThat(tocReferencedFlags(outline)).containsExactly(false);
  }

  @Test
  void a_toc_macro_marks_every_heading_in_its_level_range_as_toc_referenced() throws Exception {
    var document = AdfJson.parse(TOC_WITH_HEADINGS).document();
    var outline = outlineOf(document);

    assertThat(tocReferencedFlags(outline)).containsExactly(true, true);
  }

  @Test
  void a_toc_macro_does_not_reference_headings_outside_its_level_range() throws Exception {
    var document = AdfJson.parse(TOC_LEVEL_1_ONLY).document();
    var outline = outlineOf(document);

    assertThat(tocReferencedFlags(outline)).containsExactly(true, false);
  }

  @Test
  void toc_levels_ignore_the_whitespace_around_them() {
    var padded =
        TOC_LEVEL_1_ONLY.replace(
            "\"maxLevel\": {\"value\": \"1\"}", "\"maxLevel\": {\"value\": \" 1 \"}");
    var outline = outlineOf(AdfJson.parse(padded).requireDocument());

    assertThat(padded).isNotEqualTo(TOC_LEVEL_1_ONLY);
    assertThat(tocReferencedFlags(outline)).containsExactly(true, false);
  }

  @Test
  void outline_lookup_uses_source_occurrence_paths_not_node_identity() {
    var shared = heading(2, "Shared");
    var document = new AdfDocument(1, List.of(shared, paragraph("between"), shared));
    var outline = outlineOf(document);

    assertThat(outline.headingAt("/content/0"))
        .isEqualTo(new OutlineHeading(2, "Shared", "shared"));
    assertThat(outline.headingAt("/content/2"))
        .isEqualTo(new OutlineHeading(2, "Shared", "shared-1"));
    assertThat(outline.headingAt("/content/1")).isNull();
  }

  @Test
  void outline_lookup_uses_source_paths_inside_filtered_containers() {
    var shared = heading(2, "Shared");
    var document =
        new AdfDocument(1, List.of(panel(PanelType.INFO, paragraph("intro"), shared), shared));
    var outline = outlineOf(document);

    assertThat(outline.headingAt("/content/0/content/1"))
        .isEqualTo(new OutlineHeading(2, "Shared", "shared"));
    assertThat(outline.headingAt("/content/1"))
        .isEqualTo(new OutlineHeading(2, "Shared", "shared-1"));
  }

  @Test
  void a_heading_that_renders_blank_has_no_outline_reference() {
    var anchored = AdfJson.parse(headingDocument(" ", ANCHOR_MACRO)).document();
    var bare = AdfJson.parse(headingDocument(" ", HARD_BREAK)).document();

    assertThat(outlineOf(anchored).headingAt("/content/0")).isNull();
    assertThat(outlineOf(bare).headingAt("/content/0")).isNull();
  }

  @Test
  void a_textless_status_heading_is_in_the_outline_with_its_explicit_anchor() {
    var document = AdfJson.parse(headingDocument(ANCHOR_MACRO, "{\"type\":\"status\"}")).document();
    var outline = outlineOf(document);

    assertThat(outline.headings())
        .extracting("text", "anchor")
        .containsExactly(tuple("[status]", "here"));
    assertThat(outline.headingAt("/content/0"))
        .isEqualTo(new OutlineHeading(2, "[status]", "here"));
  }

  @Test
  void slugger_handles_unicode_punctuation_symbol_only_fallback_and_explicit_anchor_collisions() {
    var document =
        new AdfDocument(
            1,
            List.of(
                heading(2, "Café & Résumé!"),
                heading(2, "???"),
                heading(2, "!!!"),
                heading(2, "Overview"),
                AdfJson.parse(headingDocument(ANCHOR_MACRO, "Here"))
                    .document()
                    .content()
                    .getFirst(),
                heading(2, "Here")));
    var outline = outlineOf(document);

    assertThat(outline.headings())
        .extracting("text", "anchor")
        .containsExactly(
            tuple("Café & Résumé!", "café--résumé"),
            tuple("???", "section"),
            tuple("!!!", "section-1"),
            tuple("Overview", "overview"),
            tuple("Here", "here"),
            tuple("Here", "here-1"));
  }

  @Test
  void heading_text_joins_its_inlines_as_they_render() {
    assertThat(headingText("micro", bold("service"), "."))
        .isEqualTo(new OutlineHeading(2, "microservice.", "microservice"));
    assertThat(headingText("Section", ANCHOR_MACRO, " A", HARD_BREAK))
        .isEqualTo(new OutlineHeading(2, "Section A", "here"));
    assertThat(headingText(HARD_BREAK, "One", HARD_BREAK, "Two"))
        .isEqualTo(new OutlineHeading(2, "One Two", "one-two"));
  }

  @Test
  void an_editor_hint_is_not_part_of_the_heading_text() {
    var hint = "{\"type\": \"placeholder\", \"attrs\": {\"text\": \"Add a date\"}}";

    assertThat(headingText("Rele", hint, "ase"))
        .isEqualTo(new OutlineHeading(2, "Release", "release"));
    assertThat(outlineOf(AdfJson.parse(headingDocument(hint)).requireDocument()).headings())
        .isEmpty();
  }

  @Test
  void an_image_in_a_heading_keeps_its_alt_apart_from_the_text() {
    var icon = "{\"type\": \"mediaInline\", \"attrs\": {\"id\": \"a\", \"alt\": \"icon\"}}";

    assertThat(headingText("Our", icon, "Title"))
        .isEqualTo(new OutlineHeading(2, "Our icon Title", "our-icon-title"));
  }

  private static OutlineHeading headingText(String... inlines) {
    return outlineOf(AdfJson.parse(headingDocument(inlines)).requireDocument())
        .headings()
        .getFirst();
  }

  private static String bold(String text) {
    return "{\"type\": \"text\", \"text\": \"%s\", \"marks\": [{\"type\": \"strong\"}]}"
        .formatted(text);
  }

  private static String headingDocument(String... inlines) {
    return """
        {"type": "doc", "version": 1, "content": [
          {"type": "heading", "attrs": {"level": 2}, "content": [%s]}
        ]}
        """
        .formatted(
            Stream.of(inlines)
                .map(AdfHeadingCollectorTests::inlineJson)
                .collect(Collectors.joining(",")));
  }

  private static String inlineJson(String inline) {
    return inline.startsWith("{") ? inline : "{\"type\": \"text\", \"text\": \"" + inline + "\"}";
  }

  private static HeadingOutline outlineOf(AdfDocument document) {
    return AdfDocumentAnalyzer.analyze(
            document,
            UnknownNodePolicy.PLACEHOLDER,
            AttachmentInventory.from(null),
            (card, _) -> card.title(),
            Set.of())
        .outline();
  }

  private static List<Boolean> tocReferencedFlags(HeadingOutline outline) {
    return outline.headings().stream().map(outline::isTocReferenced).toList();
  }

  private static final String HARD_BREAK = "{\"type\": \"hardBreak\"}";

  private static final String ANCHOR_MACRO =
      """
      {
        "type": "inlineExtension",
        "attrs": {
          "extensionType": "com.atlassian.confluence.macro.core",
          "extensionKey": "anchor",
          "parameters": {"macroParams": {"": {"value": "here"}}}
        }
      }""";

  private static final String TOC_WITH_HEADINGS =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "extension",
            "attrs": {
              "extensionType": "com.atlassian.confluence.macro.core",
              "extensionKey": "toc",
              "parameters": {"macroParams": {"minLevel": {"value": "1"}, "maxLevel": {"value": "2"}}}
            }
          },
          {"type": "heading", "attrs": {"level": 1}, "content": [{"type": "text", "text": "Top"}]},
          {"type": "heading", "attrs": {"level": 2}, "content": [{"type": "text", "text": "Sub"}]}
        ]
      }
      """;

  private static final String TOC_LEVEL_1_ONLY =
      """
      {
        "type": "doc",
        "version": 1,
        "content": [
          {
            "type": "extension",
            "attrs": {
              "extensionType": "com.atlassian.confluence.macro.core",
              "extensionKey": "toc",
              "parameters": {"macroParams": {"minLevel": {"value": "1"}, "maxLevel": {"value": "1"}}}
            }
          },
          {"type": "heading", "attrs": {"level": 1}, "content": [{"type": "text", "text": "Top"}]},
          {"type": "heading", "attrs": {"level": 2}, "content": [{"type": "text", "text": "Sub"}]}
        ]
      }
      """;

  private static String adfWithHeading(int level, String text) {
    return """
        {
          "type": "doc",
          "version": 1,
          "content": [
            {
              "type": "heading",
              "attrs": {"level": %d},
              "content": [{"type": "text", "text": "%s"}]
            }
          ]
        }
        """
        .formatted(level, text);
  }
}
