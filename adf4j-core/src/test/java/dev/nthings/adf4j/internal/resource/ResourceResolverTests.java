package dev.nthings.adf4j.internal.resource;

import static dev.nthings.adf4j.ast.Adf.externalMedia;
import static dev.nthings.adf4j.ast.Adf.media;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import dev.nthings.adf4j.ast.Adf;
import dev.nthings.adf4j.ast.AdfMedia;
import dev.nthings.adf4j.ast.Attributes;
import dev.nthings.adf4j.internal.AttachmentReferenceRecord;
import dev.nthings.adf4j.metadata.ExcerptDefinition;
import dev.nthings.adf4j.metadata.ExcerptIncludeReference;
import dev.nthings.adf4j.metadata.PageTreeMacro;
import dev.nthings.adf4j.metadata.PageTreeReference;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.FileRequest;
import dev.nthings.adf4j.options.PageTreeEntry;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.UnresolvedResource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.FieldSource;

class ResourceResolverTests {

  private static final String PATH = "/content/0";
  private static final String PAGE_URL = "https://example.atlassian.net/wiki/spaces/OF/pages/12345";
  private static final AdfMedia MEDIA = media("abc", "collection");
  private static final AttachmentEntry DIAGRAM =
      AttachmentEntry.of("abc").withTitle("diagram.png").withDownloadUrl("inventory/abc.png");
  private static final AttachmentReferenceRecord GUIDE =
      new AttachmentReferenceRecord(
          "file-1", "guide.pdf", "application/pdf", "inventory/guide.pdf");
  private static final PageTreeReference PAGE_TREE =
      new PageTreeReference(PageTreeMacro.PAGETREE, null, Map.of());
  private static final ExcerptIncludeReference EXCERPT =
      new ExcerptIncludeReference("Overview", "summary", Map.of());

  private final List<Diagnostic> failures = new ArrayList<>();
  private final CallbackTracker callbacks = new CallbackTracker(failures::add);
  private final List<FileRequest> fileRequests = new ArrayList<>();

  private ResourceResolver resolver(ResourceResolvers hooks) {
    return new ResourceResolver(hooks, callbacks);
  }

  private ResourceResolver answeringFiles(Function<FileRequest, String> answer) {
    return resolver(
        ResourceResolvers.none()
            .withFileResolver(
                request -> {
                  fileRequests.add(request);
                  return answer.apply(request);
                }));
  }

  @Test
  void a_media_node_url_wins_without_calling_the_file_hook() {
    var resolver = answeringFiles(FileRequest::fileId);

    assertThat(resolver.mediaSource(externalMedia("https://cdn.example/a"), DIAGRAM, PATH))
        .isEqualTo("https://cdn.example/a");
    assertThat(fileRequests).isEmpty();
  }

  @Test
  void a_media_node_without_a_file_id_does_not_call_the_file_hook() {
    var resolver = answeringFiles(FileRequest::fileId);

    assertThat(resolver.mediaSource(media(" ", "collection"), null, PATH)).isNull();
    assertThat(fileRequests).isEmpty();
  }

  @Test
  void the_file_hook_wins_over_the_inventory_for_media() {
    var resolver = answeringFiles(request -> "file/" + request.fileId());

    assertThat(resolver.mediaSource(MEDIA, DIAGRAM, PATH)).isEqualTo("file/abc");
    assertThat(fileRequests)
        .singleElement()
        .satisfies(
            request -> {
              assertThat(request.media()).isSameAs(MEDIA);
              // The title implies the media type that the entry does not state.
              assertThat(request.attachment())
                  .isEqualTo(
                      new AttachmentReferenceRecord(
                          "abc", "diagram.png", "image/png", "inventory/abc.png"));
              assertThat(request.path()).isEqualTo(PATH);
            });
  }

  @Test
  void a_media_file_outside_the_inventory_has_no_attachment() {
    var resolver = answeringFiles(request -> null);

    assertThat(resolver.mediaSource(MEDIA, null, PATH)).isNull();
    assertThat(fileRequests).singleElement().extracting(FileRequest::attachment).isNull();
    assertThat(callbacks.reasonSince(0)).isEqualTo(UnresolvedResource.Reason.NO_ANSWER);
  }

