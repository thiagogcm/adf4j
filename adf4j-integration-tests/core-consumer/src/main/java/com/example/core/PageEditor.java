package com.example.core;

import static dev.nthings.adf4j.ast.Adf.paragraph;

import dev.nthings.adf4j.AdfAnalysis;
import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.ast.Placeholder;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.result.ResultJson;
import java.util.List;

/// Edits a page and lists what it refers to.
final class PageEditor {

  private PageEditor() {}

  static String approve(String page) {
    var document = AdfJson.parse(page).requireDocument();
    return AdfJson.write(
        document
            .rewrite(node -> node instanceof Placeholder ? null : node)
            .append(paragraph("Approved")));
  }

  static List<String> files(String page, AttachmentEntry... attachments) {
    var context = DocumentContext.empty().withAttachments(List.of(attachments));
    return AdfAnalysis.analyze(page, context).requireSuccess().metadata().referencedFileIds();
  }

  static String report(String page) {
    return ResultJson.write(AdfAnalysis.analyze(page), false);
  }
}
