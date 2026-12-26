package dev.nthings.adf4j.internal.resource;

import dev.nthings.adf4j.ast.AdfBlock;
import dev.nthings.adf4j.ast.AdfCard;
import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.ast.AdfMedia;
import dev.nthings.adf4j.ast.Attributes;
import dev.nthings.adf4j.internal.AttachmentReferenceRecord;
import dev.nthings.adf4j.internal.ConfluenceSupport;
import dev.nthings.adf4j.internal.LinkedPage;
import dev.nthings.adf4j.internal.LinkedPage.ById;
import dev.nthings.adf4j.internal.LinkedPage.ByTitle;
import dev.nthings.adf4j.internal.Requests;
import dev.nthings.adf4j.internal.Strings;
import dev.nthings.adf4j.metadata.AttachmentReference;
import dev.nthings.adf4j.metadata.ExcerptDefinition;
import dev.nthings.adf4j.metadata.ExcerptIncludeReference;
import dev.nthings.adf4j.metadata.PageTreeReference;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.options.PageLink;
import dev.nthings.adf4j.options.PageTreeEntry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/// Caller-owned destinations, page hierarchies, and AST excerpts, with no output formatting.
/// A `null` answer leaves the fallback to the renderer. One instance per render: it memoizes the
/// answers for excerpts and cards, and tracks the content from elsewhere that is being expanded.
public final class ResourceResolver {
  private static final int MAX_EXPANSION_DEPTH = 8;

  // The depth limit alone lets a few pages that include each other expand exponentially.
  private static final int MAX_NESTED_EXPANSIONS = 1_000;

  /// Identifies an excerpt regardless of the including macro's parameters.
  private record ExcerptKey(String page, @Nullable String excerptName) {}

  /// A card at one place. All the cards of an included excerpt have the same path.
  private record CardKey(LinkedPage page, String url, String path) {}

  private final ResourceResolvers hooks;
  private final CallbackTracker callbacks;
  private final DocumentContext context;
  private final Map<ExcerptIncludeReference, Optional<ExcerptDefinition>> excerpts =
      new HashMap<>();
  private final Map<CardKey, Optional<PageLink>> cardLinks = new HashMap<>();
  // What surrounds the current place: the document, then the excerpts, by key, and the documents
  // that it includes.
  private final List<Object> expanding = new ArrayList<>();
  private int nestedExpansions;

  /// `context` describes `document`, which this instance renders, to the hooks.
  public ResourceResolver(
      ResourceResolvers hooks,
      CallbackTracker callbacks,
      AdfDocument document,
      DocumentContext context) {
    this.hooks = Objects.requireNonNull(hooks, "hooks");
    this.callbacks = Objects.requireNonNull(callbacks, "callbacks");
    this.context = Objects.requireNonNull(context, "context");
    expanding.add(document);
  }

  /// The caller's description of the document that this instance renders.
  public DocumentContext context() {
    return context;
  }

  /// The page to look up for a link, or `null`. Calls no hook; safe for comparing links.
  public @Nullable LinkedPage linkedPage(String href, Attributes attrs) {
    return hooks.pageLinkResolver() == null ? null : ConfluenceSupport.linkedPage(href, attrs);
  }

  /// Resolver destination for a page, which the document links with `href` if it has one; `null`
  /// when absent or declined.
  public @Nullable String pageUrl(@Nullable LinkedPage page, @Nullable String href, String path) {
    var link = page == null ? null : pageLink(page, href, path);
    return link == null ? null : link.url();
  }

  /// Resolved destination and title of a card, fetched with a single page lookup.
  public record ResolvedCard(@Nullable String url, @Nullable String title) {}

  /// Where `card` leads and what it is called, resolved once.
  public ResolvedCard resolveCard(AdfCard card, String path) {
    var link = cardLink(card, path);
    return new ResolvedCard(
        Strings.firstNonBlank(link == null ? null : link.url(), card.url()),
        Strings.firstNonBlank(link == null ? null : link.title(), card.title()));
  }

  /// Where `card` leads: the resolver destination of its page, else its own URL. `null` for a card
  /// without one.
  public @Nullable String cardUrl(AdfCard card, String path) {
    return resolveCard(card, path).url();
  }

  /// What `card` is called: the resolver title of its page, else its own. `null` when neither has
  /// one.
  public @Nullable String cardTitle(AdfCard card, String path) {
    return resolveCard(card, path).title();
  }

  // Asked once: the outline needs the titles of the cards in headings before the renderer does.
  private @Nullable PageLink cardLink(AdfCard card, String path) {
    var url = card.url();
    if (url == null) {
      return null;
    }
    var page = linkedPage(url, card.attrs());
    if (page == null) {
      return null;
    }
    var key = new CardKey(page, url, path);
    var answer = cardLinks.get(key);
    if (answer == null) {
      answer = Optional.ofNullable(pageLink(page, url, path));
      cardLinks.put(key, answer);
    }
    return answer.orElse(null);
  }

  private @Nullable PageLink pageLink(LinkedPage page, @Nullable String href, String path) {
    var resolver = hooks.pageLinkResolver();
    if (resolver == null) {
      return null;
    }
    var id =
        switch (page) {
          case ById(var known) -> known;
          case ByTitle titled -> pageId(titled, path);
        };
    if (id == null) {
      return null;
    }
    var request = new Requests.PageLink(id, href, path, context);
    return callbacks.call("PageLinkResolver", path, () -> resolver.resolve(request));
  }

  private @Nullable String pageId(ByTitle page, String path) {
    var resolver = hooks.pageIdResolver();
    if (resolver == null) {
      return null;
    }
    var request = new Requests.PageId(page.spaceKey(), page.title(), page.url(), path, context);
    return Strings.trimToNull(
        callbacks.call("PageIdResolver", path, () -> resolver.resolve(request)));
  }

  /// Page hierarchy entries, or `null` when absent or declined. An empty list is a resolved,
  /// empty hierarchy rather than a missing answer.
  public @Nullable List<PageTreeEntry> pageTree(PageTreeReference reference, String path) {
    var resolver = hooks.pageTreeResolver();
    if (resolver == null) {
      return null;
    }
    var request = new Requests.PageTree(reference, path, context);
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
      var request = new Requests.Excerpt(reference, path, context);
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
    if (!canExpand(key)) {
      return null;
    }
    var excerpt = excerpt(reference, path);
    return excerpt == null ? null : expand(key, () -> render.apply(excerpt.content()));
  }

  /// Renders `document`, which an extension renderer supplies, with `render`. Returns `null`
  /// without calling it when that document is already around this place, and at a nesting limit.
  public <T> @Nullable T expandDocument(AdfDocument document, Supplier<T> render) {
    return canExpand(document) ? expand(document, render) : null;
  }

  // The document, always there, is not a nesting level.
  private boolean canExpand(Object content) {
    return !expanding.contains(content)
        && expanding.size() <= MAX_EXPANSION_DEPTH
        && (expanding.size() <= 1 || ++nestedExpansions <= MAX_NESTED_EXPANSIONS);
  }

  private <T> T expand(Object content, Supplier<T> render) {
    expanding.addLast(content);
    try {
      return render.get();
    } finally {
      expanding.removeLast();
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
            ? new Requests.File(id, media, null, path, context)
            : new Requests.File(
                attachment.fileId(),
                media,
                AttachmentReferenceRecord.of(attachment),
                path,
                context));
  }

  /// Attachment destination: the file hook, then the reference's inventory download URL. `null`
  /// when none answers.
  public @Nullable String attachmentSource(AttachmentReference reference, String path) {
    return file(new Requests.File(reference.fileId(), null, reference, path, context));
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
