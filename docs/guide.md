# Guide

Use this guide for integration work: choosing an entry point, reading results, supplying resolvers, rendering macros, reusing the AST, and building documents. For exhaustive tables, see the [reference](./reference.md). For internal design, see the [architecture](./architecture.md).

Conversion examples use the public entry point `dev.nthings.adf4j.markdown.AdfToMarkdown`.

## How the conversion works

Every operation uses the same pipeline:

```text
JSON --parse--> AdfDocument --analyze--> ContentMetadata --render--> Markdown
```

Analysis runs before rendering because rendering may need information from the whole document. A table-of-contents macro near the top needs headings later in the document, and heading anchors must be unique before output begins.

| Entry point | Runs | Returns | Use when |
| --- | --- | --- | --- |
| `AdfJson.parse(json)` | parse | `ParseResult` | You need the typed AST and parse diagnostics. |
| `AdfAnalysis.analyze(...)` | parse, analyze | `AnalysisResult` | You need references, attachments, excerpts, or headings without Markdown. |
| `AdfToMarkdown.convert(...)` | parse, analyze, render | `MarkdownResult` | You need Markdown plus metadata and diagnostics. |

## Choosing an entry point

Create a converter with `create()` for the defaults, or with `builder()` to [configure it](#configuring-a-conversion):

```java
import dev.nthings.adf4j.markdown.AdfToMarkdown;

AdfToMarkdown converter = AdfToMarkdown.create();
String markdown = converter.convert(adfJson).requireSuccess().body();
```

`AdfToMarkdown` is immutable and thread-safe, so one converter can serve many documents. It is also cheap to create. What differs by document goes in a [`DocumentContext`](#describing-the-document).

Method details:

- `AdfJson.parse(String)` returns a `ParseResult` with an `AdfDocument` and parse diagnostics. `isSuccess()` tells whether it produced a document. It never throws on bad input.
- `AdfJson.write(AdfDocument)` returns the document as ADF JSON on one line. `AdfJson.write(document, true)` indents it.
- `ResultJson.write(result, pretty)` writes any result as the [portable JSON](reference.md#json-output) that the CLI and WASM emit. `ResultJson.METADATA_SECTIONS` lists the keys of its `metadata` object in output order.
- `AdfAnalysis.analyze(String|ParseResult|AdfDocument)` returns `AnalysisResult` with metadata and parse diagnostics. It needs only the `adf4j-core` artifact. Check `isSuccess()` before using the metadata. To learn what a conversion loses, call `convert` and read its diagnostics.
- `convert(String|ParseResult|AdfDocument|ExcerptDefinition)` returns `MarkdownResult`.
- Every `analyze` and `convert` also takes a `DocumentContext` as its second argument.
- `requireSuccess()` on any result returns that result, or throws `AdfException` with its diagnostics on failure.

When rendering the same document with different converters, parse once:

```java
import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.markdown.MarkdownResult;
import dev.nthings.adf4j.result.ParseResult;

ParseResult parsed = AdfJson.parse(adfJson);
MarkdownResult plain = plainConverter.convert(parsed);
MarkdownResult styled = styledConverter.convert(parsed);
```

Prefer `convert(ParseResult)` over `convert(AdfDocument)` when the input came from `AdfJson.parse(...)`; the `ParseResult` carries parse diagnostics into the final result. Null or blank input produces an `EMPTY_INPUT` error: `isSuccess()` is false and the body is empty.

## Results and diagnostics

`convert(...)` returns:

```java
MarkdownResult result = converter.convert(adfJson);

result.body();         // Markdown body
result.metadata();     // references, attachments, excerpts, headings
result.diagnostics();  // parse and render diagnostics
result.unresolved();   // missing output dependencies
```

Each `Diagnostic` describes one occurrence, so three unknown nodes yield three diagnostics. It answers three questions:

| Question | Accessor |
| --- | --- |
| What happened? | `code()` names the cause and fixes `severity()`. `details()` holds its facts, such as the `type` of an unknown node. |
| Where? | `path()` is one JSON Pointer into the source. Content that a macro brings from another page is reported at the macro. |
| What did it do to the output? | `impact()` is `NONE`, `STYLE_OMITTED`, `STRUCTURE_CHANGED`, `PLACEHOLDER`, or `CONTENT_DROPPED`. |

Severity separates lost content from cosmetic loss:

- `INFO`: the content is all there, perhaps without its color or in a different structure.
- `WARNING`: content was dropped or replaced, a dependency is missing, or a callback failed.
- `ERROR`: the operation failed. Successful output may also be empty.

Gate on `hasWarnings()` when lost content matters:

```java
import dev.nthings.adf4j.result.Diagnostic;

if (result.hasWarnings()) {
    result.diagnosticsByCode().forEach((code, occurrences) -> {
        if (code.severity() == Diagnostic.Severity.WARNING) {
            log.warn("{} (first of {})", occurrences.getFirst(), occurrences.size());
        }
    });
}
```

`diagnosticsByCode()` groups the same diagnostics by cause, so a page with 40 unresolved images logs one line. A diagnostic prints as its severity, code, path, and message.

On failure, `errorMessage()` is the first error with its code and path, and the number of errors when there are more. `requireSuccess()` throws an `AdfException` with that message:

```text
INVALID_ROOT_NODE at /type: ADF root node must have type 'doc'. (first of 2 errors)
```

Gate on impact when any difference from the source matters, including style and structure:

```java
boolean changed = result.diagnostics().stream()
    .anyMatch(d -> d.impact() != Diagnostic.Impact.NONE);
```

## Unresolved resources

`result.unresolved()` lists the dependencies missing from the output. Each `UnresolvedResource` has the JSON Pointer of the node that needs it (`path()`), the `reason()`, and the `fallback()` that the output shows instead. Each also has a warning in `diagnostics()`. A page URL that stays usable after a resolver declines is not unresolved.

The kind of entry decides which value identifies it. Where a hook exists, its request carries the same value:

| Kind | Value | Hook |
| --- | --- | --- |
| `Media` | `media()` | `FileResolver` |
| `Attachment` | `reference()` | `FileResolver` |
| `UnlistedAttachment` | `name()`, or `null` if the macro names no file | None. Add the file to `withAttachments`. |
| `AttachmentInventory` | None | None. Supply `withAttachments`. |
| `Page` | `pageId()` | `PageLinkResolver` |
| `PageTree` | `reference()` | `PageTreeResolver` |
| `Excerpt` | `reference()` | `ExcerptResolver` |

You can therefore convert once to learn what is missing, fetch it, and convert again:

```java
import dev.nthings.adf4j.metadata.ExcerptDefinition;
import dev.nthings.adf4j.metadata.ExcerptIncludeReference;
import dev.nthings.adf4j.options.PageLink;
import dev.nthings.adf4j.result.UnresolvedResource;
import java.util.HashMap;
import java.util.Map;

Map<String, PageLink> pageLinks = new HashMap<>();
Map<ExcerptIncludeReference, ExcerptDefinition> excerpts = new HashMap<>();

for (UnresolvedResource missing : converter.convert(parsed).unresolved()) {
    switch (missing) {
        case UnresolvedResource.Page page ->
            pageLinks.put(page.pageId(), PageLink.of(wiki.url(page.pageId())));
        case UnresolvedResource.Excerpt excerpt ->
            excerpts.put(excerpt.reference(), wiki.excerpt(excerpt.reference()));
        default -> log.warn("Missing at {}: {}", missing.path(), missing.reason());
    }
}

MarkdownResult complete = converter.toBuilder()
    .resolvers(r -> r
        .pageLinks(link -> pageLinks.get(link.pageId()))
        .excerpts(include -> excerpts.get(include.reference())))
    .build()
    .convert(parsed);
```

Keep the `default` branch: a new resolver can add a kind. A second pass can report entries that the first could not see, such as the pages of a page tree it has just expanded.

## The resolver model

adf4j does no I/O. ADF points to media, attachments, pages, and server-side macro output by ID or title. Your application supplies those environment-specific answers in the `resolvers` section of the builder.

| Builder method | Hook | Used for | Receives | Returns |
| --- | --- | --- | --- | --- |
| `files` | `FileResolver` | Media nodes and attachment macros | `FileRequest` | URL `String` |
| `pageLinks` | `PageLinkResolver` | Page links, smart cards, page-tree entries | `PageLinkRequest` | `PageLink` |
| `pageIds` | `PageIdResolver` | Page links and smart cards that name a page only by its title | `PageIdRequest` | Page id `String` |
| `pageTrees` | `PageTreeResolver` | `pagetree` and `children` macros | `PageTreeRequest` | `List<PageTreeEntry>` |
| `excerpts` | `ExcerptResolver` | `excerpt-include` macros | `ExcerptRequest` | `ExcerptDefinition` |
| `extensions` | `ExtensionRenderer` | Custom or overridden extensions | `AdfExtension` and `ExtensionContext` | Markdown `String` |

A request describes one lookup. Like `ExtensionContext`, it says where the answer goes:

- `document()` is the [`DocumentContext`](#describing-the-document) that you passed to the converter.
- `path()` is the JSON Pointer of the node that needs the answer.

Decline a lookup by returning `null`. A blank URL or page id also declines. A non-null answer is authoritative, including empty answers:

- An empty `List` from `PageTreeResolver` means the page has no descendants.
- An `ExcerptDefinition` with no content renders nothing.
- An empty `String` from `ExtensionRenderer` suppresses the extension.
- An empty attachment inventory means the page has no attachments.

An exception thrown by a hook emits a `CALLBACK_FAILED` diagnostic and uses the normal fallback.

`ExtensionRenderer` output is inserted verbatim, so [escape untrusted text](#rendering-custom-macros-and-extensions) before returning it. adf4j scheme-sanitizes the URLs that resolvers return and escapes everything else.

## Configuring a conversion

Settings come in two groups, by how long they hold:

- A converter holds what applies to every document: how unknown nodes render, how Markdown is written, and the resolvers.
- A `DocumentContext` holds what you know about one document: its id, its title, and its attachments.

The [reference](./reference.md#options) lists every option.

### Building a converter

```java
import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.TableFallback;
import dev.nthings.adf4j.options.PageLink;
import dev.nthings.adf4j.options.UnknownNodePolicy;

AdfToMarkdown converter = AdfToMarkdown.builder()
    .unknownNodes(UnknownNodePolicy.SKIP)
    .markdown(m -> m.tableFallback(TableFallback.HTML).htmlVisualMarks(true))
    .resolvers(r -> r.pageLinks(link -> PageLink.of("pages/" + link.pageId() + ".md")))
    .build();
```

Each call changes only the settings it names, so you can configure a section in several steps. `converter.toBuilder()` starts from an existing converter.

### Describing the document

Pass a `DocumentContext` with each document, so that one converter can serve a whole export:

```java
import dev.nthings.adf4j.options.DocumentContext;

for (Page page : pages) {
    DocumentContext context =
        DocumentContext.of(page.title(), page.attachments()).withId(page.id());
    String markdown = converter.convert(page.adfJson(), context).requireSuccess().body();
}
```

The id is your own, such as the Confluence page id, and adf4j does not interpret it. Each callback gets the context back as `document()`, so an answer can depend on the page being converted, as a relative link does:

```java
AdfToMarkdown converter = AdfToMarkdown.builder()
    .resolvers(r -> r.pageLinks(
        link -> PageLink.of(wiki.relativeUrl(link.document().id(), link.pageId()))))
    .build();
```

### Reading the configuration from JSON

`ConversionOptions.fromJson(json)` reads the [portable configuration](reference.md#portable-configuration) that the CLI and WASM share. It holds settings of both groups, and its resolvers are data, such as a URL template:

```java
import dev.nthings.adf4j.markdown.ConversionOptions;

ConversionOptions options = ConversionOptions.fromJson("""
    { "resolvers": { "pageLinks": { "template": "pages/{pageId}.md" } } }
    """);
AdfToMarkdown converter = options.toBuilder()
    .resolvers(r -> r.files(file -> "files/" + file.fileId()))
    .build();
MarkdownResult result = converter.convert(adfJson, options.context());
```

A callback that you add replaces the configured resolver of the same name and leaves the others in place.

Invalid configuration throws `AdfException`. Its message names the full key, such as `context.attachments[0].fileId`, and the `path()` of its diagnostic points into the configuration. To report the failure like any other result, as the WASM build does, pass the exception to `MarkdownResult.failed(...)` or `AnalysisResult.failed(...)`.

## Resolving media and attachments

Media nodes carry IDs, not URLs. Without a resolver, they render as placeholders such as `media:contentId-42/abc-123`.

```java
AdfToMarkdown converter = AdfToMarkdown.builder()
    .resolvers(r -> r.files(file -> "https://cdn.example.com/files/" + file.fileId()))
    .build();
```

`FileResolver` answers for media nodes and for attachment macros such as `viewpdf`. Its `FileRequest` holds:

| Accessor | Holds |
| --- | --- |
| `fileId()` | The id to download, as listed in `ContentMetadata.referencedFileIds()`. |
| `media()` | The media node, or `null` when a macro links to the file. Its accessors include `collection()`, `sourceType()` (the media `type` attribute: `file`, `link`, or `external`), `fileName()`, and `fileMimeType()`. |
| `attachment()` | The title, media type, and download URL known from the macro and the inventory, or `null` for a media node whose file is not in the inventory. |

A node with its own `url` attribute, such as external media, never reaches the resolver. Neither does a media node without an `id`, because nothing identifies its file.

The simplest way to get real attachment links is to supply the page's attachment inventory with each entry's `downloadUrl`. Confluence's `GET /wiki/api/v2/pages/{id}/attachments` returns these fields as `fileId`, `title`, `mediaType`, and `downloadLink`, which is relative to `/wiki`. Attachment macros such as `viewpdf` and `media`/`mediaInline` file nodes then link to the original URL by default, with no resolver:

```java
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.DocumentContext;
import java.util.List;

List<AttachmentEntry> attachments = List.of(
    AttachmentEntry.of("file-123")
        .withTitle("Q3 Report.pdf")
        .withMediaType("application/pdf")
        .withDownloadUrl("https://example.atlassian.net/wiki/rest/api/content/42/child/attachment/att9/download"));

MarkdownResult result = converter.convert(adfJson, DocumentContext.of(title, attachments));
```

An entry is identified by its `fileId` (the media file UUID, `fileId` in the REST API): a blank one is ignored, and the first entry with a given `fileId` wins. Media file nodes match the inventory by `fileId`. Macros match by the `fileId`, `id`, or `attachmentId` parameter they carry, else by title, and a macro that carries a file id still resolves when the inventory doesn't list it. Both lookups trim and ignore case. The inventory's `mediaType` and `title` also decide whether a file node renders as an image.

A `FileResolver` overrides the `downloadUrl`. Return `null` to keep it, for example to rewrite embedded media and leave attachment macros alone:

```java
AdfToMarkdown converter = AdfToMarkdown.builder()
    .resolvers(r -> r.files(file -> file.media() == null ? null : "images/" + file.fileId()))
    .build();
```

Without an inventory, a title-based attachment macro cannot resolve and stays an escaped token. Without a `downloadUrl` or an answer from the resolver, a resolved macro's destination stays `attachment:<fileId>`.

## Rewriting inter-page links

Use `PageLinkResolver` to point Confluence page links at your output URLs, and to give smart links the titles of their pages.

```java
import dev.nthings.adf4j.options.PageLink;
import java.util.Map;

Map<String, PageLink> pageLinks = Map.of(
    "98765", PageLink.of("/docs/onboarding.html").withTitle("Onboarding"),
    "98766", PageLink.of("/docs/security.html").withTitle("Security"));

AdfToMarkdown converter = AdfToMarkdown.builder()
    .resolvers(r -> r.pageLinks(link -> pageLinks.get(link.pageId())))
    .build();
```

The resolver is used for inline page links, page smart cards, and page-tree entries. `pageId()` is one of the ids in `ContentMetadata.pages()`, and `href()` is the original URL, or `null` for a page-tree entry.

### Which links reach the resolver

`pageId()` comes from the URL. These forms hold an id:

| Form | Example |
| --- | --- |
| Page, also in the editor | `/wiki/spaces/DOCS/pages/98765/Onboarding`, `/wiki/spaces/DOCS/pages/edit-v2/98765` |
| Folder | `/wiki/spaces/DOCS/folder/98770` |
| `viewpage.action` | `/wiki/pages/viewpage.action?pageId=98765` |
| Short link | `/wiki/x/zYEB` |

The id alone does not tell a folder from a page. If your output has no page for a folder, return `null` for its id. Links that name a page [only by its title](#links-that-hold-only-a-title) need its id first. `/l/cp/` share links hold neither and stay as they are.

### Links that hold only a title

Older Confluence links name a page by its space and title, such as `/wiki/display/DOCS/Release+notes` and `/wiki/pages/viewpage.action?spaceKey=DOCS&title=Release+notes`. `PageIdResolver` finds the id of that page, and `PageLinkResolver` then receives the link like any other:

```java
import dev.nthings.adf4j.options.PageLink;
import java.util.Map;

Map<String, String> pageIds = Map.of("release notes", "98767");

AdfToMarkdown converter = AdfToMarkdown.builder()
    .resolvers(r -> r
        .pageIds(page -> page.spaceKey().equalsIgnoreCase("DOCS")
            ? pageIds.get(page.title().toLowerCase())
            : null)
        .pageLinks(link -> PageLink.of("/docs/" + link.pageId() + ".html")))
    .build();
```

`spaceKey()` and `title()` are decoded, and `href()` is the original URL. Compare titles without case, as Confluence does. Without an id, the link stays as it is. `ContentMetadata` lists these links in `links()`, because the document alone does not tell their ids.

### Titles of smart links

ADF stores only the URL of a smart link, while Confluence shows the title of the page. Without a title from the resolver, the label is the URL, unless the card carries a title in its own `data`. With one, the smart link reads as in Confluence, and a heading that contains it gets its outline text and anchor from the title.

The URL and the title are independent. For a page outside your output, keep the original destination and give only the title:

```java
PageLink external = PageLink.of(null).withTitle("Security policy");
```

A text link keeps its text, and a page-tree entry has its own `title`.

### Links to a section

The URL of the answer replaces the whole original URL, including its query and fragment. To keep a link pointing at the same section, append `fragment()`, which is either empty or starts with `#`:

```java
AdfToMarkdown converter = AdfToMarkdown.builder()
    .resolvers(r -> r.pageLinks(
        link -> PageLink.of("/docs/" + link.pageId() + ".html" + link.fragment())))
    .build();
```

Confluence writes a fragment from the heading text, such as `#Rollout-plan`, while the heading has the anchor `rollout-plan` in the Markdown. A link that is only a fragment stays within the page, and adf4j [translates it for you](reference.md#lossy-and-by-design-behaviours). For a link to another page, analyze that page and ask for the anchor:

```java
import dev.nthings.adf4j.AdfAnalysis;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.result.AnalysisResult;
import java.util.HashMap;
import java.util.Map;

Map<String, AnalysisResult> analyses = new HashMap<>();
for (Page page : pages) {
    var context = DocumentContext.of(page.title(), page.attachments());
    analyses.put(page.id(), AdfAnalysis.analyze(page.adfJson(), context));
}

AdfToMarkdown converter = AdfToMarkdown.builder()
    .resolvers(r -> r.pageLinks(link -> {
        AnalysisResult target = analyses.get(link.pageId());
        if (target == null) {
            return null;
        }
        String url = link.pageId() + ".md";
        String anchor = target.anchorOf(link.fragment());
        return PageLink.of(anchor == null ? url : url + "#" + anchor);
    }))
    .build();
```

`anchorOf` returns `null` when the link has no fragment or the page has no such section. The link above then opens the top of the page.

- Give the title of the page in the context. The old editor put it before the heading, as in `#ReleaseNotes-KnownIssues`.
- A section that the page includes from another page or an excerpt is not found, because it belongs to the other page.
- The two cases in which [`headings()` differs](#planning-fetches-with-analyze-first) from a conversion apply to the anchor too.

## Expanding page-tree and children macros

`pagetree` and `children` macros depend on the Confluence page hierarchy, which is not embedded in ADF. Without a resolver, they render as tokens such as `{{pagetree}}`, `{{pagetree:<root>}}`, `{{children}}`, or `{{children:<depth>}}`, and are recorded in `result.unresolved()`.

```java
import dev.nthings.adf4j.metadata.PageTreeReference;
import dev.nthings.adf4j.options.PageTreeEntry;
import dev.nthings.adf4j.options.PageTreeResolver;

PageTreeResolver hierarchy = request -> {
    PageTreeReference macro = request.reference();
    int levels = macro.depth().orElse(Integer.MAX_VALUE);
    return myHierarchy
        .descendants(macro.root(), request.document().id(), levels).stream()
        .map(p -> PageTreeEntry.of(p.depth(), p.title()).withPageId(p.id()))
        .toList();
};

AdfToMarkdown converter = AdfToMarkdown.builder()
    .resolvers(r -> r
        .pageLinks(link -> pageLinks.get(link.pageId()))
        .pageTrees(hierarchy))
    .build();
```

`root()` names the page whose descendants the macro lists. It is never `null`, because a macro that names no page gets the default of Confluence:

| `root()` | Page |
| --- | --- |
| A title, such as `Home` or `DOCS:Home` | The page with that title, in the space with that key if there is one. |
| `@self` | The page being converted. The default of `children`. |
| `@parent` | The parent of the page being converted. |
| `@home` | The home page of the space. The default of `pagetree`. |
| `@none` | None. The list starts with the pages that have no parent. |

`depth()` is how many levels below the root to list, and empty for all of them. A `children` macro asks for all of them with its `all` parameter. It can also carry `allChildren`, which Confluence ignores, so `depth()` ignores it too.

An answer holds the entries in display order. Each `PageTreeEntry` has a 0-based `depth`, a visible `title`, and an optional `pageId`. The shallowest entry shifts to column 0. If the page id does not resolve through `PageLinkResolver`, the title renders as plain text and the page is recorded in `result.unresolved()`.

## Expanding excerpt-include macros

An `excerpt` macro marks reusable content on a source page. An `excerpt-include` macro embeds that content elsewhere, but ADF only stores the source title and optional excerpt name.

Index source excerpts, then answer includes from that index:

```java
import dev.nthings.adf4j.AdfAnalysis;
import dev.nthings.adf4j.metadata.ExcerptDefinition;
import dev.nthings.adf4j.metadata.ExcerptIncludeReference;
import java.util.HashMap;
import java.util.Map;

Map<String, ExcerptDefinition> excerptIndex = new HashMap<>();
for (ExcerptDefinition excerpt : AdfAnalysis.analyze(sourceAdf).metadata().excerpts()) {
    excerptIndex.put(sourceTitle + " / " + excerpt.name(), excerpt);
}

AdfToMarkdown converter = AdfToMarkdown.builder()
    .resolvers(r -> r.excerpts(include -> {
        ExcerptIncludeReference reference = include.reference();
        return excerptIndex.get(reference.page() + " / " + reference.excerptName());
    }))
    .build();
```

The excerpt renders with the options and resolvers of the including document. The resolver is called once for each distinct reference in a conversion. An excerpt that includes itself expands once, and the inner include keeps its placeholder.

Returning `null` keeps the placeholder and records the include in `result.unresolved()`. If you hold the excerpt as Markdown instead of ADF, insert it with an [`ExtensionRenderer`](#rendering-custom-macros-and-extensions) for the `excerpt-include` key.

To render an excerpt on its own, pass it to `convert(excerpt, context)`. The context is that of the page that defines the excerpt, and its title is left out.

## Expanding the attachments macro

The `attachments` macro lists the page's attachment inventory. Supply that inventory in the [`DocumentContext`](#describing-the-document):

```java
MarkdownResult result =
    converter.convert(adfJson, DocumentContext.empty().withAttachments(pageAttachments));
```

An empty list is authoritative and renders nothing. A `null` inventory, the default, means it is unknown: the macro keeps the extension placeholder and emits a warning and an unresolved inventory entry. Macro display parameters such as `patterns`, `labels`, and sort order are not interpreted.

## Rendering custom macros and extensions

Register `ExtensionRenderer`s to render unsupported macros or override built-ins. Renderers run in order before the built-in Confluence macro handlers, and the first answer other than `null` replaces the whole extension.

```java
import dev.nthings.adf4j.markdown.ExtensionRenderer;

ExtensionRenderer macros = (extension, context) -> switch (extension.extensionKey()) {
    case "details" -> {
        String label = extension.macroParams().get("label");
        String heading = label == null ? "Details" : context.escape(label);
        yield "**" + heading + "**\n\n" + context.renderBody();
    }
    case "recently-updated" -> ""; // Lists changes in the live site, so leave it out.
    case null, default -> null;
};

AdfToMarkdown converter = AdfToMarkdown.builder()
    .resolvers(r -> r.extensions(macros))
    .build();
```

The key alone tells the macros of Confluence apart. Compare `extensionType()` too when an app in your site uses the same key.

The renderer receives the node as an `AdfExtension`, which exposes `extensionType()`, `extensionKey()`, `text()`, the flattened `macroParams()` map, and the raw `parameters()` envelope, the only place some extensions keep their data.

The `ExtensionContext` offers what a renderer needs from the conversion:

| Method | Returns |
| --- | --- |
| `renderBody()` | The extension's body as Markdown, or an empty string when it has none. An answer without it leaves the body out. |
| `renderDocument(document, context)` | Another document as Markdown, for a macro that [shows a whole page](#including-a-whole-page). |
| `escape(text)` | The text with Markdown and HTML syntax escaped. Use it for macro parameters and other untrusted text, because the answer is inserted verbatim. |
| `document()`, `path()` | Where the answer goes, as in the [request of a resolver](#the-resolver-model). |

### Including a whole page

The `include` macro of Confluence shows another page, and ADF stores only the title of that page. Find the page and render it in place of the macro:

```java
ExtensionRenderer include = (extension, context) -> {
    Page page = "include".equals(extension.extensionKey())
        ? wiki.page(extension.macroParams().get(""))
        : null;
    return page == null
        ? null
        : context.renderDocument(
            AdfJson.parse(page.adfJson()).requireDocument(),
            DocumentContext.of(page.title(), page.attachments()));
};
```

The page renders with the options and callbacks of the converter:

- The `DocumentContext` describes the included page. Its attachments name the files in it. Its title helps links within the page, and the output does not show it.
- A table of contents in the included page lists the headings of that page. That of the page being converted does not list them.
- `document()` and `path()` stay those of the page being converted and the macro in it, because the output belongs there. Diagnostics and unresolved resources use the same path.
- Pages that include each other, and pages nested too deeply, throw `IllegalStateException`. Let it through, and the macro keeps its placeholder with a `CALLBACK_FAILED` diagnostic. The [limits](reference.md#lossy-and-by-design-behaviours) are those of excerpts.

## Controlling unknown nodes

Unknown ADF node types are preserved in the AST as `Unknown*` nodes. `UnknownNodePolicy` controls rendering:

```java
import dev.nthings.adf4j.options.UnknownNodePolicy;

AdfToMarkdown converter = AdfToMarkdown.builder()
    .unknownNodes(UnknownNodePolicy.PRESERVE_RAW)
    .build();
```

| Policy | Effect |
| --- | --- |
| `PLACEHOLDER` | Emit `[Unsupported: <type>]`, or `[Unsupported inline: <type>]` for an inline node, and record a `WARNING`. |
| `SKIP` | Drop the node and record a `WARNING`. |
| `PRESERVE_RAW` | Emit the node's original JSON, as a fenced block or an inline code span, and record an `INFO` diagnostic. |
| `FAIL` | Return a failed conversion with one `UNKNOWN_NODE_REJECTED`, at its JSON Pointer, for each unknown node. |

Where a parent has no place for a placeholder, such as a list between its items, every policy but `FAIL` acts as `SKIP`.

Unknown marks on rendered text, media, paragraphs, and headings are dropped with a `WARNING`. `FAIL` is the only hard-failure rendering policy.

## Planning fetches with analyze-first

Use `AdfAnalysis.analyze(...)` to discover required resources before rendering:

```java
import dev.nthings.adf4j.AdfAnalysis;
import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.metadata.ContentMetadata;
import dev.nthings.adf4j.result.ParseResult;
import java.util.List;
import java.util.Map;

ParseResult parsed = AdfJson.parse(adfJson);
ContentMetadata metadata = AdfAnalysis.analyze(parsed).requireSuccess().metadata();

List<String> fileIds = metadata.referencedFileIds();
Map<String, String> urls = myStorage.fetchAll(fileIds);

AdfToMarkdown converter = AdfToMarkdown.builder()
    .resolvers(r -> r.files(file -> urls.get(file.fileId())))
    .build();
String markdown = converter.convert(parsed).body();
```

Media nodes always contribute to `referencedFileIds()`. A `viewpdf` macro contributes when it carries a file id or the supplied attachment inventory has a file with its name, and an `attachments` macro contributes every inventory entry. Pass `analyze` the same `DocumentContext` that you plan to render with. A reference to an inventoried file also carries the entry's `downloadUrl`.

A `viewpdf` macro often has only the name of its file. Without an inventory that lists the file, its name is in `unlistedAttachments()`. Find the file among the attachments of the page, and add it to [`withAttachments`](#resolving-media-and-attachments).

`ContentMetadata` lists what the document contains and refers to. JSON output uses the same names:

| Accessor | Holds |
| --- | --- |
| `pages()` | Distinct node ids of the Confluence pages and folders that links and cards point to. |
| `links()` | Distinct URLs of the other links and cards, and of external media. |
| `mentions()` | Distinct user mentions. |
| `attachments()` | Distinct files that the document embeds or links, completed from the inventory. |
| `referencedFileIds()` | The file ids of `attachments()`. |
| `unlistedAttachments()` | Distinct names of the files that attachment macros give by name alone and that are not in the inventory. |
| `pageTrees()` | Every `pagetree` and `children` macro. |
| `excerptIncludes()` | Every `excerpt-include` macro. |
| `excerpts()` | The excerpts that the document defines. |
| `headings()` | The heading outline, with levels and anchors. |

A conversion returns the same metadata in `result.metadata()`. Only `headings()` can differ, in two cases: a heading contains an unknown node and the converter has a [policy](#controlling-unknown-nodes) other than `PLACEHOLDER`, or a heading contains a smart link that gets its [title](#titles-of-smart-links) from the resolver.

Metadata reports what renders. A subtree that the renderer drops contributes nothing, and a macro with a body adds no reference of its own, because it never expands.

## Working with the parsed AST

The AST under `dev.nthings.adf4j.ast` is a sealed hierarchy of immutable records. Parse once and inspect the document directly:

```java
import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.ast.*;
import dev.nthings.adf4j.result.ParseResult;

ParseResult parsed = AdfJson.parse(adfJson);
if (parsed.isSuccess()) {
    AdfDocument doc = parsed.document();
    for (AdfBlock block : doc.content()) {
        String summary = switch (block) {
            case Heading h -> "H" + h.level();
            case Paragraph p -> "paragraph";
            case Table t -> "table";
            default -> block.getClass().getSimpleName();
        };
    }
}
```

Keep a `default` arm, or handle the `Unknown*` variants explicitly. New ADF node types can expand the sealed `permits` lists in future releases.

A record keeps its node's complete `attrs`, `content`, and `marks`, so `AdfJson.write(doc)` writes a parsed document back without loss. Closed attribute sets read as the enums that [build them](#building-documents): `Panel.panelType()` is a `PanelType`, or `null` when the document states another value. `attrs().text("panelType")` still has the original text, and `value()` gives the spelling of a constant in ADF JSON.

Typed accessors also hide off-schema children: `MediaSingle.media()` and `captions()`, `MediaGroup.items()`, and `TaskList.items()`, which returns `List<TaskListContent>` because it holds task items and nested task lists. `AdfMedia`, `AdfCard`, and `AdfExtension` carry the accessors shared across node types, and `AdfUnknown` covers `UnknownBlock`, `UnknownInline`, and `UnknownMark`, with `type()`, `attrs()`, and `rawJson()`.

### Finding nodes

`walk()` streams a node and everything below it, in document order. Give it a type to get only the nodes of that type, which can be a shared one such as `AdfMedia` or `AdfUnknown`:

```java
List<Heading> headings = doc.walk(Heading.class).toList();
```

`nodeAt(pointer)` returns the node at a JSON Pointer, such as the `path()` of a diagnostic, or `null` when the document has no node there. A pointer to an attribute or a mark returns the node that has it:

```java
for (var diagnostic : result.diagnostics()) {
    AdfNode node = doc.nodeAt(diagnostic.path());
}
```

The children of an unknown node stay in its raw JSON. `walk()` doesn't visit them, and `nodeAt` answers with the unknown node.

### Changing a parsed document

`rewrite(mapper)` returns a copy in which the mapper has answered for every node below the root. Return the same node to keep it, another node to replace it, or `null` to remove it:

```java
AdfDocument section = doc.rewrite(node -> switch (node) {
    case Rule r -> null;
    case Heading h when h.level() == 1 ->
        new Heading(h.attrs().with("level", 2), h.content(), h.marks());
    default -> node;
});
```

The mapper sees children before their parent, so a parent arrives with its new children and can go too if nothing is left in it. A block can only be replaced by a block and an inline by an inline. Anything else throws `IllegalArgumentException`.

To add blocks at the end, use [`append`](#building-documents). Both fill in the `localId`s that new tasks and decisions need.

## Building documents

`dev.nthings.adf4j.ast.Adf` builds documents in code. Its factories return the same immutable records the parser produces, so a built document works with `AdfJson.write`, `AdfToMarkdown`, and everything else that takes an `AdfDocument`.

```java
import static dev.nthings.adf4j.ast.Adf.*;

import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.ast.*;
import java.time.LocalDate;

var document =
    doc(
        heading(1, "Release 2.0"),
        paragraph(
            text("Shipped on "),
            date(LocalDate.of(2026, 11, 1)),
            text(" by "),
            mention("5b10a2844c20165700ede21g", "@Ana"),
            text(". See the "),
            text("notes", link("https://example.com/notes")),
            text(".")),
        panel(PanelType.WARNING, paragraph(text("Restart required", strong(), textColor("#bf2600")))),
        orderedList(listItem("Stop the service"), listItem("Upgrade")),
        taskList(taskItem(TaskState.TODO, "Update the runbook")),
        codeBlock("bash", "./upgrade.sh"),
        table(
                tableRow(tableHeader("Area"), tableHeader("State")),
                tableRow(tableCell("Search"), tableCell(paragraph(status("DONE", StatusColor.GREEN)))))
            .withLayout(TableLayout.WIDE),
        mediaSingle(externalMedia("https://example.com/chart.png").withAlt("Chart"), caption("Latency")));

String json = AdfJson.write(document);
```

Closed attribute sets are enums in `dev.nthings.adf4j.ast`, such as `PanelType`, `TaskState`, and `StatusColor`. A method with the same name as a factory hides the import, including a record component's accessor, so inside `record Report(String status)`, qualify the call as `Adf.status(...)`.

The signatures carry the schema's rules, so these don't compile:

```java does-not-compile
listItem(heading(1, "No"));                     // a listItem can't hold a heading
panel(PanelType.INFO);                          // a panel needs content
layoutSection(layoutColumn(100, paragraph("x"))); // a section has two or three columns
text("x", alignment(TextAlign.CENTER));         // alignment isn't a text mark
paragraph("x").withMarks(strong());             // strong isn't a paragraph mark
```

Factories reject invalid heading/indentation levels, border sizes, and incompatible code marks. For contextual rules, validate the complete document:

```java
import dev.nthings.adf4j.validation.AdfValidation;
AdfValidation.requireValid(document);
```

Pass a JSON string instead to check the original payload and get the parsed document back.

`AdfValidation.validate(...)` returns the violations instead of throwing. Each one points to the value to fix, and a node or mark in the wrong place lists the types that the place allows:

```text
[ERROR] SCHEMA_VIOLATION at /content/0/content/1: required property 'text' not found
[ERROR] SCHEMA_VIOLATION at /content/2/type: "listItem" is not allowed here. Allowed: blockCard, blockquote, ...
```

Parsing and raw record construction preserve imported data even when it is outside the schema. Schema validity does not guarantee acceptance by every Atlassian product.

Text carries its marks: `text("bold", strong())`, `text("docs", link(url))`, `text("x", strong(), em())`. A paragraph or heading takes block marks with `withMarks`, as in `paragraph("Centered").withMarks(alignment(TextAlign.CENTER))`.

Optional attributes are `withX` methods on the record, which return a copy:

| Record | Methods |
| --- | --- |
| `Table` | `withLayout`, `withWidth`, `withNumberColumn` |
| `TableCell` | `withColspan`, `withRowspan`, `withColwidth`, `withBackground` |
| `OrderedList` | `withOrder` |
| `MediaSingle` | `withLayout`, `withWidth`, `withPixelWidth`, `withLink` |
| `Media` | `withAlt`, `withSize`, `withMarks` |
| `Paragraph`, `Heading` | `withMarks` |
| `TaskList`, `TaskItem`, `BlockTaskItem`, `DecisionList`, `DecisionItem` | `withLocalId` |

For anything else, a record's constructor takes its `attrs`, and `Attributes.with(key, value)` adds to them.

Every container also takes a `List`, for content built from data. A container the schema requires to be non-empty throws `IllegalArgumentException` naming the node when the list is empty, so an empty query result fails where you can see it rather than as a rejected document:

```java
var rows = people.stream().map(p -> tableRow(tableCell(p.name()), tableCell(p.role()))).toList();
var roster = table(rows);
```

For a node type that the library doesn't model yet, `UnknownBlock.of`, `UnknownInline.of`, and `UnknownMark.of` take its JSON object. They throw `IllegalArgumentException` when the text isn't a JSON object with a `type`, or when the type is already modeled:

```java
var future = UnknownBlock.of("""
    {"type": "futureBlock", "attrs": {"size": 2}}
    """);
var document = new AdfDocument(1, List.of(future));
```

The factories don't take these nodes, because the schema has no rule for them. The record constructors do.

Empty text is no node at all, wherever it appears, because the schema forbids it and Jira rejects it. `paragraph(text("Phone: "), text(phone))` is safe when `phone` is empty, and so is a `status` with no text.

To add to an existing document, use `append`, which works on a parsed document and keeps its unknown nodes and existing ids:

```java
AdfDocument updated = AdfJson.parse(adfJson).requireDocument().append(paragraph("Reviewed"));
```

To join documents, [append one to the other](#joining-documents).

The schema requires a `localId` on tasks, decisions, and sync blocks. `doc` and `append` fill these in from each node, so rebuilding the same content writes the same JSON:

- A task or decision's id comes from its content, including formatting. Ticking it, or changing other items, leaves its id alone. Editing its text or formatting gives it a new one.
- Identical items are told apart by their order.
- A task or decision list's id comes from its order among lists, so inserting a list before it changes it.
- A value from `withLocalId` is kept, so use it when an id must outlive an edit. Generated ids avoid every other id on a known node, but a node that already has an id keeps it, so adding the same built node twice repeats its id.
- A node has no generated id until it's in a `doc`.

`extension` writes `parameters` with their keys sorted, so a `Map.of` writes the same JSON on every run. A Confluence macro stores its parameters in an envelope, which `macroParameters` writes for you:

```java
var toc =
    extension(
        "com.atlassian.confluence.macro.core", "toc", macroParameters(Map.of("maxLevel", "3")));
```

### Joining documents

`append` also takes a whole document, with its unknown nodes. That builds one page from content that arrives in parts, such as the description and the comments of a Jira issue:

```java
AdfDocument page = doc(heading(1, issue.summary()))
    .append(AdfJson.parse(issue.description()).requireDocument());
for (Comment comment : issue.comments()) {
    page = page
        .append(heading(2, comment.author()))
        .append(AdfJson.parse(comment.body()).requireDocument());
}
```

The media ids in the ADF of Jira match nothing in its REST API. The `alt` of a picture is the file name, so look up the attachment by that name:

```java
AdfToMarkdown converter = AdfToMarkdown.builder()
    .resolvers(r -> r.files(
        file -> file.media() == null ? null : issue.attachmentUrls().get(file.media().alt())))
    .build();
```
