package com.example.validation;

import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.validation.AdfValidation;
import java.util.List;

/// Checks a page before it is submitted.
final class PageChecker {

  private PageChecker() {}

  static AdfDocument accept(String page) {
    return AdfValidation.requireValid(page);
  }

  static List<String> mistakes(String page) {
    return AdfValidation.validate(page).diagnostics().stream().map(Diagnostic::path).toList();
  }
}
