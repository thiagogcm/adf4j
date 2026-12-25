package dev.nthings.adf4j.internal.json;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

class JsonReaderTests {

  private static final JsonMapper JACKSON =
      JsonMapper.builder().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();

  @Test
  void each_json_type_has_its_java_type() {
    assertThat(JsonReader.read("{\"a\":\"text\",\"b\":[true,false,null],\"c\":{}}"))
        .isEqualTo(Map.of("a", "text", "b", Arrays.asList(true, false, null), "c", Map.of()));
    assertThat(JsonReader.read(" [0, -7, 9223372036854775807, 9223372036854775808, 1.50, 2e3] "))
        .isEqualTo(
            List.of(
                0L,
                -7L,
                Long.MAX_VALUE,
                new BigInteger("9223372036854775808"),
                new BigDecimal("1.50"),
                new BigDecimal("2e3")));
  }

  @Test
  void escapes_become_their_characters() {
    assertThat(JsonReader.read("\"a\\\"\\\\\\/\\b\\f\\n\\r\\t\\u00e9\\uD83D\\uDE00\\ud800z\""))
        .isEqualTo("a\"\\/\b\f\n\r\té\uD83D\uDE00\uD800z");
  }

  @Test
  void members_keep_their_order_and_the_last_of_equal_names_wins() {
    var read = JsonReader.read("{\"z\":1,\"a\":2,\"\\u007a\":3}");

    assertThat(JsonWriter.write(read)).isEqualTo("{\"z\":3,\"a\":2}");
  }

  @ParameterizedTest
  @CsvSource(
      quoteCharacter = '`',
      textBlock =
          """
          ``, 1, 1
          `{"a":1,}`, 1, 8
          `{"a" 1}`, 1, 6
          `[1 2]`, 1, 4
          `[1`, 1, 3
          `[01]`, 1, 2
          `[1.]`, 1, 4
          `[-]`, 1, 3
          `[+1]`, 1, 2
          `[1e99999999999]`, 1, 2
          `[nul]`, 1, 5
          `["\\x"]`, 1, 4
          `["\\u12g4"]`, 1, 7
          `{} {}`, 1, 4
          """)
  void unreadable_text_reports_where(String json, int line, int column) {
    assertThatExceptionOfType(JsonException.class)
        .isThrownBy(() -> JsonReader.read(json))
        .satisfies(
            failure -> {
              assertThat(failure.line()).isEqualTo(line);
              assertThat(failure.column()).isEqualTo(column);
              assertThat(failure).hasMessageEndingWith(" at line " + line + ", column " + column);
            });
  }

  @ParameterizedTest
  @ValueSource(strings = {"\n", "\r", "\r\n"})
  void each_line_end_starts_one_line(String lineEnd) {
    assertThatExceptionOfType(JsonException.class)
        .isThrownBy(() -> JsonReader.read("[" + lineEnd + "1," + lineEnd + " x]"))
        .satisfies(
            failure -> {
              assertThat(failure.line()).isEqualTo(3);
              assertThat(failure.column()).isEqualTo(2);
            });
  }

  @Test
  void a_control_character_in_a_string_is_unreadable() {
    assertThatExceptionOfType(JsonException.class).isThrownBy(() -> JsonReader.read("\"a\nb\""));
    assertThatExceptionOfType(JsonException.class).isThrownBy(() -> JsonReader.read("\"\\n\n\""));
  }

  @Test
  void nesting_and_long_numbers_have_a_limit() {
    assertThat(JsonReader.read("[".repeat(100) + "]".repeat(100))).isNotNull();
    assertThatExceptionOfType(JsonException.class)
        .isThrownBy(() -> JsonReader.read("[".repeat(101) + "]".repeat(101)));

    assertThat(JsonReader.read("9".repeat(1000))).isInstanceOf(BigInteger.class);
    assertThatExceptionOfType(JsonException.class)
        .isThrownBy(() -> JsonReader.read("9".repeat(1001)));
  }

  // Random edits of valid JSON, with a fixed seed, so that each run checks the same texts.
  @Test
  void jackson_reads_and_rejects_the_same_text() {
    var valid =
        """
        {"a":[1,-2.50,3e4,true,false,null,"x\\u00e9\\n\\"\\/"],
         "b":{"c":"é\\ud83d\\ude00","n":12345678901234567890,"a":0.0E-7},"":"\\t"}
        """;
    var characters = "{}[]:,\"\\/ \n\r\t0123456789-+.eEtrufalsn\0\u0001\u00a0\ufeffé'xuU#*";
    var random = new Random(11);
    for (var i = 0; i < 20_000; i++) {
      var text = new StringBuilder(valid);
      for (var edits = random.nextInt(3); edits >= 0; edits--) {
        var at = random.nextInt(text.length());
        var c = characters.charAt(random.nextInt(characters.length()));
        switch (random.nextInt(3)) {
          case 0 -> text.setCharAt(at, c);
          case 1 -> text.insert(at, c);
          default -> text.deleteCharAt(at);
        }
      }
      var json = text.toString();
      assertThat(read(json)).as(json).isEqualTo(readByJackson(json));
    }
  }

  private static String read(String json) {
    try {
      return JsonWriter.write(JsonReader.read(json));
    } catch (JsonException _) {
      return "unreadable";
    }
  }

  private static String readByJackson(String json) {
    try {
      return JACKSON.readTree(json).toString();
    } catch (JacksonException | NumberFormatException _) {
      return "unreadable";
    }
  }
}