  @Test
  void a_blank_file_hook_answer_falls_through_to_the_inventory_download_url() {
    var resolver = answeringFiles(request -> "  ");

    assertThat(resolver.mediaSource(MEDIA, DIAGRAM, PATH)).isEqualTo("inventory/abc.png");
    assertThat(resolver.attachmentSource(GUIDE, PATH)).isEqualTo("inventory/guide.pdf");
    assertThat(failures).isEmpty();
  }

  @Test
  void a_failing_file_hook_keeps_its_failure_when_the_inventory_rescues_the_url() {
    var resolver =
        answeringFiles(
            request -> {
              throw new IllegalStateException("file offline");
            });

    assertThat(resolver.mediaSource(MEDIA, DIAGRAM, PATH)).isEqualTo("inventory/abc.png");
    assertThat(failures).hasSize(1);
  }

  @Test
  void the_file_hook_wins_over_the_download_url_for_an_attachment() {
    var resolver = answeringFiles(request -> "file/" + request.fileId());

    assertThat(resolver.attachmentSource(GUIDE, PATH)).isEqualTo("file/file-1");
    assertThat(fileRequests)
        .singleElement()
        .satisfies(
            request -> {
              assertThat(request.media()).isNull();
              assertThat(request.attachment()).isEqualTo(GUIDE);
              assertThat(request.path()).isEqualTo(PATH);
            });
  }

  @Test
  void a_blank_download_url_is_not_a_source() {
    var resolver = resolver(ResourceResolvers.none());

    assertThat(resolver.mediaSource(MEDIA, DIAGRAM.withDownloadUrl("  "), PATH)).isNull();
    assertThat(
            resolver.attachmentSource(
                new AttachmentReferenceRecord("file-1", "guide.pdf", null, "  "), PATH))
        .isNull();
  }

  @Test
  void page_href_rewrites_page_links_and_keeps_other_urls() {
    var resolver =
        resolver(ResourceResolvers.none().withPageLinkResolver(link -> "pages/" + link.pageId()));

    assertThat(resolver.linkedPageId(PAGE_URL, Attributes.empty())).isEqualTo("12345");
    assertThat(resolver.pageHref(PAGE_URL, Attributes.empty(), PATH)).isEqualTo("pages/12345");
    assertThat(resolver.pageHref("https://example.com/docs", Attributes.empty(), PATH))
        .isEqualTo("https://example.com/docs");
  }

  @Test
  void page_href_keeps_the_original_when_the_resolver_is_absent_or_declines() {
    var absent = resolver(ResourceResolvers.none());
    var declining = resolver(ResourceResolvers.none().withPageLinkResolver(link -> null));

    assertThat(absent.linkedPageId(PAGE_URL, Attributes.empty())).isNull();
    assertThat(absent.pageHref(PAGE_URL, Attributes.empty(), PATH)).isEqualTo(PAGE_URL);
    assertThat(declining.pageHref(PAGE_URL, Attributes.empty(), PATH)).isEqualTo(PAGE_URL);
  }

  @Test
  void a_blank_or_absent_page_id_does_not_call_the_page_hook() {
    var resolver = resolver(ResourceResolvers.none().withPageLinkResolver(link -> "called"));

    assertThat(resolver.pageLink(null, null, PATH)).isNull();
    assertThat(resolver.pageLink("  ", null, PATH)).isNull();
    assertThat(resolver.pageLink("", null, PATH)).isNull();
  }

  @Test
  void a_page_tree_hook_returns_structured_entries_without_formatting() {
    var entries = List.of(PageTreeEntry.of(0, "A *literal* title").withPageId("456"));
    var resolver =
        resolver(
            ResourceResolvers.none()
                .withPageTreeResolver(
                    request -> {
                      assertThat(request.reference()).isSameAs(PAGE_TREE);
                      assertThat(request.path()).isEqualTo(PATH);
                      return entries;
                    }));

    assertThat(resolver.pageTree(PAGE_TREE, PATH)).containsExactlyElementsOf(entries);
    assertThat(failures).isEmpty();
  }

