package com.example.validation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.validation.AdfValidation;
import org.junit.jupiter.api.Test;

class PageCheckerTest {

  @Test
  void validates_against_the_bundled_schema() {
    assertThat(PageChecker.accept("{\"type\":\"doc\",\"version\":1,\"content\":[]}").content())
        .isEmpty();
    assertThat(
            PageChecker.mistakes(
                "{\"type\":\"doc\",\"version\":1,\"content\":[{\"type\":\"listItem\"}]}"))
        .containsExactly("/content/0/type");
  }

  @Test
  void sees_only_the_public_package_of_the_named_module() {
    var library = AdfValidation.class.getModule();
    var application = PageChecker.class.getModule();

    assertThat(application.isNamed()).isTrue();
    assertThat(library.getName()).isEqualTo("dev.nthings.adf4j.validation");
    assertThat(library.getPackages())
        .filteredOn(name -> library.isExported(name, application))
        .containsExactly("dev.nthings.adf4j.validation");
  }
}
