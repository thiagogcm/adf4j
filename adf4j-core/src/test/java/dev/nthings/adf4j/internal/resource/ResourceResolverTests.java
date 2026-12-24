package dev.nthings.adf4j.internal.resource;

import static dev.nthings.adf4j.ast.Adf.externalMedia;
import static dev.nthings.adf4j.ast.Adf.media;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.ast.Adf;
import dev.nthings.adf4j.ast.Attributes;
import dev.nthings.adf4j.internal.AttachmentInventory;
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
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ResourceResolverTests {

  private static final String PAGE_URL = "https://example.atlassian.net/wiki/spaces/OF/pages/12345";

  private final List<Diagnostic> failures = new ArrayList<>();
  private final CallbackTracker callbacks = new CallbackTracker(failures::add);

  private ResourceResolver resolver(ResourceResolvers hooks, AttachmentEntry... attachments) {
    return new ResourceResolver(
        hooks, AttachmentInventory.from(Arrays.asList(attachments)), callbacks);
  }

  @Test
  void a_media_node_url_wins_without_calling_the_file_hook() {
    var resolver =
        resolver(
            ResourceResolvers.none()
                .withFileResolver(
                    request -> {
                      throw new AssertionError("file hook must not run");
                    }));

    assertThat(resolver.mediaSource(externalMedia("https://cdn.example/a"), "/content/0"))
        .isEqualTo("https://cdn.example/a");
    assertThat(callbacks.failureCount()).isZero();
  }

  @Test
  void a_media_node_without_a_file_id_does_not_call_the_file_hook() {
    var resolver =
        resolver(
            ResourceResolvers.none()
                .withFileResolver(
                    request -> {
                      throw new AssertionError("file hook must not run");
                    }));

    assertThat(resolver.mediaSource(media(" ", "collection"), "/content/0")).isNull();
    assertThat(callbacks.failureCount()).isZero();
  }

  @Test
  void the_file_hook_wins_over_the_inventory_for_media() {
    var requests = new ArrayList<FileRequest>();
    var entry =
        AttachmentEntry.of("abc")
            .withTitle("diagram.png")
            .withMediaType("image/png")
            .withDownloadUrl("inventory/abc.png");
    var resolver =
        resolver(
            ResourceResolvers.none()
                .withFileResolver(
                    request -> {
                      requests.add(request);
                      return "file/" + request.fileId();
                    }),
            entry);
    var media = media("abc", "collection");

    assertThat(resolver.mediaSource(media, "/content/0")).isEqualTo("file/abc");
    assertThat(callbacks.failureCount()).isZero();
    assertThat(requests)
        .singleElement()
        .satisfies(
            request -> {
              assertThat(request.media()).isSameAs(media);
              assertThat(request.attachment()).isEqualTo(AttachmentReferenceRecord.of(entry));
              assertThat(request.path()).isEqualTo("/content/0");
            });
  }

  @Test
  void the_file_hook_sees_the_media_type_that_the_title_implies() {
    var requests = new ArrayList<FileRequest>();
    var resolver =
        resolver(
            ResourceResolvers.none()
                .withFileResolver(
                    request -> {
                      requests.add(request);
                      return null;
                    }),
            AttachmentEntry.of("abc").withTitle("diagram.png"));

    resolver.mediaSource(media("abc", "collection"), "/content/0");

    assertThat(requests)
        .singleElement()
        .satisfies(request -> assertThat(request.attachment().mediaType()).isEqualTo("image/png"));
  }

  @Test
  void a_failure_without_a_message_names_its_exception() {
    var resolver =
        resolver(
            ResourceResolvers.none()
                .withFileResolver(
                    request -> {
                      throw new IllegalStateException();
                    }));

    assertThat(resolver.mediaSource(media("abc", "collection"), "/content/0")).isNull();
    assertThat(failures)
        .extracting(Diagnostic::message)
        .containsExactly("FileResolver failed: java.lang.IllegalStateException");
  }

  @Test
  void a_media_file_outside_the_inventory_has_no_attachment() {
    var requests = new ArrayList<FileRequest>();
    var resolver =
        resolver(
            ResourceResolvers.none()
                .withFileResolver(
                    request -> {
                      requests.add(request);
                      return null;
                    }));

    assertThat(resolver.mediaSource(media("abc", "collection"), "/content/0")).isNull();
    assertThat(requests).singleElement().extracting(FileRequest::attachment).isNull();
  }

  @Test
  void a_blank_file_hook_falls_through_to_the_inventory_download_url() {
    var entry =
        AttachmentEntry.of("abc")
            .withTitle("diagram.png")
            .withMediaType("image/png")
            .withDownloadUrl("inventory/abc.png");
    var resolver = resolver(ResourceResolvers.none().withFileResolver(request -> "  "), entry);

    assertThat(resolver.mediaSource(media("abc", "collection"), "/content/0"))
        .isEqualTo("inventory/abc.png");
    assertThat(callbacks.failureCount()).isZero();
  }

  @Test
  void a_failing_file_hook_keeps_its_failure_when_the_inventory_rescues_the_url() {
    var entry =
        AttachmentEntry.of("abc")
            .withTitle("diagram.png")
            .withMediaType("image/png")
            .withDownloadUrl("inventory/abc.png");
    var resolver =
        resolver(
            ResourceResolvers.none()
                .withFileResolver(
                    request -> {
                      throw new IllegalStateException("file offline");
                    }),
            entry);

    assertThat(resolver.mediaSource(media("abc", "collection"), "/content/0"))
        .isEqualTo("inventory/abc.png");
    assertThat(callbacks.reasonSince(0)).isEqualTo(UnresolvedResource.Reason.CALLBACK_FAILED);
    assertThat(failures)
        .singleElement()
        .satisfies(
            diagnostic -> {
              assertThat(diagnostic.code()).isEqualTo(Diagnostic.Code.CALLBACK_FAILED);
              assertThat(diagnostic.message()).isEqualTo("FileResolver failed: file offline");
              assertThat(diagnostic.path()).isEqualTo("/content/0");
              assertThat(diagnostic.details()).containsEntry("callback", "FileResolver");
            });
  }

  @Test
  void media_without_any_source_is_null_and_has_no_answer() {
    var resolver = resolver(ResourceResolvers.none());

    assertThat(resolver.mediaSource(media("abc", "collection"), "/content/0")).isNull();
    assertThat(callbacks.reasonSince(0)).isEqualTo(UnresolvedResource.Reason.NO_ANSWER);
  }

  @Test
  void unknown_and_empty_inventories_both_leave_media_without_a_download_url() {
    var unknown =
        new ResourceResolver(ResourceResolvers.none(), AttachmentInventory.from(null), callbacks);
    var empty =
        new ResourceResolver(
            ResourceResolvers.none(), AttachmentInventory.from(List.of()), callbacks);

    assertThat(unknown.mediaSource(media("abc", "collection"), "/content/0")).isNull();
    assertThat(empty.mediaSource(media("abc", "collection"), "/content/0")).isNull();
  }

  @Test
  void the_file_hook_wins_over_the_download_url_for_an_attachment() {
    var requests = new ArrayList<FileRequest>();
    var entry =
        AttachmentEntry.of("file-1")
            .withTitle("guide.pdf")
            .withMediaType("application/pdf")
            .withDownloadUrl("inventory/guide.pdf");
    var resolver =
        resolver(
            ResourceResolvers.none()
                .withFileResolver(
                    request -> {
                      requests.add(request);
                      return "file/" + request.fileId();
                    }));
    var reference = AttachmentReferenceRecord.of(entry);

    assertThat(resolver.attachmentSource(reference, "/content/0")).isEqualTo("file/file-1");
    assertThat(callbacks.failureCount()).isZero();
    assertThat(requests)
        .singleElement()
        .satisfies(
            request -> {
              assertThat(request.media()).isNull();
              assertThat(request.attachment()).isEqualTo(reference);
              assertThat(request.path()).isEqualTo("/content/0");
            });
  }

  @Test
  void a_declined_file_hook_falls_through_to_the_download_url() {
    var entry =
        AttachmentEntry.of("file-1")
            .withTitle("guide.pdf")
            .withMediaType("application/pdf")
            .withDownloadUrl("inventory/guide.pdf");
    var resolver = resolver(ResourceResolvers.none().withFileResolver(request -> null));

    assertThat(resolver.attachmentSource(AttachmentReferenceRecord.of(entry), "/content/0"))
        .isEqualTo("inventory/guide.pdf");
  }

  @Test
  void an_attachment_without_any_source_is_null_and_has_no_answer() {
    var entry =
        AttachmentEntry.of("file-1").withTitle("guide.pdf").withMediaType("application/pdf");
    var resolver = resolver(ResourceResolvers.none());

    assertThat(resolver.attachmentSource(AttachmentReferenceRecord.of(entry), "/content/0"))
        .isNull();
    assertThat(callbacks.reasonSince(0)).isEqualTo(UnresolvedResource.Reason.NO_ANSWER);
  }

  @Test
  void a_blank_download_url_is_not_a_source() {
    var entry =
        AttachmentEntry.of("file-1")
            .withTitle("guide.pdf")
            .withMediaType("application/pdf")
            .withDownloadUrl("  ");
    var resolver = resolver(ResourceResolvers.none());

    assertThat(resolver.attachmentSource(AttachmentReferenceRecord.of(entry), "/content/0"))
        .isNull();
  }

  @Test
  void page_href_rewrites_page_links_and_keeps_other_urls() {
    var resolver =
        resolver(ResourceResolvers.none().withPageLinkResolver(link -> "pages/" + link.pageId()));

    assertThat(resolver.linkedPageId(PAGE_URL, Attributes.empty())).isEqualTo("12345");
    assertThat(resolver.pageHref(PAGE_URL, Attributes.empty(), "/content/0"))
        .isEqualTo("pages/12345");
    assertThat(resolver.pageHref("https://example.com/docs", Attributes.empty(), "/content/0"))
        .isEqualTo("https://example.com/docs");
    assertThat(callbacks.failureCount()).isZero();
  }

  @Test
  void page_href_without_a_resolver_returns_the_original_and_calls_nothing() {
    var resolver = resolver(ResourceResolvers.none());

    assertThat(resolver.linkedPageId(PAGE_URL, Attributes.empty())).isNull();
    assertThat(resolver.pageHref(PAGE_URL, Attributes.empty(), "/content/0")).isEqualTo(PAGE_URL);
    assertThat(callbacks.failureCount()).isZero();
  }

  @Test
  void a_blank_or_absent_page_id_does_not_call_the_page_hook() {
    var resolver =
        resolver(
            ResourceResolvers.none()
                .withPageLinkResolver(
                    link -> {
                      throw new AssertionError("page hook must not run");
                    }));

    assertThat(resolver.pageLink(null, null, "/content/0")).isNull();
    assertThat(resolver.pageLink("  ", null, "/content/0")).isNull();
    assertThat(resolver.pageLink("", null, "/content/0")).isNull();
    assertThat(callbacks.failureCount()).isZero();
  }

  @Test
  void a_failing_page_hook_keeps_the_original_href_and_records_the_failure() {
    var resolver =
        resolver(
            ResourceResolvers.none()
                .withPageLinkResolver(
                    link -> {
                      throw new IllegalStateException("page offline");
                    }));

    assertThat(resolver.pageHref(PAGE_URL, Attributes.empty(), "/content/0")).isEqualTo(PAGE_URL);
    assertThat(callbacks.failureCount()).isOne();
    assertThat(callbacks.reasonSince(0)).isEqualTo(UnresolvedResource.Reason.CALLBACK_FAILED);
    assertThat(failures)
        .singleElement()
        .satisfies(
            diagnostic -> {
              assertThat(diagnostic.code()).isEqualTo(Diagnostic.Code.CALLBACK_FAILED);
              assertThat(diagnostic.message()).isEqualTo("PageLinkResolver failed: page offline");
              assertThat(diagnostic.path()).isEqualTo("/content/0");
              assertThat(diagnostic.details()).containsEntry("callback", "PageLinkResolver");
            });
  }

  @Test
  void a_declined_page_hook_has_no_answer() {
    var resolver = resolver(ResourceResolvers.none().withPageLinkResolver(link -> null));

    assertThat(resolver.pageLink("12345", null, "/content/0")).isNull();
    assertThat(callbacks.reasonSince(0)).isEqualTo(UnresolvedResource.Reason.NO_ANSWER);
  }

  @Test
  void a_page_tree_hook_returns_structured_entries_without_formatting() {
    var reference = new PageTreeReference(PageTreeMacro.PAGETREE, "12345", Map.of());
    var entries = List.of(PageTreeEntry.of(0, "A *literal* title").withPageId("456"));
    var resolver =
        resolver(
            ResourceResolvers.none()
                .withPageTreeResolver(
                    request -> {
                      assertThat(request.reference()).isSameAs(reference);
                      assertThat(request.path()).isEqualTo("/content/0");
                      return entries;
                    }));

    assertThat(resolver.pageTree(reference, "/content/0")).containsExactlyElementsOf(entries);
    assertThat(failures).isEmpty();
  }

  @Test
  void an_empty_page_tree_is_distinct_from_an_absent_or_declined_answer() {
    var reference = new PageTreeReference(PageTreeMacro.PAGETREE, null, Map.of());

    assertThat(resolver(ResourceResolvers.none()).pageTree(reference, "/content/0")).isNull();
    assertThat(
            resolver(ResourceResolvers.none().withPageTreeResolver(request -> null))
                .pageTree(reference, "/content/0"))
        .isNull();
    assertThat(
            resolver(ResourceResolvers.none().withPageTreeResolver(request -> List.of()))
                .pageTree(reference, "/content/0"))
        .isEmpty();
    assertThat(failures).isEmpty();
  }

  @Test
  void a_page_tree_failure_keeps_its_callback_name_and_source_path() {
    var reference = new PageTreeReference(PageTreeMacro.PAGETREE, null, Map.of());
    var resolver =
        resolver(
            ResourceResolvers.none()
                .withPageTreeResolver(
                    request -> {
                      throw new IllegalStateException("hierarchy offline");
                    }));

    assertThat(resolver.pageTree(reference, "/content/3")).isNull();
    assertThat(callbacks.reasonSince(0)).isEqualTo(UnresolvedResource.Reason.CALLBACK_FAILED);
    assertThat(failures)
        .singleElement()
        .satisfies(
            diagnostic -> {
              assertThat(diagnostic.message())
                  .isEqualTo("PageTreeResolver failed: hierarchy offline");
              assertThat(diagnostic.path()).isEqualTo("/content/3");
              assertThat(diagnostic.details()).containsEntry("callback", "PageTreeResolver");
            });
  }

  @Test
  void excerpt_content_hook_returns_ast_definition_and_guards_failures() {
    var reference = new ExcerptIncludeReference("Overview", "summary", Map.of());
    var definition = new ExcerptDefinition("summary", List.of(Adf.paragraph("Hello")));

    assertThat(resolver(ResourceResolvers.none()).excerpt(reference, "/content/0")).isNull();
    assertThat(
            resolver(ResourceResolvers.none().withExcerptResolver(request -> definition))
                .excerpt(reference, "/content/0"))
        .isSameAs(definition);

    var failing =
        resolver(
            ResourceResolvers.none()
                .withExcerptResolver(
                    request -> {
                      throw new IllegalStateException("store down");
                    }));
    assertThat(failing.excerpt(reference, "/content/2")).isNull();
    assertThat(callbacks.reasonSince(0)).isEqualTo(UnresolvedResource.Reason.CALLBACK_FAILED);
    assertThat(failures)
        .singleElement()
        .satisfies(
            diagnostic -> {
              assertThat(diagnostic.message()).isEqualTo("ExcerptResolver failed: store down");
              assertThat(diagnostic.path()).isEqualTo("/content/2");
              assertThat(diagnostic.details()).containsEntry("callback", "ExcerptResolver");
            });
  }
}
