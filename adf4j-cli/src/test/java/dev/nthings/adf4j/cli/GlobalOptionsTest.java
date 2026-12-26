package dev.nthings.adf4j.cli;

import static dev.nthings.adf4j.cli.CliTestSupport.SIMPLE_DOC;
import static dev.nthings.adf4j.cli.CliTestSupport.convert;
import static dev.nthings.adf4j.cli.CliTestSupport.run;
import static dev.nthings.adf4j.cli.CliTestSupport.runNoInput;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class GlobalOptionsTest {

  @ParameterizedTest
  @CsvSource({
    "convert,write",
    "convert,flush",
    "analyze,write",
    "analyze,flush",
    "validate,write",
    "validate,flush"
  })
  void stdout_failures_are_io_errors(String command, String failure) {
    var output =
        new OutputStream() {
          @Override
          public void write(int value) throws IOException {
            if (failure.equals("write")) {
              throw new IOException("broken output");
            }
          }

          @Override
          public void flush() throws IOException {
            if (failure.equals("flush")) {
              throw new IOException("broken flush");
            }
          }
        };
    var result = run(SIMPLE_DOC, output, command);
    assertThat(result.exitCode()).isEqualTo(ExitCodes.IO);
    assertThat(result.err()).contains("failed to write stdout").doesNotContain("internal error");
  }

  @ParameterizedTest
  @ValueSource(strings = {"--version", "-V"})
  void versionFlagsPrintTheVersion(String flag) {
    assertThat(runNoInput(flag).out()).matches("adf4j \\d+\\.\\d+\\.\\d+\\S*\n");
  }

  @Test
  void lowercaseVIsVerboseNotVersion() {
    // -v is verbose; -V is the version (flags are case-sensitive).
    var result = convert(SIMPLE_DOC, "-v");
    assertThat(result.out()).isEqualTo("# Hello\n\nWorld");
  }

  @Test
  void verboseAddsStackTraceOnError() {
    var withoutVerbose = convert(SIMPLE_DOC, "--media-map", "/no/such/file.json");
    var withVerbose = convert(SIMPLE_DOC, "-v", "--media-map", "/no/such/file.json");
    assertThat(withoutVerbose.err()).doesNotContain("\tat ");
    assertThat(withVerbose.err()).contains("\tat ");
  }

  @ParameterizedTest
  @ValueSource(strings = {"convert", "analyze", "validate"})
  void invalidInputIsSilentUnderQuiet(String command) {
    var result = run("{ not json", command, "-q");
    assertThat(result.exitCode()).isEqualTo(ExitCodes.CONTENT_FAILURE);
    assertThat(result.err()).isEmpty();
  }

  @Test
  void mistakesInTheOptionsAreReportedBeforeTheInputIsRead() {
    var result = convert("{ not json", "--media-url", "{bogus}");
    assertThat(result.exitCode()).isEqualTo(ExitCodes.USAGE);
    assertThat(result.out()).isEmpty();
  }

  @Test
  void noArgsPrintsGlobalHelp() {
    var result = runNoInput();
    assertThat(result.exitCode()).isZero();
    assertThat(result.out()).contains("convert").contains("analyze").contains("validate");
  }

  @Test
  void helpLongAndShortPrintGlobalUsage() {
    assertThat(runNoInput("--help").out()).contains("adf4j").contains("convert");
    assertThat(runNoInput("-h").out()).contains("convert");
  }

  @Test
  void perCommandHelp() {
    assertThat(runNoInput("convert", "--help").out()).contains("convert").contains("--format");
    assertThat(runNoInput("analyze", "--help").out()).contains("analyze").contains("--select");
    assertThat(runNoInput("validate", "--help").out())
        .contains("validate")
        .contains("--fail-on-warning");
  }

  @Test
  void unknownCommandIsAUsageError() {
    var result = run(SIMPLE_DOC, "frobnicate");
    assertThat(result.exitCode()).isEqualTo(ExitCodes.USAGE);
    assertThat(result.err()).contains("frobnicate");
    assertThat(result.out()).isEmpty();
  }

  @Test
  void unknownOptionIsAUsageError() {
    var result = convert(SIMPLE_DOC, "--bogus");
    assertThat(result.exitCode()).isEqualTo(ExitCodes.USAGE);
    assertThat(result.err()).contains("--bogus");
    assertThat(result.out()).isEmpty();
  }

  @Test
  void doubleDashEndsOptionParsingWithinACommand() {
    // After `--`, -weird.json is the input path, not a flag.
    var result = convert(SIMPLE_DOC, "--", "-weird.json");
    assertThat(result.exitCode()).isEqualTo(ExitCodes.IO);
    assertThat(result.err()).contains("input file not found: -weird.json");
  }

  @Test
  void blankOutputPathIsAUsageError() {
    var result = convert(SIMPLE_DOC, "--output=");
    assertThat(result.exitCode()).isEqualTo(ExitCodes.USAGE);
    assertThat(result.err()).contains("--output path must not be empty");
  }
}
