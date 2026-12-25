package dev.nthings.adf4j.ast;

import static dev.nthings.adf4j.ast.Adf.doc;
import static dev.nthings.adf4j.ast.Adf.rule;
import static dev.nthings.adf4j.ast.Adf.taskItem;
import static dev.nthings.adf4j.ast.Adf.taskList;
import static dev.nthings.adf4j.ast.Adf.text;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.nthings.adf4j.AdfJson;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class TraversalTests {

  private static final AdfDocument DOCUMENT =
      parse(
          """
          {"type": "doc", "version": 1, "content": [
            {"type": "heading", "attrs": {"level": 2}, "content": [
              {"type": "text", "text": "Title", "marks": [{"type": "strong"}]}]},
            {"type": "bulletList", "content": [
              {"type": "listItem", "content": [
                {"type": "paragraph", "content": [
                  {"type": "text", "text": "a"}, {"type": "text", "text": "b"}]}]}]},
            {"type": "future", "content": [{"type": "text", "text": "raw"}]}
          ]}
          """);

  private static AdfDocument parse(String json) {
    return AdfJson.parse(json).requireDocument();
  }

  @Test
  void walk_visits_the_node_and_everything_below_it_in_document_order() {
    assertThat(DOCUMENT.walk().map(AdfNode::type))
        .containsExactly(
            "doc",
            "heading",
            "text",
            "bulletList",
            "listItem",
            "paragraph",
            "text",
            "text",
            "future");
    assertThat(new Text("x", List.of()).walk()).containsExactly(new Text("x", List.of()));
  }

  @Test
  void walk_with_a_type_visits_only_the_nodes_of_that_type() {
    assertThat(DOCUMENT.walk(Text.class)).hasSize(3);
    assertThat(DOCUMENT.walk(AdfInline.class).map(AdfNode::type))
        .containsExactlyElementsOf(DOCUMENT.walk(Text.class).map(AdfNode::type).toList());
    assertThat(DOCUMENT.walk(AdfUnknown.class).map(AdfUnknown::type)).containsExactly("future");
  }

  @ParameterizedTest
  @CsvSource({
    "'', doc",
    "/version, doc",
    "/content, doc",
    "/content/0, heading",
    "/content/0/attrs/level, heading",
    "/content/0/content, heading",
    "/content/0/content/0/marks/0/type, text",
    "/content/1/content/0/content/0/content/1, text",
    "/content/2, future",
    "/content/2/content/0/text, future"
  })
  void node_at_returns_the_node_that_holds_the_location(String pointer, String type) {
    var node = DOCUMENT.nodeAt(pointer);

    assertThat(node).isNotNull();
    assertThat(node.type()).isEqualTo(type);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "/content/3",
        "/content/0/content/1",
        "/content/00",
        "/content/-1",
        "/content/-",
        "/content/",
        "/content/99999999999",
        "/content/0/content/0/content/0"
      })
  void node_at_is_null_where_the_document_has_no_node(String pointer) {
    assertThat(DOCUMENT.nodeAt(pointer)).isNull();
  }

  @Test
  void node_at_rejects_text_that_is_not_a_pointer() {
    assertThatIllegalArgumentException().isThrownBy(() -> DOCUMENT.nodeAt("content/0"));
  }

  @Test
  void rewrite_replaces_nodes_wherever_they_are() {
    var rewritten =
        DOCUMENT.rewrite(
            node -> node instanceof Text text ? new Text(text.text() + "!", text.marks()) : node);

    assertThat(rewritten.walk().filter(Text.class::isInstance).map(Text.class::cast))
        .extracting(Text::text)
        .containsExactly("Title!", "a!", "b!");
    assertThat(rewritten.nodeAt("/content/0/content/0").marks()).hasSize(1);
    assertThat(rewritten.nodeAt("/content/2")).isEqualTo(DOCUMENT.nodeAt("/content/2"));
  }

  @Test
  void rewrite_offers_a_parent_after_its_children_so_that_it_can_go_too() {
    var rewritten =
        DOCUMENT.rewrite(
            node ->
                node instanceof Text
                        || (node instanceof AdfBlock
                            && !(node instanceof AdfUnknown)
                            && node.content().isEmpty())
                    ? null
                    : node);

    assertThat(rewritten.content()).extracting(AdfNode::type).containsExactly("future");
  }

  @Test
  void rewrite_without_a_change_returns_an_equal_document() {
    var unfinished =
        parse(
            """
            {"type": "doc", "version": 3, "content": [
              {"type": "taskList", "content": [{"type": "taskItem"}]}]}
            """);

    assertThat(unfinished.rewrite(Function.identity())).isEqualTo(unfinished);
  }

  @Test
  void rewrite_keeps_every_kind_of_container() {
    var everyContainer =
        Stream.of(
                "blockTaskItem",
                "blockquote",
                "bodiedExtension",
                "bodiedSyncBlock",
                "bulletList",
                "decisionList",
                "expand",
                "extensionFrame",
                "layoutColumn",
                "layoutSection",
                "listItem",
                "mediaGroup",
                "mediaSingle",
                "multiBodiedExtension",
                "nestedExpand",
                "orderedList",
                "panel",
                "table",
                "tableRow",
                "tableCell",
                "tableHeader",
                "taskList")
            .map(type -> container(type, "{\"type\":\"rule\"},{\"type\":\"future\"}"))
            .toList();
    var everyTextBlock =
        Stream.of("caption", "codeBlock", "decisionItem", "heading", "paragraph", "taskItem")
            .map(type -> container(type, "{\"type\":\"hardBreak\"},{\"type\":\"future\"}"))
            .toList();
    var document = document(everyContainer, everyTextBlock);

    var rewritten = document.rewrite(node -> node instanceof AdfUnknown ? null : node);

    assertThat(AdfJson.write(rewritten))
        .isEqualTo(AdfJson.write(document).replace(",{\"type\":\"future\"}", ""));
  }

  private static String container(String type, String content) {
    return "{\"type\":\"%s\",\"attrs\":{\"localId\":\"%s\"},\"content\":[%s],\"marks\":[{\"type\":\"m\"}]}"
        .formatted(type, type, content);
  }

  @SafeVarargs
  private static AdfDocument document(List<String>... blocks) {
    return parse(
        "{\"type\":\"doc\",\"version\":1,\"content\":["
            + String.join(",", Stream.of(blocks).flatMap(List::stream).toList())
            + "]}");
  }

  @Test
  void rewrite_rejects_a_node_that_its_parent_cannot_hold() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> DOCUMENT.rewrite(node -> node instanceof Text ? rule() : node))
        .withMessage("heading holds inlines, so it cannot hold rule");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> DOCUMENT.rewrite(node -> node instanceof ListItem ? text("x") : node))
        .withMessage("bulletList holds blocks, so it cannot hold text");
  }

  @Test
  void rewrite_fills_in_the_local_ids_of_the_blocks_it_changes() {
    var before =
        parse(
            """
            {"type": "doc", "version": 1, "content": [
              {"type": "taskList", "content": [{"type": "taskItem"}]},
              {"type": "paragraph", "content": [{"type": "text", "text": "Ship"}]}]}
            """);

    var after =
        before.rewrite(
            node -> node instanceof Paragraph ? taskList(taskItem(TaskState.TODO, "Ship")) : node);

    assertThat(after.content().getFirst()).isEqualTo(before.content().getFirst());
    assertThat(after.content().getLast())
        .isEqualTo(doc(taskList(taskItem(TaskState.TODO, "Ship"))).content().getFirst());
  }
}
