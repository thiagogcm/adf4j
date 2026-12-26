package dev.nthings.adf4j.result;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.AdfAnalysis;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.DocumentContext;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/// What a consumer in another language reads from the JSON of a result.
class ResultJsonTests {

  private static final String PAGE =
      """
      {"type": "doc", "version": 1, "content": [
        {"type": "heading", "attrs": {"level": 2}, "content": [
          {"type": "emoji", "attrs": {"shortName": ":rocket:", "text": "🚀"}},
          {"type": "text", "text": " Release "},
          {"type": "date", "attrs": {"timestamp": "1793491200000"}},
          {"type": "text", "text": " "},
          {"type": "status", "attrs": {"text": "Shipped", "color": "green"}}]},
        {"type": "paragraph", "content": [
          {"type": "mention", "attrs": {"id": "user-1", "text": "@Ana"}},
          {"type": "text", "text": " wrote the "},
          {"type": "text", "text": "plan", "marks": [{"type": "link", "attrs": {
            "href": "https://example.atlassian.net/wiki/spaces/DOCS/pages/123/Plan"}}]},
          {"type": "text", "text": " from the "},
          {"type": "text", "text": "brief", "marks": [{"type": "link", "attrs": {
            "href": "https://example.com/brief"}}]}]},
        {"type": "mediaSingle", "attrs": {"layout": "center"}, "content": [
          {"type": "media", "attrs": {"type": "file", "id": "file-1", "collection": "c"}}]},
        {"type": "extension", "attrs": {
          "extensionType": "com.atlassian.confluence.macro.core", "extensionKey": "viewpdf",
          "parameters": {"macroParams": {"name": {"value": "guide.pdf"}}}}},
        {"type": "extension", "attrs": {
          "extensionType": "com.atlassian.confluence.macro.core", "extensionKey": "children",
          "parameters": {"macroParams": {"page": {"value": "Home"}, "depth": {"value": "2"}}}}},
        {"type": "extension", "attrs": {
          "extensionType": "com.atlassian.confluence.macro.core", "extensionKey": "excerpt-include",
          "parameters": {"macroParams": {"": {"value": "Notices"}, "name": {"value": "intro"}}}}},
        {"type": "bodiedExtension", "attrs": {
          "extensionType": "com.atlassian.confluence.macro.core", "extensionKey": "excerpt",
          "parameters": {"macroParams": {"name": {"value": "summary"}}}},
          "content": [{"type": "paragraph", "content": [{"type": "text", "text": "Shared"}]}]}]}
      """;

  private static JsonNode json(OperationResult result) {
    return JsonMapper.shared().readTree(ResultJson.write(result));
  }

  @Test
  void an_analysis_lists_what_the_page_refers_to() {
    var context =
        DocumentContext.empty()
            .withAttachments(
                List.of(
                    AttachmentEntry.of("file-1")
                        .withTitle("chart.png")
                        .withDownloadUrl("files/chart.png")));

    var json = json(AdfAnalysis.analyze(PAGE, context));

    assertThat(json.path("ok").asBoolean()).isTrue();
    var metadata = json.path("metadata");
    assertThat(metadata.at("/headings/0/level").asInt()).isEqualTo(2);
    assertThat(metadata.at("/headings/0/text").asString())
        .isEqualTo("🚀 Release 2026-11-01 [Shipped]");
    assertThat(metadata.at("/pages/0").asString()).isEqualTo("123");
    assertThat(metadata.at("/links/0").asString()).isEqualTo("https://example.com/brief");
    assertThat(metadata.at("/mentions/0/id").asString()).isEqualTo("user-1");
    assertThat(metadata.at("/attachments/0/title").asString()).isEqualTo("chart.png");
    assertThat(metadata.at("/attachments/0/downloadUrl").asString()).isEqualTo("files/chart.png");
    assertThat(metadata.at("/referencedFileIds/0").asString()).isEqualTo("file-1");
    assertThat(metadata.at("/unlistedAttachments/0").asString()).isEqualTo("guide.pdf");
    assertThat(metadata.at("/pageTrees/0/root").asString()).isEqualTo("Home");
    assertThat(metadata.at("/pageTrees/0/depth").asInt()).isEqualTo(2);
    assertThat(metadata.at("/excerptIncludes/0/page").asString()).isEqualTo("Notices");
    assertThat(metadata.at("/excerptIncludes/0/excerptName").asString()).isEqualTo("intro");
    assertThat(metadata.at("/excerpts/0/name").asString()).isEqualTo("summary");
  }

  @Test
  void a_failure_says_what_is_wrong_and_where() {
    var json = json(AdfAnalysis.analyze("{\"type\": \"page\", \"version\": 1, \"content\": []}"));

    assertThat(json.path("ok").asBoolean(true)).isFalse();
    assertThat(json.path("error").asString()).startsWith("INVALID_ROOT_NODE at /type: ");
    assertThat(json.at("/diagnostics/0/code").asString()).isEqualTo("INVALID_ROOT_NODE");
    assertThat(json.at("/diagnostics/0/path").asString()).isEqualTo("/type");
  }
}
