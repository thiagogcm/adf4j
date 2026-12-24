package com.example.core;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.options.AttachmentEntry;
import org.junit.jupiter.api.Test;

class PageEditorTest {

  private static final String PAGE =
      """
      {"type":"doc","version":1,"content":[
        {"type":"paragraph","content":[
          {"type":"text","text":"Plan"},
          {"type":"placeholder","attrs":{"text":"Add a date"}}]},
        {"type":"extension","attrs":{
          "extensionType":"com.atlassian.confluence.macro.core","extensionKey":"attachments"}}]}
      """;

  @Test
  void parses_edits_analyzes_and_writes() {
    assertThat(PageEditor.approve(PAGE)).contains("Plan", "Approved").doesNotContain("Add a date");
    assertThat(PageEditor.files(PAGE, AttachmentEntry.of("file-1"))).containsExactly("file-1");
    assertThat(PageEditor.report("{")).contains("\"ok\":false", "INVALID_JSON");
  }

  @Test
  void sees_only_the_public_packages_of_the_named_module() {
    var library = AdfJson.class.getModule();
    var application = PageEditor.class.getModule();

    assertThat(application.isNamed()).isTrue();
    assertThat(library.getName()).isEqualTo("dev.nthings.adf4j.core");
    assertThat(library.getPackages())
        .filteredOn(name -> library.isExported(name, application))
        .containsExactlyInAnyOrder(
            "dev.nthings.adf4j",
            "dev.nthings.adf4j.ast",
            "dev.nthings.adf4j.metadata",
            "dev.nthings.adf4j.options",
            "dev.nthings.adf4j.result");
  }
}
