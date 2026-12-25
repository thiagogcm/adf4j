package dev.nthings.adf4j.cli;

import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.ResultJson;
import java.util.List;
import org.aesh.command.CommandDefinition;
import org.aesh.command.option.Mixin;
import org.aesh.command.option.Option;

/// `adf4j convert` renders ADF JSON to Markdown. `-f body` (default) prints the rendered body;
/// `-f json` prints the full JSON result. Invalid content exits 3 and still writes stdout. A
/// `--fail-on-*` gate exits 4.
@CommandDefinition(
    name = "convert",
    description = "Convert ADF JSON to Markdown",
    generateHelp = true)
public class ConvertCommand extends Adf4jSubcommand {

  @Option(
      shortName = 'f',
      name = "format",
      description = "body (default) prints the rendered output; json prints the full result",
      allowedValues = {"body", "json"})
  String format = "body";

  @Option(
      name = "fail-on-warning",
      hasValue = false,
      description = "Exit 4 when conversion has warnings")
  boolean failOnWarning;

  @Option(
      name = "fail-on-changes",
      hasValue = false,
      description = "Exit 4 when conversion changes content, structure, or styling")
  boolean failOnChanges;

  @Option(
      name = "fail-on-unresolved",
      hasValue = false,
      description = "Exit 4 when output has unresolved dependencies, and list each on stderr")
  boolean failOnUnresolved;

  @Mixin RenderingOptions rendering = new RenderingOptions();
  @Mixin ResolverOptions resolvers = new ResolverOptions();
  @Mixin AttachmentOptions attachments = new AttachmentOptions();

  @Override
  int run() {
    var config = CliConfig.read(rendering.config);
    rendering.applyTo(config);
    resolvers.applyTo(config);
    attachments.applyTo(config);
    var options = config.options();
    if (!quiet) {
      config.warnVerbatim();
    }

    var result = options.toBuilder().build().convert(parseInput(), options.context());
    var content = format.equals("json") ? ResultJson.write(result, !compact) + "\n" : result.body();
    CliIo.writeOutput(output, content);
    printDiagnostics(result, failOnUnresolved);

    if (!result.isSuccess()) {
      return ExitCodes.CONTENT_FAILURE;
    }
    if ((failOnWarning && result.hasWarnings())
        || (failOnChanges && changesOutput(result.diagnostics()))
        || (failOnUnresolved && !result.unresolved().isEmpty())) {
      return ExitCodes.QUALITY_GATE;
    }
    return ExitCodes.OK;
  }

  private static boolean changesOutput(List<Diagnostic> diagnostics) {
    return diagnostics.stream().anyMatch(d -> d.impact() != Diagnostic.Impact.NONE);
  }
}
