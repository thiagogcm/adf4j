package com.example.markdown;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.markdown.AdfToMarkdown;
import org.junit.jupiter.api.Test;

class PageExporterTest {

  /// The merged cell needs the HTML fallback, which loads CommonMark and jsoup.
  private static final String PAGE =
      """
      {"type":"doc","version":1,"content":[
        {"type":"extension","attrs":{"extensionType":"com.example","extensionKey":"badge"}},
        {"type":"table","content":[{"type":"tableRow","content":[
          {"type":"tableCell","attrs":{"colspan":2},"content":[
            {"type":"paragraph","content":[
              {"type":"text","text":"Done","marks":[{"type":"strong"}]}]}]}]}]}]}
      """;

  @Test
  void converts_with_a_configuration_and_a_callback() {
    var result = new PageExporter("{\"context\":{\"title\":\"Report\"}}").export(PAGE);

    assertThat(result.requireSuccess().body())
        .startsWith("# Report\n\n**\\[new\\]**\n\n<table>")
        .contains("colspan=\"2\"", "<strong>Done</strong>");
  }

  @Test
  void sees_only_the_public_package_of_the_named_module() {
    var library = AdfToMarkdown.class.getModule();
    var application = PageExporter.class.getModule();

    assertThat(application.isNamed()).isTrue();
    assertThat(library.getName()).isEqualTo("dev.nthings.adf4j.markdown");
    assertThat(library.getPackages())
        .filteredOn(name -> library.isExported(name, application))
        .containsExactly("dev.nthings.adf4j.markdown");
  }
}
