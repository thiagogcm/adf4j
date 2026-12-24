package dev.nthings.adf4j.json;

import static dev.nthings.adf4j.testing.AdfJsonComparison.MAPPER;
import static dev.nthings.adf4j.testing.AdfJsonComparison.canonical;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.ParseResult;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.FieldSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/// The lossless contract of {@link AdfJson}: what parses writes back as the same JSON, or the parse
/// says otherwise with an `UNPRESERVED_JSON` warning.
class RoundTripTests {

  private static final Diagnostic.Code UNPRESERVED = Diagnostic.Code.UNPRESERVED_JSON;
  private static final Set<String> MARK_TYPES =
      Set.of(
          "strong",
          "em",
          "code",
          "strike",
          "underline",
          "subsup",
          "link",
          "textColor",
          "backgroundColor",
          "alignment",
          "indentation",
          "fontSize",
          "border",
          "annotation",
          "breakout",
          "fragment",
          "dataConsumer",
          "probeMark");

  private static final Path ADF = Path.of("src/test/resources/adf");

  private static final Supplier<Stream<Arguments>> fixtures = RoundTripTests::fixtures;
  private static final Supplier<Stream<Arguments>> corpus =
      () ->
          lines(ADF.resolve("corpus.tsv"))
              .map(line -> line.split("\t", 2))
              .map(entry -> argumentSet(entry[0], entry[1]));

  @ParameterizedTest(name = "{argumentSetName}")
  @FieldSource("fixtures")
  void a_fixture_writes_back_unchanged(Path file) throws IOException {
    var input = Files.readString(file);

    var parsed = AdfJson.parse(input);

    assertThat(unpreserved(parsed)).isFalse();
    assertThat(canonical(written(parsed))).isEqualTo(canonical(input));
  }

  @ParameterizedTest(name = "{argumentSetName}")
  @FieldSource("fixtures")
  void every_attribute_and_mark_survives_on_every_node(Path file) throws IOException {
    var probed = MAPPER.readTree(Files.readString(file));
    probe(probed.get("content"));
    var input = MAPPER.writeValueAsString(probed);

    var parsed = AdfJson.parse(input);

    assertThat(unpreserved(parsed)).isFalse();
    assertThat(canonical(written(parsed))).isEqualTo(canonical(input));
  }

  // Warning exactly when the output differs: no silent loss, and no false alarm.
  @ParameterizedTest(name = "{argumentSetName}")
  @FieldSource("corpus")
  void off_spec_input_round_trips_or_says_it_did_not(String input) {
    var parsed = AdfJson.parse(input);
    if (!parsed.isSuccess()) {
      return;
    }

    var output = written(parsed);

    assertThat(unpreserved(parsed)).isEqualTo(!canonical(output).equals(canonical(input)));
    assertThat(written(AdfJson.parse(output))).as("idempotent").isEqualTo(output);
  }

  @Test
  void each_lost_construct_has_its_own_warning() {
    var parsed =
        AdfJson.parse(
            """
            {"type": "doc", "version": 1, "content": [
              {"type": "paragraph", "stray": 1, "content": [null]}
            ]}
            """);

    assertThat(parsed.isSuccess()).isTrue();
    assertThat(parsed.diagnostics())
        .allSatisfy(issue -> assertThat(issue.severity()).isEqualTo(Diagnostic.Severity.WARNING))
        .extracting(Diagnostic::code, Diagnostic::path, Diagnostic::details)
        .containsExactly(
            tuple(UNPRESERVED, "/content/0/stray", Map.of("type", "paragraph", "field", "stray")),
            tuple(
                UNPRESERVED,
                "/content/0/content/0",
                Map.of("type", "paragraph", "field", "content")));
  }

  private static Stream<Arguments> fixtures() {
    try (var files = Files.walk(ADF.resolve("spec"))) {
      return files.filter(Files::isRegularFile).sorted().toList().stream()
          .map(file -> argumentSet(ADF.relativize(file).toString(), file));
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  private static Stream<String> lines(Path file) {
    try {
      return Files.readAllLines(file).stream();
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  // Adds an attribute and a mark to every node and mark below `nodes`, unknown types included.
  private static void probe(JsonNode nodes) {
    if (nodes == null || !nodes.isArray()) {
      return;
    }
    for (var child : nodes) {
      if (child instanceof ObjectNode node) {
        probe(node.get("marks"));
        probe(node.get("content"));
        var attrs = node.get("attrs") instanceof ObjectNode found ? found : node.putObject("attrs");
        attrs.put("probe", 1).putArray("probeList").add("x").addNull().add(2.5);
        if (!MARK_TYPES.contains(node.path("type").asString(""))) {
          var marks = node.get("marks") instanceof ArrayNode found ? found : node.putArray("marks");
          marks.addObject().put("type", "probeMark");
        }
      }
    }
  }

  private static String written(ParseResult parsed) {
    assertThat(parsed.document()).isNotNull();
    return AdfJson.write(parsed.document());
  }

  private static boolean unpreserved(ParseResult parsed) {
    return parsed.diagnostics().stream().anyMatch(issue -> issue.code() == UNPRESERVED);
  }
}
