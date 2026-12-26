package dev.nthings.adf4j;

import static dev.nthings.adf4j.ast.Adf.doc;
import static dev.nthings.adf4j.ast.Adf.extension;
import static dev.nthings.adf4j.ast.Adf.heading;
import static dev.nthings.adf4j.ast.Adf.inlineExtension;
import static dev.nthings.adf4j.ast.Adf.macroParameters;
import static dev.nthings.adf4j.ast.Adf.media;
import static dev.nthings.adf4j.ast.Adf.mediaSingle;
import static dev.nthings.adf4j.ast.Adf.paragraph;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import dev.nthings.adf4j.metadata.ContentMetadata;
import dev.nthings.adf4j.metadata.OutlineHeading;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.result.AdfException;
import dev.nthings.adf4j.result.Diagnostic;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/// The `AdfAnalysis` entry points. `ContentMetadataTests` covers what the metadata holds.
class AdfAnalysisTests {

  // A media node plus a viewpdf macro that names its attachment only by title.
  private static final String FILES =
      AdfJson.write(
          doc(
              heading(1, "Files"),
              mediaSingle(media("asset-1", "c")),
              extension(
                  "com.atlassian.confluence.macro.core",
                  "viewpdf",
                  macroParameters(Map.of("name", "guide.pdf")))));

  private static final DocumentContext CONTEXT =
      DocumentContext.of(
          "Guide",
          List.of(
              AttachmentEntry.of("asset-1").withDownloadUrl("files/a.png"),
              AttachmentEntry.of("file-pdf-1").withTitle("guide.pdf")));

  @Test
  void every_input_form_yields_the_same_analysis() {
    var parsed = AdfJson.parse(FILES);

    var plain = AdfAnalysis.analyze(FILES);
    assertThat(plain.requireSuccess()).isSameAs(plain);
    assertThat(AdfAnalysis.analyze(parsed)).isEqualTo(plain);
    assertThat(AdfAnalysis.analyze(parsed.requireDocument())).isEqualTo(plain);

    var described = AdfAnalysis.analyze(FILES, CONTEXT);
    assertThat(described).isNotEqualTo(plain);
    assertThat(AdfAnalysis.analyze(parsed, CONTEXT)).isEqualTo(described);
    assertThat(AdfAnalysis.analyze(parsed.requireDocument(), CONTEXT)).isEqualTo(described);
  }

  @Test
  void the_context_completes_the_files_and_its_title_stays_out() {
    var unknown = AdfAnalysis.analyze(FILES).metadata();
    var known = AdfAnalysis.analyze(FILES, CONTEXT).metadata();

    assertThat(unknown.referencedFileIds()).containsExactly("asset-1");
    assertThat(unknown.attachments().getFirst().downloadUrl()).isNull();
    assertThat(known.referencedFileIds()).containsExactly("asset-1", "file-pdf-1");
    assertThat(known.attachments().getFirst().downloadUrl()).isEqualTo("files/a.png");
    assertThat(known.headings()).containsExactly(new OutlineHeading(1, "Files", "files"));
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {" ", "{", "{\"type\":\"paragraph\",\"version\":1,\"content\":[]}"})
  void bad_input_fails_with_the_parse_errors_and_empty_metadata(String json) {
    var parsed = AdfJson.parse(json);

    var analysis = AdfAnalysis.analyze(parsed);

    assertThat(analysis.isSuccess()).isFalse();
    assertThat(analysis.metadata()).isEqualTo(ContentMetadata.empty());
    assertThat(analysis.diagnostics()).isEqualTo(parsed.diagnostics());
    assertThat(AdfAnalysis.analyze(json).errorMessage()).isEqualTo(parsed.errorMessage());
    assertThatExceptionOfType(AdfException.class)
        .isThrownBy(analysis::requireSuccess)
        .satisfies(failure -> assertThat(failure.diagnostics()).isEqualTo(analysis.diagnostics()));
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "#Known-issues-%26-fixes            | known-issues--fixes",
        "Known-issues-%26-fixes             | known-issues--fixes",
        "#known-issues--fixes               | known-issues--fixes",
        "#ReleaseNotes2.9-KnownIssues&Fixes | known-issues--fixes",
        "#ReleaseNotes2.9-demo              | demo server",
        "#demo%20server                     | demo server",
        "#Instala%C3%A7%C3%A3o              | instalação",
        "#instala%C3%A7%C3%A3o              | instalação",
        "#Removed-section                   |",
        "#100%                              |",
        "#                                  |",
        "''                                 |",
      })
  void a_link_from_another_page_finds_the_anchor_of_its_section(String fragment, String anchor) {
    var demo =
        inlineExtension(
            "com.atlassian.confluence.macro.core",
            "anchor",
            macroParameters(Map.of("", "demo server", "legacyAnchorId", "ReleaseNotes2.9-demo")));
    var page = doc(paragraph(demo), heading(2, "Known issues & fixes"), heading(2, "Instalação"));

    var analysis =
        AdfAnalysis.analyze(page, DocumentContext.empty().withTitle("Release Notes 2.9"));

    assertThat(analysis.anchorOf(fragment)).isEqualTo(anchor);
  }

  @Test
  void the_old_form_of_a_section_link_needs_the_title_of_the_page() {
    var page = doc(heading(2, "Known issues"));

    assertThat(AdfAnalysis.analyze(page).anchorOf("#ReleaseNotes-KnownIssues")).isNull();
    assertThat(AdfAnalysis.analyze(page).anchorOf("#Known-issues")).isEqualTo("known-issues");
    assertThat(AdfAnalysis.analyze("{").anchorOf("#Known-issues")).isNull();
  }

  @Test
  void anchor_lookup_preserves_earliest_heading_and_exact_match_priority() {
    var page = doc(heading(2, "Known Issues"), heading(2, "Guide-KnownIssues"));
    var analysis = AdfAnalysis.analyze(page, DocumentContext.empty().withTitle("Guide"));

    // Earliest heading wins when both compact title-prefixed and dashed forms match.
    assertThat(analysis.anchorOf("#Guide-KnownIssues")).isEqualTo("known-issues");

    // Exact letters-and-digits match beats a title-prefixed fallback match.
    var exactVsPrefixed = doc(heading(2, "Scope"), heading(2, "Guide: Scope"));
    var second = AdfAnalysis.analyze(exactVsPrefixed, DocumentContext.empty().withTitle("Guide"));
    assertThat(second.anchorOf("#GuideScope")).isEqualTo("guide-scope");
  }

  @Test
  void a_missing_context_is_a_caller_bug_even_for_bad_input() {
    assertThatNullPointerException().isThrownBy(() -> AdfAnalysis.analyze("{", null));
  }

  @Test
  void parse_warnings_are_kept_and_unknown_content_is_no_finding() {
    var analysis =
        AdfAnalysis.analyze(
            """
            {"type":"doc","version":2,"content":[
              {"type":"mysteryBlock"},
              {"type":"heading","attrs":{"level":2},"content":[
                {"type":"text","text":"Hi","marks":[{"type":"futureMark"}]},
                {"type":"futureInline"}]}
            ]}
            """);

    assertThat(analysis.isSuccess()).isTrue();
    assertThat(analysis.diagnostics())
        .extracting(Diagnostic::code)
        .containsExactly(Diagnostic.Code.UNSUPPORTED_VERSION);
    assertThat(analysis.metadata().headings())
        .extracting(OutlineHeading::text)
        .containsExactly("Hi[Unsupported inline: futureInline]");
  }
}
