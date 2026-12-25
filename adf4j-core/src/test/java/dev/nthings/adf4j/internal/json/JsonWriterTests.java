package dev.nthings.adf4j.internal.json;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import tools.jackson.core.util.DefaultIndenter;
import tools.jackson.core.util.DefaultPrettyPrinter;
import tools.jackson.databind.json.JsonMapper;

class JsonWriterTests {

  private static final String JSON =
      """
      {"a":[1,[],{},[{"b":null},"c"]],"d":{"e":true,"f":{}},"g":-0.50}\
      """;

  @Test
  void values_write_on_one_line_without_spaces() {
    assertThat(JsonWriter.write(JsonReader.read(JSON))).isEqualTo(JSON);
  }

  // The layout that Jackson, and so the CLI, gives.
  @Test
  void pretty_json_has_one_member_per_line() {
    var jackson =
        JsonMapper.shared()
            .writer()
            .with(new DefaultPrettyPrinter().withObjectIndenter(new DefaultIndenter("  ", "\n")));

    assertThat(JsonWriter.writePretty(JsonReader.read(JSON)))
        .isEqualTo(
            """
            {
              "a" : [ 1, [ ], { }, [ {
                "b" : null
              }, "c" ] ],
              "d" : {
                "e" : true,
                "f" : { }
              },
              "g" : -0.50
            }""")
        .isEqualTo(jackson.writeValueAsString(JsonReader.read(JSON)));
  }

  @Test
  void strings_have_only_the_escapes_that_json_requires() {
    var text =
        IntStream.rangeClosed(0, 0x100)
                .mapToObj(c -> String.valueOf((char) c))
                .collect(Collectors.joining())
            + "\u2028\uD83D\uDE00\uD800";

    assertThat(JsonWriter.write(text)).isEqualTo(JsonMapper.shared().writeValueAsString(text));
    assertThat(JsonReader.read(JsonWriter.write(text))).isEqualTo(text);
  }

  @Test
  void only_json_values_can_be_written() {
    assertThatIllegalArgumentException().isThrownBy(() -> JsonWriter.write('c'));
  }
}