  @Test
  void an_empty_page_tree_is_distinct_from_an_absent_or_declined_answer() {
    var none = ResourceResolvers.none();

    assertThat(resolver(none).pageTree(PAGE_TREE, PATH)).isNull();
    assertThat(resolver(none.withPageTreeResolver(request -> null)).pageTree(PAGE_TREE, PATH))
        .isNull();
    assertThat(resolver(none.withPageTreeResolver(request -> List.of())).pageTree(PAGE_TREE, PATH))
        .isEmpty();
  }

  @Test
  void an_excerpt_expands_to_the_content_of_its_definition() {
    var definition = new ExcerptDefinition("summary", List.of(Adf.paragraph("Hello")));
    var resolver = resolver(ResourceResolvers.none().withExcerptResolver(request -> definition));

    assertThat(resolver.<Object>expandExcerpt(EXCERPT, PATH, blocks -> blocks))
        .isEqualTo(definition.content());
    assertThat(
            resolver(ResourceResolvers.none())
                .<Object>expandExcerpt(EXCERPT, PATH, blocks -> blocks))
        .isNull();
  }

  private static final List<Arguments> failing_hooks =
      List.of(
          argumentSet(
              "FileResolver",
              "FileResolver",
              ResourceResolvers.none().withFileResolver(request -> fail()),
              lookup(resolver -> resolver.mediaSource(MEDIA, null, PATH))),
          argumentSet(
              "PageLinkResolver",
              "PageLinkResolver",
              ResourceResolvers.none().withPageLinkResolver(request -> fail()),
              lookup(resolver -> resolver.pageLink("12345", null, PATH))),
          argumentSet(
              "PageTreeResolver",
              "PageTreeResolver",
              ResourceResolvers.none().withPageTreeResolver(request -> fail()),
              lookup(resolver -> resolver.pageTree(PAGE_TREE, PATH))),
          argumentSet(
              "ExcerptResolver",
              "ExcerptResolver",
              ResourceResolvers.none().withExcerptResolver(request -> fail()),
              lookup(resolver -> resolver.expandExcerpt(EXCERPT, PATH, blocks -> blocks))));

  @ParameterizedTest(name = "{argumentSetName}")
  @FieldSource("failing_hooks")
  void a_failing_hook_answers_nothing_and_reports_its_name_and_source_path(
      String hook, ResourceResolvers hooks, Function<ResourceResolver, Object> lookup) {
    var resolver = resolver(hooks);

    assertThat(lookup.apply(resolver)).isNull();
    assertThat(callbacks.reasonSince(0)).isEqualTo(UnresolvedResource.Reason.CALLBACK_FAILED);
    assertThat(failures)
        .singleElement()
        .satisfies(
            diagnostic -> {
              assertThat(diagnostic.code()).isEqualTo(Diagnostic.Code.CALLBACK_FAILED);
              assertThat(diagnostic.message()).isEqualTo(hook + " failed: offline");
              assertThat(diagnostic.path()).isEqualTo(PATH);
              assertThat(diagnostic.details()).containsEntry("callback", hook);
            });

    // A failure is not an answer to reuse, so the next occurrence asks again.
    assertThat(lookup.apply(resolver)).isNull();
    assertThat(failures).hasSize(2);
  }

  @Test
  void a_failure_without_a_message_names_its_exception() {
    var resolver =
        answeringFiles(
            request -> {
              throw new IllegalStateException();
            });

    assertThat(resolver.mediaSource(MEDIA, null, PATH)).isNull();
    assertThat(failures)
        .extracting(Diagnostic::message)
        .containsExactly("FileResolver failed: java.lang.IllegalStateException");
  }

  private static <T> T fail() {
    throw new IllegalStateException("offline");
  }

  // Gives the lambda a target type inside an argument list.
  private static Function<ResourceResolver, Object> lookup(
      Function<ResourceResolver, Object> lookup) {
    return lookup;
  }
}
