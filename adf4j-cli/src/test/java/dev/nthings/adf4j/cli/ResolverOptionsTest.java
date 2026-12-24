package dev.nthings.adf4j.cli;

import static dev.nthings.adf4j.cli.CliTestSupport.MEDIA_DOC;
import static dev.nthings.adf4j.cli.CliTestSupport.SIMPLE_DOC;
import static dev.nthings.adf4j.cli.CliTestSupport.convert;
import static dev.nthings.adf4j.cli.CliTestSupport.write;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ResolverOptionsTest {

  @Test
  void mediaUrlTemplateResolvesFileMedia() {
    var result = convert(MEDIA_DOC, "--media-url", "https://cdn.example/{collection}/{id}");
    assertThat(result.out()).isEqualTo("[FILE_ID](https://cdn.example/col/FILE_ID)");
  }

  @Test
  void mediaWithoutAnIdKeepsThePlaceholderInsteadOfAnEmptySegment() {
    var doc =
        "{\"type\":\"doc\",\"version\":1,\"content\":[{\"type\":\"mediaSingle\",\"content\":["
            + "{\"type\":\"media\",\"attrs\":{\"type\":\"file\",\"collection\":\"col\"}}]}]}";

    var result = convert(doc, "--media-url", "https://cdn.example/{collection}/{id}");

    assertThat(result.out()).isEqualTo("[file](media)");
  }

  @Test
  void mediaMapWinsOverTemplate(@TempDir Path dir) {
    var map = write(dir, "media.json", "{\"FILE_ID\":\"https://map.example/win\"}");
    var result =
        convert(
            MEDIA_DOC,
            "--media-map",
            map.toString(),
            "--media-url",
            "https://cdn.example/{collection}/{id}");
    assertThat(result.out()).isEqualTo("[win](https://map.example/win)");
  }

  @Test
  void unknownPlaceholderForFlagIsAUsageError() {
    var result = convert(MEDIA_DOC, "--media-url", "https://cdn/{pageId}");
    assertThat(result.exitCode()).isEqualTo(ExitCodes.USAGE);
    assertThat(result.err())
        .contains("--media-url: ")
        .contains("resolvers.files.media.template has the unknown placeholder {pageId}");
  }

  @Test
  void templateValueIsPercentEncodedToDefuseTraversal() {
    var doc = MEDIA_DOC.replace("\"FILE_ID\"", "\"../escape\"");
    var result = convert(doc, "--media-url", "https://cdn/{collection}/{id}");
    assertThat(result.out())
        .isEqualTo("[..%2Fescape](https://cdn/col/..%2Fescape)"); // '/' is encoded
    assertThat(result.out()).isEqualTo("[..%2Fescape](https://cdn/col/..%2Fescape)");
  }

  @Test
  void templateValueEncodesSupplementaryCharactersAsUtf8() {
    var doc = MEDIA_DOC.replace("\"FILE_ID\"", "\"\\uD83D\\uDE00\""); // 😀 (U+1F600)
    var result = convert(doc, "--media-url", "https://cdn/{collection}/{id}");
    assertThat(result.out())
        .isEqualTo("[%F0%9F%98%80](https://cdn/col/%F0%9F%98%80)"); // the code point's UTF-8 bytes
    assertThat(result.out())
        .isEqualTo("[%F0%9F%98%80](https://cdn/col/%F0%9F%98%80)"); // not two replacement '?' bytes
  }

  @Test
  void mediaAndAttachmentFlagsAnswerOnlyForTheirOwnKindOfFile() {
    var doc =
        """
        {"type":"doc","version":1,"content":[
          {"type":"mediaSingle","content":[{"type":"media","attrs":{"type":"file","id":"f1"}}]},
          {"type":"extension","attrs":{
            "extensionType":"com.atlassian.confluence.macro.core","extensionKey":"viewpdf",
            "parameters":{"macroParams":{"fileId":{"value":"f2"}}}}}]}
        """;

    assertThat(convert(doc, "--media-url", "m/{id}", "--attachment-url", "a/{fileId}").out())
        .isEqualTo("[f1](m/f1)\n\n[PDF](a/f2)");
    assertThat(convert(doc, "--media-url", "m/{id}").out())
        .isEqualTo("[f1](m/f1)\n\n[PDF](attachment:f2)");
  }

  @ParameterizedTest
  @CsvSource({
    "https://site.example/{pageId}, https://site.example/123#Plan",
    "https://site.example/{pageId}#top, https://site.example/123#top"
  })
  void pageLinksKeepTheirFragmentUnlessTheDestinationHasOne(String template, String expected) {
    var doc =
        """
        {"type":"doc","version":1,"content":[{"type":"paragraph","content":[
          {"type":"text","text":"plan","marks":[{"type":"link","attrs":{
            "href":"https://x.atlassian.net/wiki/spaces/S/pages/123/T?src=search#Plan"}}]}]}]}
        """;

    assertThat(convert(doc, "--page-url", template).out()).isEqualTo("[plan](" + expected + ")");
  }

  @Test
  void missingMapFileIsAnIoError() {
    var result = convert(SIMPLE_DOC, "--media-map", "/no/such/file.json");
    assertThat(result.exitCode()).isEqualTo(ExitCodes.IO);
    assertThat(result.err()).contains("not found");
    assertThat(result.out()).isEmpty();
  }

  @Test
  void malformedMapFileIsAUsageErrorWithNoStdout(@TempDir Path dir) {
    var map = write(dir, "bad.json", "{ this is not json");
    var result = convert(SIMPLE_DOC, "--media-map", map.toString());
    assertThat(result.exitCode()).isEqualTo(ExitCodes.USAGE);
    assertThat(result.err())
        .contains("invalid JSON in --media-map file")
        .contains("line 1, column 3");
    assertThat(result.out()).isEmpty();
    assertThat(result.err()).doesNotContain("\tat "); // no stack trace without -v
  }

  @Test
  void unknownKeyInMapSchemaIsRejected(@TempDir Path dir) {
    var map = write(dir, "att.json", "[{\"fileId\":\"x\",\"bogusKey\":\"y\"}]");
    var result = convert(SIMPLE_DOC, "--attachments", map.toString());
    assertThat(result.exitCode()).isEqualTo(ExitCodes.USAGE);
    assertThat(result.err()).contains("unknown key context.attachments[0].bogusKey");
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      quoteCharacter = '`',
      value = {
        "--media-map      | {\"f1\":{\"a\":1}}             | files.media.urls.f1 must be a string",
        "--media-map      | {\"f1\":1}                   | files.media.urls.f1 must be a string",
        "--media-map      | [1]                          | files.media.urls must be an object",
        "--attachment-map | {\"f1\":[]}                  | files.attachments.urls.f1 must be a string",
        "--page-map       | {\"p1\":{}}                  | pageLinks.urls.p1 must be a string",
        "--excerpt-map    | {}                           | excerpts must be an array",
        "--excerpt-map    | [{\"markdown\":\"\"}]          | excerpts[0].page is required",
        "--extension-map  | [{\"bogus\":1}]              | unknown key resolvers.extensions[0].bogus",
        "--attachments    | {}                           | attachments must be an array",
        "--attachments    | [{\"title\":\"no file id\"}]   | attachments[0].fileId is required",
        "--page-tree-map  | {}                           | pageTrees must be an array",
        "--page-tree-map  | [{\"macro\":\"pagetree\"}]     | pageTrees[0].macro must be one of PAGETREE, CHILDREN",
      })
  void badMapFilesAreUsageErrors(String flag, String content, String named, @TempDir Path dir) {
    var map = write(dir, "map.json", content);
    var result = convert(SIMPLE_DOC, flag, map.toString());
    assertThat(result.exitCode()).isEqualTo(ExitCodes.USAGE);
    assertThat(result.err())
        .contains("error: " + flag + ": Invalid configuration: ")
        .contains(named);
    assertThat(result.out()).isEmpty();
  }

  @Test
  void eachMapFileHoldsTheValueOfItsKey(@TempDir Path dir) {
    var macro =
        """
        {"type":"extension","attrs":{
          "extensionType":"com.atlassian.confluence.macro.core","extensionKey":"%s",
          "parameters":{"macroParams":{%s}}}}""";
    var doc =
        """
        {"type":"doc","version":1,"content":[%s,%s,%s]}
        """
            .formatted(
                macro.formatted("pagetree", ""),
                macro.formatted("excerpt-include", "\"\":{\"value\":\"Notices\"}"),
                macro.formatted("banner", "\"text\":{\"value\":\"Hi\"}"));
    var pages = write(dir, "pages.json", "{\"1\":\"one.md\"}");
    var trees =
        write(
            dir,
            "trees.json",
            """
            [{"macro":"PAGETREE","entries":[{"title":"One","pageId":"1"}]}]
            """);
    var excerpts =
        write(dir, "excerpts.json", "[{\"page\":\"Notices\",\"markdown\":\"**whole**\"}]");
    var extensions =
        write(dir, "extensions.json", "[{\"extensionKey\":\"banner\",\"template\":\"> {text}\"}]");

    var result =
        convert(
            doc,
            "--page-map",
            pages.toString(),
            "--page-tree-map",
            trees.toString(),
            "--excerpt-map",
            excerpts.toString(),
            "--extension-map",
            extensions.toString());

    assertThat(result.out().lines())
        .containsExactly("- [One](one.md)", "", "**whole**", "", "> Hi");
  }

  @Test
  void aFlagReplacesOneKeyOfTheConfigurationFile(@TempDir Path dir) {
    var config =
        write(
            dir,
            "config.json",
            """
            {"markdown":null,
             "resolvers":{"files":{"media":{"urls":{"FILE_ID":"listed"},"template":"old/{id}"}}}}
            """);
    var empty = write(dir, "empty.json", "{}");

    assertThat(convert(MEDIA_DOC, "--config", config.toString(), "--media-url", "new/{id}").out())
        .isEqualTo("[listed](listed)");
    assertThat(
            convert(
                    MEDIA_DOC,
                    "--config",
                    config.toString(),
                    "--media-map",
                    empty.toString(),
                    "--image-size")
                .out())
        .isEqualTo("[FILE_ID](old/FILE_ID)");
  }

  @Test
  void aMistakeInTheConfigurationFileIsReportedEvenWhereAFlagReplacesIt(@TempDir Path dir) {
    var config =
        write(dir, "config.json", "{\"resolvers\":{\"pageLinks\":{\"template\":\"{id}\"}}}");

    var result = convert(SIMPLE_DOC, "--config", config.toString(), "--page-url", "{pageId}");

    assertThat(result.exitCode()).isEqualTo(ExitCodes.USAGE);
    assertThat(result.err()).contains("--config: ").contains("resolvers.pageLinks.template");
  }

  @Test
  void anEmptyMapFileIsAUsageErrorAndAnEmptyConfigurationIsTheDefaults(@TempDir Path dir) {
    var empty = write(dir, "empty.json", " ").toString();

    var map = convert(SIMPLE_DOC, "--media-map", empty);
    assertThat(map.exitCode()).isEqualTo(ExitCodes.USAGE);
    assertThat(map.err()).contains("invalid JSON in --media-map file").contains("empty");
    assertThat(convert(SIMPLE_DOC, "--config", empty, "--title", "T").out()).startsWith("# T");
  }

  @Test
  void verbatimContentIsAWarningThatNamesItsSource(@TempDir Path dir) {
    var excerpts = "[{\"page\":\"A\",\"markdown\":\"a\"}]";
    var extensions = "[{\"extensionKey\":\"a\",\"template\":\"a\"}]";
    var config =
        write(
            dir,
            "config.json",
            "{\"resolvers\":{\"excerpts\":%s,\"extensions\":%s}}".formatted(excerpts, extensions));
    var map = write(dir, "map.json", excerpts);
    var none = write(dir, "none.json", "[]");

    assertThat(convert(SIMPLE_DOC, "--config", config.toString()).err().lines())
        .containsExactly(
            verbatimWarning("--config resolvers.excerpts"),
            verbatimWarning("--config resolvers.extensions"));
    assertThat(
            convert(
                    SIMPLE_DOC,
                    "--config",
                    config.toString(),
                    "--excerpt-map",
                    map.toString(),
                    "--extension-map",
                    none.toString())
                .err()
                .lines())
        .containsExactly(verbatimWarning("--excerpt-map"));
    assertThat(convert(SIMPLE_DOC, "-q", "--config", config.toString()).err()).isEmpty();
  }

  private static String verbatimWarning(String source) {
    return "warning: "
        + source
        + " content is emitted verbatim and not HTML-sanitized; use only trusted files";
  }
}
