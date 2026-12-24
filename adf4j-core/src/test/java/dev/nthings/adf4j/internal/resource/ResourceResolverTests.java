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
import dev.nthings.adf4j.options.PageTreeEntry;
import dev.nthings.adf4j.options.ResourceResolvers;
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
  void a_media_node_url_wins_without_calling_any_hook() {
    var resolver =
        resolver(
            ResourceResolvers.defaults()
                .withMediaResolver(
                    media -> {
                      throw new AssertionError("media hook must not run");
                    })
                .withFileResolver(
                    id -> {
                      throw new AssertionError("file hook must not run");
                    }));

    assertThat(resolver.mediaSource(externalMedia("https://cdn.example/a"), "/content/0"))
        .isEqualTo("https://cdn.example/a");
    assertThat(callbacks.failureCount()).isZero();
  }

  @Test
  void the_media_hook_wins_over_the_file_hook_and_the_inventory() {
    var entry =
        AttachmentEntry.of("abc")
            .withTitle("diagram.png")
            .withMediaType("image/png")
            .withDownloadUrl("inventory/abc.png");
    var resolver =
        resolver(
            ResourceResolvers.defaults()
                .withMediaResolver(media -> "media/" + media.id())
                .withFileResolver(id -> "file/" + id),
            entry);

    assertThat(resolver.mediaSource(media("abc", "collection"), "/content/0"))
        .isEqualTo("media/abc");
    assertThat(callbacks.failureCount()).isZero();
  }

  @Test
  void a_blank_media_hook_falls_through_to_the_file_hook() {
    var resolver =
        resolver(
            ResourceResolvers.defaults()
                .withMediaResolver(media -> "  ")
                .withFileResolver(id -> "file/" + id));

    assertThat(resolver.mediaSource(media("abc", "collection"), "/content/0"))
        .isEqualTo("file/abc");
    assertThat(callbacks.failureCount()).isZero();
  }

  @Test
  void a_declined_media_hook_falls_through_to_the_inventory_download_url() {
    var entry =
        AttachmentEntry.of("abc")
            .withTitle("diagram.png")
            .withMediaType("image/png")
            .withDownloadUrl("inventory/abc.png");
    var resolver = resolver(ResourceResolvers.defaults().withMediaResolver(media -> null), entry);

    assertThat(resolver.mediaSource(media("abc", "collection"), "/content/0"))
        .isEqualTo("inventory/abc.png");
    assertThat(callbacks.failureCount()).isZero();
  }

  @Test
  void failing_media_and_file_hooks_keep_their_failures_when_the_inventory_rescues_the_url() {
    var entry =
        AttachmentEntry.of("abc")
            .withTitle("diagram.png")
            .withMediaType("image/png")
            .withDownloadUrl("inventory/abc.png");
    var resolver =
        resolver(
            ResourceResolvers.defaults()
                .withMediaResolver(
                    media -> {
                      throw new IllegalStateException("media offline");
                    })
                .withFileResolver(
                    id -> {
                      throw new IllegalStateException("file offline");
                    }),
            entry);

    assertThat(resolver.mediaSource(media("abc", "collection"), "/content/0"))
        .isEqualTo("inventory/abc.png");
    assertThat(callbacks.failureCount()).isEqualTo(2);
    assertThat(callbacks.reasonSince(0)).isEqualTo(UnresolvedResource.Reason.CALLBACK_FAILED);
    assertThat(failures)
        .extracting(Diagnostic::message)
        .containsExactly(
            "MediaResolver failed: media offline", "FileResolver failed: file offline");
    assertThat(failures)
        .allSatisfy(
            diagnostic -> {
              assertThat(diagnostic.code()).isEqualTo(Diagnostic.Code.CALLBACK_FAILED);
              assertThat(diagnostic.path()).isEqualTo("/content/0");
            });
    assertThat(failures)
        .extracting(diagnostic -> diagnostic.details().get("callback"))
        .containsExactly("MediaResolver", "FileResolver");
  }

  @Test
  void media_without_any_source_is_null_and_has_no_answer() {
    var resolver = resolver(ResourceResolvers.defaults());

    assertThat(resolver.mediaSource(media("abc", "collection"), "/content/0")).isNull();
    assertThat(callbacks.reasonSince(0)).isEqualTo(UnresolvedResource.Reason.NO_ANSWER);
  }

  @Test
  void unknown_and_empty_inventories_both_leave_media_without_a_download_url() {
    var unknown =
        new ResourceResolver(
            ResourceResolvers.defaults(), AttachmentInventory.from(null), callbacks);
    var empty =
        new ResourceResolver(
            ResourceResolvers.defaults(), AttachmentInventory.from(List.of()), callbacks);

    assertThat(unknown.mediaSource(media("abc", "collection"), "/content/0")).isNull();
    assertThat(empty.mediaSource(media("abc", "collection"), "/content/0")).isNull();
  }

  @Test
  void an_attachment_hook_wins_over_the_file_hook_and_the_download_url() {
    var entry =
        AttachmentEntry.of("file-1")
            .withTitle("guide.pdf")
            .withMediaType("application/pdf")
            .withDownloadUrl("inventory/guide.pdf");
    var resolver =
        resolver(
            ResourceResolvers.defaults()
                .withAttachmentResolver(reference -> "attachment/" + reference.fileId())
                .withFileResolver(id -> "file/" + id),
            entry);

    assertThat(resolver.attachmentSource(AttachmentReferenceRecord.of(entry), "/content/0"))
        .isEqualTo("attachment/file-1");
    assertThat(callbacks.failureCount()).isZero();
  }

  @Test
  void a_blank_attachment_hook_falls_through_to_the_file_hook() {
    var entry =
        AttachmentEntry.of("file-1")
            .withTitle("guide.pdf")
            .withMediaType("application/pdf")
            .withDownloadUrl("inventory/guide.pdf");
    var resolver =
        resolver(
            ResourceResolvers.defaults()
                .withAttachmentResolver(reference -> " ")
                .withFileResolver(id -> "file/" + id),
            entry);

    assertThat(resolver.attachmentSource(AttachmentReferenceRecord.of(entry), "/content/0"))
        .isEqualTo("file/file-1");
  }

  @Test
  void a_declined_attachment_hook_falls_through_to_the_download_url() {
    var entry =
        AttachmentEntry.of("file-1")
            .withTitle("guide.pdf")
            .withMediaType("application/pdf")
            .withDownloadUrl("inventory/guide.pdf");
    var resolver = resolver(ResourceResolvers.defaults().withAttachmentResolver(reference -> null));

    assertThat(resolver.attachmentSource(AttachmentReferenceRecord.of(entry), "/content/0"))
        .isEqualTo("inventory/guide.pdf");
  }

  @Test
  void failing_attachment_and_file_hooks_keep_their_failures_when_the_download_url_rescues_it() {
    var entry =
        AttachmentEntry.of("file-1")
            .withTitle("guide.pdf")
            .withMediaType("application/pdf")
            .withDownloadUrl("inventory/guide.pdf");
    var resolver =
        resolver(
            ResourceResolvers.defaults()
                .withAttachmentResolver(
                    reference -> {
                      throw new IllegalStateException("attachment offline");
                    })
                .withFileResolver(
                    id -> {
                      throw new IllegalStateException("file offline");
                    }),
            entry);

    assertThat(resolver.attachmentSource(AttachmentReferenceRecord.of(entry), "/content/0"))
        .isEqualTo("inventory/guide.pdf");
    assertThat(callbacks.failureCount()).isEqualTo(2);
    assertThat(callbacks.reasonSince(0)).isEqualTo(UnresolvedResource.Reason.CALLBACK_FAILED);
    assertThat(failures)
        .extracting(Diagnostic::message)
        .containsExactly(
            "AttachmentResolver failed: attachment offline", "FileResolver failed: file offline");
  }

  @Test
  void an_attachment_without_any_source_is_null_and_has_no_answer() {
    var entry =
        AttachmentEntry.of("file-1").withTitle("guide.pdf").withMediaType("application/pdf");
    var resolver = resolver(ResourceResolvers.defaults());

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
    var resolver = resolver(ResourceResolvers.defaults());

    assertThat(resolver.attachmentSource(AttachmentReferenceRecord.of(entry), "/content/0"))
        .isNull();
  }

  @Test
  void page_href_rewrites_page_links_and_keeps_other_urls() {
    var resolver =
        resolver(
            ResourceResolvers.defaults().withPageLinkResolver(pageNodeId -> "pages/" + pageNodeId));

    assertThat(resolver.linkedPageId(PAGE_URL, Attributes.empty())).isEqualTo("12345");
    assertThat(resolver.pageHref(PAGE_URL, Attributes.empty(), "/content/0"))
        .isEqualTo("pages/12345");
    assertThat(resolver.pageHref("https://example.com/docs", Attributes.empty(), "/content/0"))
        .isEqualTo("https://example.com/docs");
    assertThat(callbacks.failureCount()).isZero();
  }

  @Test
  void page_href_without_a_resolver_returns_the_original_and_calls_nothing() {
    var resolver = resolver(ResourceResolvers.defaults());

    assertThat(resolver.linkedPageId(PAGE_URL, Attributes.empty())).isNull();
    assertThat(resolver.pageHref(PAGE_URL, Attributes.empty(), "/content/0")).isEqualTo(PAGE_URL);
    assertThat(callbacks.failureCount()).isZero();
  }

  @Test
  void a_blank_or_absent_page_id_does_not_call_the_page_hook() {
    var resolver =
        resolver(
            ResourceResolvers.defaults()
                .withPageLinkResolver(
                    pageNodeId -> {
                      throw new AssertionError("page hook must not run");
                    }));

    assertThat(resolver.pageId(null, "/content/0")).isNull();
    assertThat(resolver.pageId("  ", "/content/0")).isNull();
    assertThat(resolver.pageId("", "/content/0")).isNull();
    assertThat(callbacks.failureCount()).isZero();
  }

  @Test
  void a_failing_page_hook_keeps_the_original_href_and_records_the_failure() {
    var resolver =
        resolver(
            ResourceResolvers.defaults()
                .withPageLinkResolver(
                    pageNodeId -> {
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
    var resolver = resolver(ResourceResolvers.defaults().withPageLinkResolver(pageNodeId -> null));

    assertThat(resolver.pageId("12345", "/content/0")).isNull();
    assertThat(callbacks.reasonSince(0)).isEqualTo(UnresolvedResource.Reason.NO_ANSWER);
  }

  @Test
  void a_page_tree_hook_returns_structured_entries_without_formatting() {
    var reference = new PageTreeReference(PageTreeMacro.PAGETREE, "12345", Map.of());
    var entries = List.of(new PageTreeEntry(0, "A *literal* title", "456"));
    var resolver =
        resolver(
            ResourceResolvers.defaults()
                .withPageTreeResolver(
                    request -> {
                      assertThat(request).isSameAs(reference);
                      return entries;
                    }));

    assertThat(resolver.pageTree(reference, "/content/0")).containsExactlyElementsOf(entries);
    assertThat(failures).isEmpty();
  }

  @Test
  void an_empty_page_tree_is_distinct_from_an_absent_or_declined_answer() {
    var reference = new PageTreeReference(PageTreeMacro.PAGETREE, null, Map.of());

    assertThat(resolver(ResourceResolvers.defaults()).pageTree(reference, "/content/0")).isNull();
    assertThat(
            resolver(ResourceResolvers.defaults().withPageTreeResolver(request -> null))
                .pageTree(reference, "/content/0"))
        .isNull();
    assertThat(
            resolver(ResourceResolvers.defaults().withPageTreeResolver(request -> List.of()))
                .pageTree(reference, "/content/0"))
        .isEmpty();
    assertThat(failures).isEmpty();
  }

  @Test
  void a_page_tree_failure_keeps_its_callback_name_and_source_path() {
    var reference = new PageTreeReference(PageTreeMacro.PAGETREE, null, Map.of());
    var resolver =
        resolver(
            ResourceResolvers.defaults()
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

    assertThat(resolver(ResourceResolvers.defaults()).excerptContent(reference, "/content/0"))
        .isNull();
    assertThat(
            resolver(ResourceResolvers.defaults().withExcerptContentResolver(req -> definition))
                .excerptContent(reference, "/content/0"))
        .isSameAs(definition);

    var failing =
        resolver(
            ResourceResolvers.defaults()
                .withExcerptContentResolver(
                    req -> {
                      throw new IllegalStateException("store down");
                    }));
    assertThat(failing.excerptContent(reference, "/content/2")).isNull();
    assertThat(callbacks.reasonSince(0)).isEqualTo(UnresolvedResource.Reason.CALLBACK_FAILED);
    assertThat(failures)
        .singleElement()
        .satisfies(
            diagnostic -> {
              assertThat(diagnostic.message())
                  .isEqualTo("ExcerptContentResolver failed: store down");
              assertThat(diagnostic.path()).isEqualTo("/content/2");
              assertThat(diagnostic.details()).containsEntry("callback", "ExcerptContentResolver");
            });
  }
}
