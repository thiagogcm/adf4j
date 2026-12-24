package com.example.docs;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.ConversionOptions;
import dev.nthings.adf4j.validation.AdfValidation;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/// An example uses the imports that its page has shown so far, and the names in
/// {@link ExampleContext}.
class DocumentationTest {

  private static final String CLASS_PATH = System.getProperty("java.class.path");

  @TempDir Path classes;

  static Stream<Example> statements() {
    return examples("java").filter(example -> !example.text().startsWith("requires "));
  }

  static Stream<Example> requirements() {
    return examples("java").filter(example -> example.text().startsWith("requires "));
  }

  static Stream<Example> mistakes() {
    return examples("java does-not-compile");
  }

  static Stream<Example> json() {
    return examples("json");
  }

  private static Stream<Example> examples(String info) {
    return Example.all().filter(example -> example.info().equals(info));
  }

  @ParameterizedTest
  @MethodSource("statements")
  void java_examples_compile_and_run(Example example) throws Exception {
    assertThat(compile(example, example.body())).isEmpty();

    var urls = new URL[] {classes.toUri().toURL()};
    try (var loader = new URLClassLoader(urls, getClass().getClassLoader())) {
      var compiled = loader.loadClass("Compiled").getConstructor().newInstance();
      ((ExampleContext) compiled).run();
    }
  }

  @ParameterizedTest
  @MethodSource("requirements")
  void module_names_resolve(Example example) {
    var source = "module app {\n" + example.text() + "}";

    assertThat(compile(example, "module-info", source, "--module-path", CLASS_PATH)).isEmpty();
  }

  @ParameterizedTest
  @MethodSource("mistakes")
  void mistakes_do_not_compile(Example example) {
    assertThat(example.text().lines())
        .allSatisfy(
            line ->
                assertThat(compile(example, line))
                    .isNotEmpty()
                    .noneMatch(error -> error.contains("cannot find symbol")));
  }

  @ParameterizedTest
  @MethodSource("json")
  void json_examples_are_valid(Example example) {
    if (example.text().contains("\"type\": \"doc\"")) {
      AdfValidation.requireValid(example.text());
    } else {
      ConversionOptions.fromJson(example.text());
    }
  }

  @Test
  void getting_started_shows_the_output_of_its_input() {
    var input = gettingStarted("json");
    var output = gettingStarted("markdown");

    assertThat(AdfToMarkdown.create().convert(input).requireSuccess().body() + "\n")
        .isEqualTo(output);
  }

  private static String gettingStarted(String info) {
    return examples(info)
        .filter(example -> example.page().endsWith("getting-started.md"))
        .map(Example::text)
        .findFirst()
        .orElseThrow();
  }

  /// Compiles `body` as a method, which starts on the second line of the source.
  private List<String> compile(Example example, String body) {
    var source =
        String.join(" ", example.imports())
            + " public class Compiled extends com.example.docs.ExampleContext {"
            + " public void run() throws Exception {\n"
            + body
            + "\n}}";
    return compile(example, "Compiled", source, "-Werror", "-Xlint:deprecation,removal,unchecked");
  }

  /// Returns the errors, each with its place on the page.
  private List<String> compile(Example example, String name, String source, String... options) {
    var file =
        new SimpleJavaFileObject(
            URI.create("memory:///" + name + ".java"), JavaFileObject.Kind.SOURCE) {
          @Override
          public CharSequence getCharContent(boolean ignoreEncodingErrors) {
            return source;
          }
        };
    var arguments =
        Stream.concat(
            Stream.of("-proc:none", "-d", classes.toString(), "-classpath", CLASS_PATH),
            Stream.of(options));
    var diagnostics = new DiagnosticCollector<JavaFileObject>();
    ToolProvider.getSystemJavaCompiler()
        .getTask(null, null, diagnostics, arguments.toList(), null, List.of(file))
        .call();
    return diagnostics.getDiagnostics().stream()
        .map(
            error ->
                example.location(error.getLineNumber() - 2)
                    + ": "
                    + error.getMessage(Locale.ENGLISH))
        .toList();
  }
}
