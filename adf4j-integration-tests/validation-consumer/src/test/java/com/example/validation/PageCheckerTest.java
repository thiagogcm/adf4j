package com.example.validation;

import static org.assertj.core.api.Assertions.assertThat;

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
}
