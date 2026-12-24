package dev.nthings.adf4j.markdown.oracle;

import static dev.nthings.adf4j.markdown.oracle.CommonMarkTestSupport.parsed;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.atom;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.bulletList;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.doc;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.item;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.node;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.orderedList;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.paragraph;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.quote;
import static dev.nthings.adf4j.markdown.testing.AdfSnippets.text;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.markdown.AdfToMarkdown;
import java.util.List;
import java.util.function.Consumer;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ListStructureOracleTests {

  private static final AdfToMarkdown CONVERTER = AdfToMarkdown.create();

  @ParameterizedTest
  @ValueSource(strings = {"document", "panel", "listItem", "blockTask"})
  void adjacent_lists_keep_their_boundaries_and_numbering(String container) {
    String[] content = {orderedList(1, item(p("Alpha"))), p(""), orderedList(10, item(p("Beta")))};
    var blocks =
        switch (container) {
          case "panel" -> new String[] {panel("info", content)};
          case "listItem" -> new String[] {bulletList(item(content))};
          case "blockTask" -> new String[] {taskList(blockTask("TODO", content))};
          default -> content;
        };
    assertHtml(
        doc(blocks),
        html -> {
          var lists = html.select("ol");
          assertThat(lists).hasSize(2);
          assertThat(lists.get(0).select("li").eachText()).containsExactly("Alpha");
          assertThat(lists.get(1).attr("start")).isEqualTo("10");
          assertThat(lists.get(1).select("li").eachText()).containsExactly("Beta");
        });
  }

  @Test
  void html_table_keeps_empty_ordered_items_including_an_entirely_empty_list() {
    var empty = item(p(""));
    assertHtml(
        doc(table("{}", orderedList(3, empty, item(p("Beta")), empty), orderedList(8, empty))),
        html -> {
          var lists = html.select("td > ol");
          assertThat(lists.eachAttr("start")).containsExactly("3", "8");
          assertThat(lists.get(0).select("li"))
              .extracting(Element::text)
              .containsExactly("", "Beta", "");
          assertThat(lists.get(1).select("li")).extracting(Element::text).containsExactly("");
        });
  }

  @Test
  void adjacent_bullets_tasks_and_decisions_remain_separate_lists() {
    assertHtml(
        doc(
            bulletList(item(p("Bullet"))),
            taskList(task("DONE", text("Task"))),
            decisionList(decision(text("Decision")))),
        html -> {
          var lists = html.select("body > ul");
          assertThat(lists).hasSize(3);
          assertThat(lists.eachText())
              .containsExactly("Bullet", "Task", "[decision:DECIDED] Decision");
          assertThat(lists.get(1).select("input[checked]")).hasSize(1);
        });
  }

  @Test
  void sibling_nested_task_lists_remain_separate_under_the_same_parent() {
    assertHtml(
        doc(
            taskList(
                task("DONE", text("Parent")),
                taskList(task("TODO", text("First"))),
                taskList(task("TODO", text("Second"))))),
        html -> {
          assertThat(html.select("body > ul > li > ul").eachText())
              .containsExactly("First", "Second");
          assertThat(html.select("input[type=checkbox]")).hasSize(3);
        });
  }

  @ParameterizedTest
  @ValueSource(strings = {"panel", "blockquote", "expand"})
  void containers_inside_two_list_levels_preserve_tasks_and_decisions(String kind) {
    String[] content = {
      taskList(task("DONE", text("Checked")), task("TODO", text("Open"))),
      p("Decisions"),
      decisionList(decision(text("Choice")))
    };
    var container =
        switch (kind) {
          case "panel" -> panel("info", content);
          case "blockquote" -> node("blockquote", "{}", content);
          default -> node("expand", "{\"title\":\"Details\"}", content);
        };
    var selector =
        switch (kind) {
          case "panel" -> "div.markdown-alert";
          case "blockquote" -> "blockquote";
          default -> "details";
        };
    assertHtml(
        doc(orderedList(10, item(p("Outer"), bulletList(item(p("Inner"), container))))),
        document -> {
          var containers = document.select("body > ol > li > ul > li > " + selector);
          assertThat(containers).hasSize(1);
          assertThat(containers.getFirst().select("ul > li").eachText())
              .containsExactly("Checked", "Open", "[decision:DECIDED] Choice");
          assertThat(containers.select("input[type=checkbox]")).hasSize(2);
          assertThat(containers.select("input[checked]")).hasSize(1);
          assertThat(document.select("pre, code")).isEmpty();
        });
  }

  @Test
  void nested_block_task_keeps_its_child_list_and_continuation_paragraph() {
    assertHtml(
        doc(
            taskList(
                task("DONE", text("Parent")),
                taskList(
                    blockTask(
                        "TODO",
                        p("Block task"),
                        taskList(task("TODO", text("Child"))),
                        p("Detail"),
                        orderedList(10, item(p("Numbered"), p("Numbered detail"))))))),
        document -> {
          assertThat(document.select("body > ul > li > ul > li > ul > li").eachText())
              .containsExactly("Child");
          assertThat(document.select("body > ul > li > ul > li > p").eachText())
              .containsExactly("Block task", "Detail");
          assertThat(document.select("body > ul > li > ul > li > ol[start=10] > li").eachText())
              .containsExactly("Numbered Numbered detail");
          assertThat(document.select("input[type=checkbox]")).hasSize(3);
          assertThat(document.select("input[checked]")).hasSize(1);
          assertThat(document.select("pre, code")).isEmpty();
        });
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 10})
  void block_task_can_start_with_an_ordered_list_above_or_below_one(int start) {
    assertHtml(
        doc(taskList(blockTask("TODO", orderedList(start, item(p("First"), p("Detail")))))),
        document -> {
          assertThat(document.select("body > ul > li > ol").eachAttr("start"))
              .containsExactly(Integer.toString(start));
          assertThat(document.select("body > ul > li > ol > li").eachText())
              .containsExactly("First Detail");
        });
  }

  @ParameterizedTest
  @ValueSource(strings = {"task", "decision", "blockTask"})
  void continuation_text_and_literal_markers_stay_inside_the_item(String kind) {
    var lineBreak = atom("hardBreak", "{}");
    String[] content = {
      text("Before"), lineBreak, lineBreak, text("# After"), lineBreak, text("- literal")
    };
    var list =
        switch (kind) {
          case "task" -> taskList(task("TODO", content));
          case "decision" -> decisionList(decision(content));
          default -> taskList(blockTask("TODO", paragraph(content)));
        };

    assertHtml(
        doc(bulletList(item(p("Outer"), list))),
        document -> {
          var items = document.select("body > ul > li > ul > li");
          assertThat(items).hasSize(1);
          assertThat(items.getFirst().text()).endsWith("Before # After - literal");
          assertThat(document.select("li")).hasSize(2);
          assertThat(document.select("body > p, body > ul > li > p, h1, pre, code")).isEmpty();
        });
  }

  @ParameterizedTest
  @ValueSource(ints = {9, 99})
  void ordered_marker_width_changes_keep_children_under_their_own_items(int start) {
    assertHtml(
        doc(
            orderedList(
                start,
                item(p("First"), bulletList(item(p("First child"), p("First detail")))),
                item(p("Second"), bulletList(item(p("Second child"), p("Second detail")))))),
        document -> {
          var items = document.select("body > ol > li");
          assertThat(items).hasSize(2);
          assertThat(items.get(0).select("ul > li").eachText())
              .containsExactly("First child First detail");
          assertThat(items.get(1).select("ul > li").eachText())
              .containsExactly("Second child Second detail");
          assertThat(document.select("ol").eachAttr("start"))
              .containsExactly(Integer.toString(start));
          assertThat(document.select("pre, code")).isEmpty();
        });
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 1, 10})
  void html_table_lists_keep_their_start_and_nested_checkboxes(int start) {
    var checked = panel("info", taskList(task("DONE", text("Checked"))));
    var lists = orderedList(start, item(p("Outer"), orderedList(start, item(p("Inner"), checked))));

    assertHtml(
        doc(table("{\"colspan\":2}", lists)),
        document -> {
          var orderedLists = document.select("td[colspan=2] ol");
          assertThat(orderedLists).hasSize(2);
          assertThat(orderedLists.eachAttr("start"))
              .containsExactlyElementsOf(start == 1 ? List.of() : List.of("" + start, "" + start));
          assertThat(
                  document.select("td > ol > li > ol > li > div.markdown-alert ul > li").eachText())
              .containsExactly("Checked");
          assertThat(document.select("input[checked]")).hasSize(1);
          assertThat(document.select("pre, code")).isEmpty();
        });
  }

  @ParameterizedTest
  @ValueSource(strings = {"bullet", "ordered", "blockTask"})
  void a_nested_list_opening_with_an_empty_item_stays_a_list(String kind) {
    // An empty item cannot interrupt a paragraph, and a "-" below text underlines a heading.
    var nested =
        kind.equals("ordered")
            ? orderedList(1, item(), item(p("b")))
            : bulletList(item(), item(p("b")));

    assertHtml(
        doc(
            kind.equals("blockTask")
                ? taskList(blockTask("TODO", p("a"), nested))
                : bulletList(item(p("a"), nested))),
        document -> {
          assertThat(document.select("h1, h2")).isEmpty();
          assertThat(document.select("body > ul > li > * > li"))
              .extracting(Element::text)
              .containsExactly("", "b");
        });
  }

  @Test
  void a_nested_list_after_an_html_block_stays_a_list() {
    var expand = node("expand", "{\"title\":\"t\"}", p("body"));

    assertHtml(
        doc(bulletList(item(p("a"), expand, bulletList(item(p("b")))))),
        document ->
            assertThat(document.select("body > ul > li > ul > li").eachText())
                .containsExactly("b"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"{}", "{\"colspan\":2}"})
  void text_with_leading_spaces_keeps_the_blocks_below_it_in_its_item(String cellAttrs) {
    for (var spaces : List.of(" ", "   ", "    ")) {
      var list =
          orderedList(
              1,
              item(p(spaces + "First"), bulletList(item(p("Child"))), p("Detail")),
              item(p("b")));

      for (var adf : List.of(doc(list), doc(table(cellAttrs, list)))) {
        assertHtml(
            adf,
            document -> {
              assertThat(document.select("ol")).hasSize(1);
              assertThat(document.select("ol > li").eachText())
                  .containsExactly("First Child Detail", "b");
              assertThat(document.select("ol > li > ul > li").eachText()).containsExactly("Child");
            });
      }
    }
  }

  private static void assertHtml(String adf, Consumer<Document> assertions) {
    assertions.accept(parsed(CONVERTER.convert(adf).body()));
  }

  private static String p(String value) {
    return paragraph(text(value));
  }

  private static String panel(String type, String... blocks) {
    return node("panel", "{\"panelType\":" + quote(type) + "}", blocks);
  }

  /// A table of one cell.
  private static String table(String cellAttrs, String... blocks) {
    return node("table", "{}", node("tableRow", "{}", node("tableCell", cellAttrs, blocks)));
  }

  private static String taskList(String... items) {
    return node("taskList", "{}", items);
  }

  private static String task(String state, String... inlines) {
    return node("taskItem", "{\"state\":" + quote(state) + "}", inlines);
  }

  private static String blockTask(String state, String... blocks) {
    return node("blockTaskItem", "{\"state\":" + quote(state) + "}", blocks);
  }

  private static String decisionList(String... items) {
    return node("decisionList", "{}", items);
  }

  private static String decision(String... inlines) {
    return node("decisionItem", "{\"state\":\"DECIDED\"}", inlines);
  }
}
