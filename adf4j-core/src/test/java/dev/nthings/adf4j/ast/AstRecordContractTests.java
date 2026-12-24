package dev.nthings.adf4j.ast;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.entry;

import dev.nthings.adf4j.AdfJson;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AstRecordContractTests {

  @Test
  void container_defensively_copies_content_and_marks() {
    var content = new ArrayList<AdfBlock>();
    content.add(new Paragraph(Attributes.empty(), List.of(new Text("kept", List.of())), List.of()));
    var marks = new ArrayList<AdfMark>();
    marks.add(new Strong(Attributes.empty()));

    var node = new BodiedSyncBlock(Attributes.empty(), content, marks);
    content.clear();
    marks.clear();

    assertThat(node.content()).hasSize(1);
    assertThat(node.marks()).hasSize(1);
    assertThatExceptionOfType(UnsupportedOperationException.class)
        .isThrownBy(() -> node.content().clear());
  }

  @Test
  void card_accessors_are_null_for_empty_attrs() {
    List<AdfCard> cards =
        List.of(
            new InlineCard(Attributes.empty(), List.of()),
            new BlockCard(Attributes.empty(), List.of()),
            new EmbedCard(Attributes.empty(), List.of()));

    assertThat(cards)
        .allSatisfy(
            card -> {
              assertThat(card.url()).isNull();
              assertThat(card.datasourceId()).isNull();
              assertThat(card.localId()).isNull();
              assertThat(card.title()).isNull();
            });
  }

  @Test
  void card_accessors_read_attrs_with_the_data_url_fallback() {
    var data = Map.of("url", "https://example.com/data", "name", "Title");

    var fallback = new InlineCard(new Attributes(Map.of("url", " ", "data", data)), List.of());
    var direct =
        new BlockCard(
            new Attributes(
                Map.of(
                    "url",
                    "https://example.com/own",
                    "data",
                    data,
                    "localId",
                    "local",
                    "datasource",
                    Map.of("id", "source"))),
            List.of());

    assertThat(fallback.url()).isEqualTo("https://example.com/data");
    assertThat(fallback.title()).isEqualTo("Title");
    assertThat(direct.url()).isEqualTo("https://example.com/own");
    assertThat(direct.localId()).isEqualTo("local");
    assertThat(direct.datasourceId()).isEqualTo("source");
  }

  @Test
  void a_block_card_among_inlines_keeps_its_type() {
    var document =
        AdfJson.parse(
                """
                {"type": "doc", "version": 1, "content": [{"type": "paragraph", "content": [
                  {"type": "embedCard", "attrs": {"url": "https://e.example"}},
                  {"type": "blockCard", "attrs": {"url": "https://b.example"}}]}]}
                """)
            .requireDocument();

    assertThat(document.content().getFirst().content())
        .hasExactlyElementsOfTypes(EmbedCard.class, BlockCard.class);
  }

  @Test
  void inline_accessors_read_attrs() {
    var attrs =
        new Attributes(
            Map.of(
                "id", "id-1",
                "text", " label ",
                "userType", "DEFAULT",
                "accessLevel", "CONTAINER",
                "shortName", ":grinning:",
                "style", "bold",
                "timestamp", "1700000000000"));

    var mention = new Mention(attrs, List.of());
    assertThat(mention.id()).isEqualTo("id-1");
    assertThat(mention.text()).isEqualTo("label");
    assertThat(mention.userType()).isEqualTo("DEFAULT");
    assertThat(mention.accessLevel()).isEqualTo("CONTAINER");

    var emoji = new Emoji(attrs, List.of());
    assertThat(emoji.id()).isEqualTo("id-1");
    assertThat(emoji.text()).isEqualTo(" label ");
    assertThat(emoji.shortName()).isEqualTo(":grinning:");

    assertThat(new Status(attrs, List.of()).style()).isEqualTo("bold");
    assertThat(new Date(attrs, List.of()).timestamp()).isEqualTo("1700000000000");
  }

  @Test
  void macro_params_flatten_scalars_and_value_envelopes_and_drop_the_rest() {
    var macroParams = new LinkedHashMap<String, Object>();
    macroParams.put("z", "ok");
    macroParams.put("wrapped", Map.of("value", 7));
    macroParams.put("objectNoValue", Map.of("nested", "x"));
    macroParams.put("objectNonScalar", Map.of("value", Map.of("deep", "x")));
    macroParams.put("a", true);
    var attrs = new Attributes(Map.of("parameters", Map.of("macroParams", macroParams)));

    List<AdfExtension> extensions =
        List.of(new Extension(attrs, List.of()), new BodiedExtension(attrs, List.of(), List.of()));

    assertThat(extensions)
        .allSatisfy(
            extension ->
                assertThat(extension.macroParams().values())
                    .containsExactly(entry("z", "ok"), entry("wrapped", "7"), entry("a", "true")));
  }

  @Test
  void media_accessors_read_attrs_on_both_media_nodes() {
    var attrs =
        new Attributes(
            Map.ofEntries(
                Map.entry("type", "file"),
                Map.entry("id", "file-1"),
                Map.entry("localId", "local-1"),
                Map.entry("url", "https://example.com/a.png"),
                Map.entry("collection", "contentId-1"),
                Map.entry("alt", "Alt"),
                Map.entry("width", 800),
                Map.entry("height", "400"),
                Map.entry("mediaType", "image"),
                Map.entry("__fileMimeType", "image/png"),
                Map.entry("__fileName", "a.png"),
                Map.entry("name", "Name")));

    List<AdfMedia> nodes = List.of(new Media(attrs, List.of()), new MediaInline(attrs, List.of()));

    assertThat(nodes)
        .allSatisfy(
            media -> {
              assertThat(media.sourceType()).isEqualTo("file");
              assertThat(media.id()).isEqualTo("file-1");
              assertThat(media.localId()).isEqualTo("local-1");
              assertThat(media.url()).isEqualTo("https://example.com/a.png");
              assertThat(media.collection()).isEqualTo("contentId-1");
              assertThat(media.alt()).isEqualTo("Alt");
              assertThat(media.width()).isEqualTo("800");
              assertThat(media.height()).isEqualTo("400");
              assertThat(media.mediaType()).isEqualTo("image");
              assertThat(media.fileMimeType()).isEqualTo("image/png");
              assertThat(media.fileName()).isEqualTo("a.png");
              assertThat(media.name()).isEqualTo("Name");
            });
    assertThat(nodes).extracting(AdfNode::type).containsExactly("media", "mediaInline");
  }

  @Test
  void media_accessors_are_null_for_empty_attrs() {
    var media = new Media(Attributes.empty(), List.of());

    assertThat(media.sourceType()).isNull();
    assertThat(media.id()).isNull();
    assertThat(media.fileName()).isNull();
  }

  @Test
  void accessors_read_attrs_leniently_without_changing_them() {
    var attrs = new Attributes(Map.of("level", "9", "colspan", 0));

    var heading = new Heading(attrs, List.of(), List.of());
    var cell = new TableCell(false, attrs, List.of(), List.of());

    assertThat(heading.level()).isEqualTo(9);
    assertThat(cell.colspan()).isEqualTo(1);
    assertThat(heading.attrs()).isSameAs(attrs);
  }

  @Test
  void closed_attributes_read_as_the_constants_that_build_them() {
    assertThat(Adf.panel(PanelType.TIP, "x").panelType()).isEqualTo(PanelType.TIP);
    assertThat(Adf.taskItem(TaskState.DONE, "x").state()).isEqualTo(TaskState.DONE);
    assertThat(Adf.blockTaskItem(TaskState.TODO, Adf.paragraph("x")).state())
        .isEqualTo(TaskState.TODO);
    assertThat(Adf.status("x", StatusColor.GREEN).color()).isEqualTo(StatusColor.GREEN);
    assertThat(Adf.mediaSingle(Adf.media("f", "c")).layout()).isEqualTo(MediaLayout.CENTER);
    assertThat(Adf.embedCard("https://e.example", MediaLayout.FULL_WIDTH).layout())
        .isEqualTo(MediaLayout.FULL_WIDTH);
    assertThat(
            Adf.table(Adf.tableRow(Adf.tableCell("x"))).withLayout(TableLayout.ALIGN_END).layout())
        .isEqualTo(TableLayout.ALIGN_END);
    assertThat(Adf.alignment(TextAlign.END).align()).isEqualTo(TextAlign.END);
  }

  @Test
  void closed_attributes_ignore_case_and_leave_other_values_in_attrs() {
    var upper = new Panel(new Attributes(Map.of("panelType", "Warning")), List.of(), List.of());
    var other = new Panel(new Attributes(Map.of("panelType", "sparkle")), List.of(), List.of());
    var unset = new Panel(Attributes.empty(), List.of(), List.of());

    assertThat(upper.panelType()).isEqualTo(PanelType.WARNING);
    assertThat(other.panelType()).isNull();
    assertThat(other.attrs().text("panelType")).isEqualTo("sparkle");
    assertThat(unset.panelType()).isNull();
  }

  @Test
  void enum_values_are_the_spelling_in_adf_json() {
    assertThat(MediaLayout.WRAP_LEFT.value()).isEqualTo("wrap-left");
    assertThat(TaskState.DONE.value()).isEqualTo("DONE");
    assertThat(TableLayout.values())
        .extracting(TableLayout::value)
        .containsExactly("default", "wide", "full-width", "center", "align-end", "align-start");
  }

  @Test
  void filtered_accessors_hide_off_schema_children_that_content_keeps() {
    var stray = UnknownBlock.of("{\"type\":\"mystery\"}");
    var item = new ListItem(Attributes.empty(), List.of(), List.of());

    var list = new BulletList(Attributes.empty(), List.of(stray, item), List.of());

    assertThat(list.content()).containsExactly(stray, item);
    assertThat(list.items()).containsExactly(item);
  }
}
