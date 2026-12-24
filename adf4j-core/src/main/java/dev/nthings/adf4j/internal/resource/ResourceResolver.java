package dev.nthings.adf4j.internal.resource;

import dev.nthings.adf4j.ast.AdfBlock;
import dev.nthings.adf4j.ast.AdfMedia;
import dev.nthings.adf4j.ast.Attributes;
import dev.nthings.adf4j.internal.AttachmentReferenceRecord;
import dev.nthings.adf4j.internal.ConfluenceSupport;
import dev.nthings.adf4j.internal.Requests;
import dev.nthings.adf4j.internal.Strings;
import dev.nthings.adf4j.metadata.AttachmentReference;
import dev.nthings.adf4j.metadata.ExcerptDefinition;
import dev.nthings.adf4j.metadata.ExcerptIncludeReference;
import dev.nthings.adf4j.metadata.PageTreeReference;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.PageTreeEntry;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/// Caller-owned destinations, page hierarchies, and AST excerpts, with no output formatting.
/// A `null` answer leaves the fallback to the renderer. One instance per render: it memoizes
/// excerpt answers and tracks excerpts being expanded.
public final class ResourceResolver {
  private static final int MAX_EXCERPT_DEPTH = 8;

  // The depth limit alone lets a few pages that include each other expand exponentially.
  private static final int MAX_NESTED_EXCERPTS = 1_000;

  /// Identifies an excerpt regardless of the including macro's parameters.
  private record ExcerptKey(String page, @Nullable String excerptName) {}

  private final ResourceResolvers hooks;
  private final CallbackTracker callbacks;
  private final Map<ExcerptIncludeReference, Optional<ExcerptDefinition>> excerpts =
      new HashMap<>();
  private final Set<ExcerptKey> expanding = new HashSet<>();
  private int nestedExcerpts;

  public ResourceResolver(ResourceResolvers hooks, CallbackTracker callbacks) {
    this.hooks = Objects.requireNonNull(hooks, "hooks");
    this.callbacks = Objects.requireNonNull(callbacks, "callbacks");
  }

  /// Resolved destination for an internal page href; the original href if there is no
  /// `PageLinkResolver`, it is not a page reference, or the resolver declines.
  public String pageHref(String href, Attributes attrs, String path) {
    var resolved = pageLink(linkedPageId(href, attrs), href, path);
    return resolved == null ? href : resolved;
  }

  /// Page node id {@link #pageHref} looks up, or `null`. Calls no hook; safe for comparing links.
  public @Nullable String linkedPageId(String href, Attributes attrs) {
    return hooks.pageLinkResolver() == null ? null : ConfluenceSupport.pageNodeId(href, attrs);
  }

  /// Resolver destination for a page node id, which the document links with `href` if it has one;
  /// `null` when absent or declined.
  public @Nullable String pageLink(@Nullable String pageId, @Nullable String href, String path) {
    var resolver = hooks.pageLinkResolver();
    if (resolver == null || pageId == null || pageId.isBlank()) {
      return null;
    }
    var request = new Requests.PageLink(pageId, href, path);
    return nonBlank("PageLinkResolver", path, () -> resolver.resolve(request));
  }

  /// Page hierarchy entries, or `null` when absent or declined. An empty list is a resolved,
  /// empty hierarchy rather than a missing answer.
  public @Nullable List<PageTreeEntry> pageTree(PageTreeReference reference, String path) {
    var resolver = hooks.pageTreeResolver();
    if (resolver == null) {
      return null;
    }
    var request = new Requests.PageTree(reference, path);
    return callbacks.call(
        "PageTreeResolver",
        path,
        () -> {
          var entries = resolver.resolve(request);
          // The copy rejects a null entry here, where it counts as a failure of the callback.
          return entries == null ? null : List.copyOf(entries);
        });
  }

  // The excerpt an include embeds, or `null` when absent or declined. Answers are memoized per
  // render; a failed call is not, and each occurrence reports its own failure.
  private @Nullable ExcerptDefinition excerpt(ExcerptIncludeReference reference, String path) {
    var resolver = hooks.excerptResolver();
    if (resolver == null) {
      return null;
    }
    var answer = excerpts.get(reference);
    if (answer == null) {
      var request = new Requests.Excerpt(reference, path);
      answer =
          callbacks.call(
              "ExcerptResolver", path, () -> Optional.ofNullable(resolver.resolve(request)));
      if (answer == null) {
        return null;
      }
      excerpts.put(reference, answer);
    }
    return answer.orElse(null);
  }

  /// Resolves an excerpt's AST and renders it with `render`. Returns `null` without calling the
  /// hook on a cycle or at a nesting limit, and when content is absent or declined; the
  /// renderer then uses its fallback. Empty content calls `render(List.of())` and suppresses the
  /// macro instead of leaving a placeholder.
  public <T> @Nullable T expandExcerpt(
      ExcerptIncludeReference reference, String path, Function<List<AdfBlock>, T> render) {
    var key = new ExcerptKey(reference.page(), reference.excerptName());
    if (expanding.contains(key)
        || expanding.size() >= MAX_EXCERPT_DEPTH
        || (!expanding.isEmpty() && ++nestedExcerpts > MAX_NESTED_EXCERPTS)) {
      return null;
    }
    var excerpt = excerpt(reference, path);
    if (excerpt == null) {
      return null;
    }
    expanding.add(key);
    try {
      return render.apply(excerpt.content());
    } finally {
      expanding.remove(key);
    }
  }

  /// Media destination: the node's own URL, then the file hook, then the download URL of
  /// `attachment`, its inventory entry. `null` when none answers. A node without a file id names no
  /// file, so nothing is asked.
  public @Nullable String mediaSource(
      AdfMedia media, @Nullable AttachmentEntry attachment, String path) {
    var url = Strings.firstNonBlank(media.url());
    var id = Strings.trimToNull(media.id());
    if (url != null || id == null) {
      return url;
    }
    return file(
        attachment == null
            ? new Requests.File(id, media, null, path)
            : new Requests.File(
                attachment.fileId(), media, AttachmentReferenceRecord.of(attachment), path));
  }

  /// Attachment destination: the file hook, then the reference's inventory download URL. `null`
  /// when none answers.
  public @Nullable String attachmentSource(AttachmentReference reference, String path) {
    return file(new Requests.File(reference.fileId(), null, reference, path));
  }

  private @Nullable String file(Requests.File request) {
    var resolver = hooks.fileResolver();
    var resolved =
        resolver == null
            ? null
            : nonBlank("FileResolver", request.path(), () -> resolver.resolve(request));
    var attachment = request.attachment();
    return resolved != null || attachment == null
        ? resolved
        : Strings.firstNonBlank(attachment.downloadUrl());
  }

  private @Nullable String nonBlank(String hook, String path, Supplier<@Nullable String> callback) {
    return Strings.firstNonBlank(callbacks.call(hook, path, callback));
  }
}
