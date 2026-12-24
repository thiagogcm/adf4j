package dev.nthings.adf4j.cli;

import static dev.nthings.adf4j.cli.CliTestSupport.SIMPLE_DOC;
import static dev.nthings.adf4j.cli.CliTestSupport.run;
import static dev.nthings.adf4j.cli.CliTestSupport.runNoInput;
import static dev.nthings.adf4j.cli.CliTestSupport.write;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/// The commands and flags that the documentation shows are those of the CLI.
class DocumentationTest {

  private static final Path ROOT = Path.of("..");
  private static final String PIPE = "cat doc.adf.json | ";
  private static final Pattern SHELL = Pattern.compile("(?ms)^```bash\n(.*?)^```$");
  private static final Pattern ARGUMENT = Pattern.compile("\"([^\"]*)\"|(\\S+)");
  private static final Pattern FLAG = Pattern.compile("(?:-\\w, )?--[\\w-]+");
  // The first cell of a table row, and the start of a line of the help.
  private static final Pattern DOCUMENTED = Pattern.compile("(?m)^\\| `(" + FLAG + ")");
  private static final Pattern PRINTED = Pattern.compile("(?m)^ +(" + FLAG + ")");

  static Stream<String> examples() {
    return Stream.of("README.md", "docs/getting-started.md", "docs/guide.md", "docs/reference.md")
        .flatMap(page -> SHELL.matcher(read(page)).results())
        .flatMap(block -> block.group(1).lines())
        .filter(line -> line.startsWith("adf4j ") || line.startsWith(PIPE));
  }

  @ParameterizedTest
  @MethodSource("examples")
  void examplesSucceed(String line, @TempDir Path dir) {
    var piped = line.startsWith(PIPE);
    var input = write(dir, "doc.adf.json", SIMPLE_DOC);
    var output = dir.resolve("out.md");
    var arguments =
        ARGUMENT
            .matcher(line.substring(piped ? PIPE.length() : 0))
            .results()
            .skip(1)
            .map(match -> match.group(1) == null ? match.group(2) : match.group(1))
            .map(argument -> argument.equals("doc.adf.json") ? input.toString() : argument)
            .map(argument -> argument.equals("out.md") ? output.toString() : argument)
            .toArray(String[]::new);

    var result = run(piped ? SIMPLE_DOC : "", arguments);

    assertThat(result.exitCode()).isZero();
    assertThat(result.err()).isEmpty();
    assertThat(Files.exists(output)).isEqualTo(line.contains("out.md"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"convert", "analyze", "validate"})
  void theReferenceListsEveryFlag(String command) {
    var reference = read("docs/reference.md");
    var documented = flags(DOCUMENTED, between(reference, "Flags shared by", "\n### "));
    documented.addAll(flags(DOCUMENTED, between(reference, "\n### " + command + "\n", "\n### ")));
    if (command.equals("convert")) {
      documented.addAll(flags(DOCUMENTED, between(reference, "\n### Resolver flags\n", "\n### ")));
    }

    assertThat(documented).isEqualTo(flags(PRINTED, runNoInput(command, "--help").out()));
  }

  private static Set<String> flags(Pattern pattern, String text) {
    var flags = new TreeSet<String>();
    pattern.matcher(text).results().forEach(match -> flags.add(match.group(1)));
    return flags;
  }

  private static String between(String text, String start, String end) {
    var from = text.indexOf(start);
    assertThat(from).as(start).isNotNegative();
    return text.substring(from, text.indexOf(end, from + start.length()));
  }

  private static String read(String page) {
    try {
      return Files.readString(ROOT.resolve(page));
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
  }
}
