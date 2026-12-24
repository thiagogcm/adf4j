package com.example.docs;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/// A fenced block of a documentation page.
///
/// @param info what follows the opening fence, such as `java`
/// @param line the line of the page where `text` starts
/// @param imports the imports that the page has shown so far, this example included
record Example(Path page, String info, int line, String text, List<String> imports) {

  private static final Path ROOT = Path.of("../..");
  private static final Pattern FENCED = Pattern.compile("(?ms)^```(\\S[^\n]*)\n(.*?)^```$");
  private static final Pattern IMPORT = Pattern.compile("(?m)^import .*;$");

  /// The examples of README.md and of every page in docs.
  static Stream<Example> all() {
    try (var docs = Files.list(ROOT.resolve("docs"))) {
      var pages = docs.filter(file -> file.toString().endsWith(".md")).sorted().toList();
      return Stream.concat(Stream.of(ROOT.resolve("README.md")), pages.stream())
          .flatMap(page -> of(page).stream());
    } catch (IOException error) {
      throw new UncheckedIOException(error);
    }
  }

  private static List<Example> of(Path page) {
    var examples = new ArrayList<Example>();
    var imports = new LinkedHashSet<String>();
    var content = read(page);
    var fenced = FENCED.matcher(content);
    while (fenced.find()) {
      var text = fenced.group(2);
      IMPORT.matcher(text).results().forEach(match -> imports.add(match.group()));
      var line = 1 + (int) content.substring(0, fenced.start(2)).lines().count();
      examples.add(new Example(page, fenced.group(1), line, text, List.copyOf(imports)));
    }
    return examples;
  }

  private static String read(Path page) {
    try {
      return Files.readString(page);
    } catch (IOException error) {
      throw new UncheckedIOException(error);
    }
  }

  /// The text without its imports, which leave their lines empty.
  String body() {
    return IMPORT.matcher(text).replaceAll("");
  }

  /// Where line `offset` of the text is, such as `docs/guide.md:27`.
  String location(long offset) {
    return ROOT.relativize(page) + ":" + (line + offset);
  }

  @Override
  public String toString() {
    return location(0);
  }
}
