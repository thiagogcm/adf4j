package com.example.docs;

import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.MarkdownResult;
import dev.nthings.adf4j.metadata.ExcerptDefinition;
import dev.nthings.adf4j.metadata.ExcerptIncludeReference;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.PageLink;
import dev.nthings.adf4j.result.ParseResult;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// What the examples use without declaring it: their input, and the services of the application
/// around them. Each compiled example extends this class.
public abstract class ExampleContext {

  protected final String adfJson =
      """
      {"type":"doc","version":1,"content":[
        {"type":"heading","attrs":{"level":1},"content":[{"type":"text","text":"Plan"}]},
        {"type":"paragraph","content":[
          {"type":"inlineCard","attrs":{
            "url":"https://example.atlassian.net/wiki/spaces/DOCS/pages/98765/Onboarding"}}]},
        {"type":"mediaSingle","attrs":{"layout":"center"},"content":[
          {"type":"media","attrs":{"type":"file","id":"file-123","collection":"c"}}]},
        {"type":"extension","attrs":{
          "extensionType":"com.atlassian.confluence.macro.core","extensionKey":"children"}},
        {"type":"extension","attrs":{
          "extensionType":"com.atlassian.confluence.macro.core","extensionKey":"excerpt-include",
          "parameters":{"macroParams":{"":{"value":"Plan"}}}}},
        {"type":"bodiedExtension","attrs":{
          "extensionType":"com.atlassian.confluence.macro.core","extensionKey":"details"},
          "content":[{"type":"paragraph","content":[{"type":"text","text":"Body"}]}]}]}
      """;
  protected final String sourceAdf = adfJson;
  protected final String sourceTitle = "Plan";
  protected final String title = "Report";
  protected final List<AttachmentEntry> attachments = List.of(AttachmentEntry.of("file-123"));
  protected final List<AttachmentEntry> pageAttachments = attachments;
  protected final Map<String, PageLink> pageLinks =
      Map.of("98765", PageLink.of("onboarding.md").withTitle("Onboarding"));
  protected final List<Page> pages = List.of(new Page("98765", title, attachments, adfJson));
  protected final List<Person> people = List.of(new Person("Ana", "Author"));

  protected final Issue issue =
      new Issue("Plan", adfJson, List.of(new Comment("Ana", adfJson)), Map.of());

  protected final AdfToMarkdown converter = AdfToMarkdown.create();
  protected final AdfToMarkdown plainConverter = converter;
  protected final AdfToMarkdown styledConverter = converter;
  protected final ParseResult parsed = AdfJson.parse(adfJson);
  protected final AdfDocument doc = parsed.requireDocument();
  protected final AdfDocument document = doc;
  protected final MarkdownResult result = converter.convert(parsed);

  protected final Log log = new Log();
  protected final Wiki wiki = new Wiki();
  protected final Hierarchy myHierarchy = new Hierarchy();
  protected final Storage myStorage = new Storage();

  public abstract void run() throws Exception;

  public record Page(String id, String title, List<AttachmentEntry> attachments, String adfJson) {}

  public record Issue(
      String summary,
      String description,
      List<Comment> comments,
      Map<String, String> attachmentUrls) {}

  public record Comment(String author, String body) {}

  public record Person(String name, String role) {}

  public record Descendant(int depth, String title, String id) {}

  public static final class Log {
    public void warn(String message, Object... arguments) {}
  }

  public static final class Wiki {
    public String url(String pageId) {
      return "pages/" + pageId;
    }

    public String relativeUrl(@Nullable String fromPageId, String pageId) {
      return "../" + pageId;
    }

    public @Nullable Page page(@Nullable String title) {
      return null;
    }

    public @Nullable ExcerptDefinition excerpt(ExcerptIncludeReference reference) {
      return null;
    }
  }

  public static final class Hierarchy {
    public List<Descendant> descendants(String root, @Nullable String currentPageId, int levels) {
      return List.of(new Descendant(0, "Onboarding", "98765"));
    }
  }

  public static final class Storage {
    public Map<String, String> fetchAll(List<String> fileIds) {
      return Map.of("file-123", "files/file-123.png");
    }
  }
}
