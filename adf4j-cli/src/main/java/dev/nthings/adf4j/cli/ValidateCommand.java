package dev.nthings.adf4j.cli;

import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.result.OperationResult;
import dev.nthings.adf4j.result.ResultJson;
import dev.nthings.adf4j.validation.AdfValidation;
import org.aesh.command.CommandDefinition;
import org.aesh.command.option.Option;

/// `adf4j validate` checks ADF JSON against the bundled schema and reports diagnostics. Exit codes:
/// 0 valid; 3 invalid; 4 when `--fail-on-warning` trips.
@CommandDefinition(
    name = "validate",
    description = "Validate ADF JSON against the bundled schema",
    generateHelp = true)
public class ValidateCommand extends Adf4jSubcommand {

  @Option(
      shortName = 'f',
      name = "format",
      description = "text (default) or structured JSON",
      allowedValues = {"text", "json"})
  String format = "text";

  @Option(
      name = "fail-on-warning",
      hasValue = false,
      description = "Exit 4 when --parse-only finds a WARNING. Schema violations always exit 3")
  boolean failOnWarning;

  @Option(
      name = "parse-only",
      hasValue = false,
      description = "Check parseability without schema validation")
  boolean parseOnly;

  @Override
  int run() {
    var input = readInput();
    OperationResult result = parseOnly ? AdfJson.parse(input) : AdfValidation.validate(input);

    String output;
    if (format.equals("json")) {
      output = ResultJson.write(result, !common.compact) + "\n";
    } else {
      output = validateText(result);
    }
    CliIo.writeOutput(common.output, output);

    if (!result.isSuccess()) {
      return ExitCodes.CONTENT_FAILURE;
    }
    if (failOnWarning && result.hasWarnings()) {
      return ExitCodes.QUALITY_GATE;
    }
    return ExitCodes.OK;
  }

  private String validateText(OperationResult result) {
    var sb = new StringBuilder();
    sb.append("valid: ").append(result.isSuccess()).append('\n');
    if (result.diagnostics().isEmpty()) {
      sb.append("diagnostics: none\n");
      return sb.toString();
    }
    sb.append("diagnostics:\n");
    for (var diagnostic : result.diagnostics()) {
      sb.append("  ").append(describe(diagnostic)).append('\n');
    }
    return sb.toString();
  }
}
