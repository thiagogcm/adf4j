package dev.nthings.adf4j.cli;

import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.OperationResult;
import dev.nthings.adf4j.result.ParseResult;
import java.nio.file.Path;
import org.aesh.command.Command;
import org.aesh.command.CommandResult;
import org.aesh.command.invocation.CommandInvocation;
import org.aesh.command.option.Argument;
import org.aesh.command.option.Option;
import org.jspecify.annotations.Nullable;

/// Base of every subcommand: shared options, the input argument, and the exit-code contract.
/// A {@link CliException} prints `error:` on stderr. Any other exception is a bug and prints
/// `internal error:`. Stdout carries the deliverable. The aesh annotation processor finds these
/// fields by walking superclasses.
abstract class Adf4jSubcommand implements Command<CommandInvocation> {

  @Option(
      shortName = 'o',
      name = "output",
      description = "Write to FILE (atomically) instead of stdout")
  @Nullable String output;

  @Option(name = "compact", hasValue = false, description = "Single-line JSON instead of pretty")
  boolean compact;

  @Option(
      shortName = 'q',
      name = "quiet",
      hasValue = false,
      description = "Suppress stderr diagnostics and warnings")
  boolean quiet;

  @Option(
      shortName = 'v',
      name = "verbose",
      hasValue = false,
      description = "Show stack traces on error")
  boolean verbose;

  @Argument(description = "ADF JSON input file; stdin when omitted or '-'")
  @Nullable String file;

  /// The command body; returns an {@link ExitCodes exit code} or throws {@link CliException}.
  abstract int run();

  @Override
  public final CommandResult execute(CommandInvocation invocation) {
    try {
      return CommandResult.valueOf(run());
    } catch (CliException exception) {
      System.err.println("error: " + exception.getMessage());
      if (verbose && exception.getCause() != null) {
        exception.getCause().printStackTrace(System.err);
      }
      return CommandResult.valueOf(exception.exitCode());
    } catch (RuntimeException exception) {
      System.err.println("internal error: " + exception);
      if (verbose) {
        exception.printStackTrace(System.err);
      }
      return CommandResult.valueOf(ExitCodes.INTERNAL);
    }
  }

  /// Parses the input. Invalid content stays in the result; the command writes stdout, then exits
  /// {@link ExitCodes#CONTENT_FAILURE}.
  ParseResult parseInput() {
    return AdfJson.parse(readInput());
  }

  String readInput() {
    var path = file == null || file.equals("-") ? null : Path.of(file);
    return CliIo.read(path, "input file");
  }

  /// Prints one line per cause on stderr, unless `--quiet`: its first occurrence and the count.
  void printDiagnostics(OperationResult result) {
    if (quiet) {
      return;
    }
    for (var occurrences : result.diagnosticsByCode().values()) {
      var first = describe(occurrences.getFirst());
      var count = occurrences.size();
      System.err.println(count == 1 ? first : first + " (first of " + count + ")");
    }
  }

  static String describe(Diagnostic diagnostic) {
    var place = diagnostic.path().isEmpty() ? "" : " at " + diagnostic.path();
    return "[%s] %s%s: %s"
        .formatted(diagnostic.severity(), diagnostic.code(), place, diagnostic.message());
  }
}
