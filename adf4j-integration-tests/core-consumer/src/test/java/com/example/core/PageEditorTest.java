package com.example.core;

import static org.assertj.core.api.Assertions.assertThat;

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
}
