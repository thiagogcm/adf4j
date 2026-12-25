# Migrating to 2.0

2.0 separates operation success, lost content, cosmetic changes, and unresolved resources. Check success before publishing output. Parsing preserves imported ADF; schema validation is a separate operation.

## Java

| Previous API or behavior | 2.0 API or behavior |
| --- | --- |
| Artifact `dev.nthings:adf4j` | `dev.nthings:adf4j-markdown` to convert, `dev.nthings:adf4j-validation` to validate, or `dev.nthings:adf4j-core` to parse, build, write, and analyze. The first two bring in `adf4j-core`. |
| `requires dev.nthings.adf4j` | `requires` the module of each artifact you use: `dev.nthings.adf4j.markdown`, `dev.nthings.adf4j.validation`, or `dev.nthings.adf4j.core`. |
| `AdfToMarkdown` in `dev.nthings.adf4j`, with its options, hooks, and result in `.options` and `.result` | Package `dev.nthings.adf4j.markdown` holds all of them. Renderer-neutral types stay in `.options` and `.result`. |
| `ParseResult.isValid()` | `isSuccess()` means parsing produced a document; `requireDocument()` returns it or throws `AdfException`. |
| `MarkdownOptions.defaults().withX(...)` and `AdfToMarkdown.with(options)` | `AdfToMarkdown.builder()`, under [new names](#option-names). `create()` still gives the defaults. |
| One converter per document, for its title and attachments | One converter for all of them. Pass `DocumentContext.of(title, attachments).withId(id)` with each document. Callbacks get it back in `document()`, for [answers that depend on the document](guide.md#describing-the-document). |
| Constructors of `ParseResult`, `AnalysisResult`, `ValidationResult`, and `MarkdownResult` | Only the library creates results, so each one is consistent. In a test, obtain one by parsing or converting a small document. |
| `wasLossy()` | `isSuccess()`, `hasWarnings()`, `Diagnostic.impact()`, and `unresolved()` answer [separate questions](#quality-and-diagnostics). |
| One `Diagnostic` for all occurrences of a cause, with a `String` code | One `Diagnostic` per occurrence, with a `Diagnostic.Code`, an `impact()`, one `path()`, and `details()`. `diagnosticsByCode()` groups them. Only the library creates them. |
| `AdfToMarkdown.analyze(...)` returning metadata alone | `AdfAnalysis.analyze(...)`, in `adf4j-core`. Its `AnalysisResult` retains the parse diagnostics; read `metadata()` after checking `isSuccess()`. JSON input is also accepted. |
| Blank input silently returning empty Markdown | `EMPTY_INPUT` error. Failed conversion has an empty body, even with a configured title. |
| `toMarkdown(json)` returning a string, on invalid input too | `convert(json).requireSuccess().body()` throws `AdfException` on invalid input. `convert(json)` alone returns the failure as data. |
| `UnknownNodePolicy.FAIL` throwing `UnknownNodeException` | Failed conversion with one `UNKNOWN_NODE_REJECTED`, at its JSON Pointer, for each unknown node. |
| `new UnknownBlock(type, rawJson)`, `new UnknownInline(...)`, `new UnknownMark(...)` | `UnknownBlock.of(rawJson)` and its siblings, which read `type()` and `attrs()` from the JSON. They throw `IllegalArgumentException` for text that is not the JSON object of an unknown node, so `AdfJson.write(...)` always succeeds. |
| A child that its parent cannot hold, such as a paragraph directly in a list, vanishing without a trace | Still dropped, with a `MISPLACED_NODE_DROPPED` or `UNKNOWN_NODE_SKIPPED` warning. |
| Resolver exceptions visible only in logs | `CALLBACK_FAILED` diagnostic; conversion can still succeed using a fallback. |
| `withMediaResolver(media -> url)` and `withAttachmentResolver(reference -> url)` | `files(file -> url)` answers for both. `file.media()` is the media node, or `null` for an attachment macro, and `file.attachment()` is the inventory entry. It is not called for a media node without an `id`. |
| `withPageLinkResolver(pageNodeId -> url)` | `pageLinks(link -> PageLink.of(url))`, with `link.pageId()`, `link.href()`, and `link.fragment()`. The URL still replaces the whole original one, so [append the fragment](guide.md#links-to-a-section) to keep it. `withTitle(...)` labels [smart links](guide.md#titles-of-smart-links). Links to folders, short links, and `viewpage.action` links [reach the resolver](guide.md#which-links-reach-the-resolver) too, and their ids are in `ContentMetadata.pages()` instead of `links()`. `pageIds(...)` adds the links that hold [only a title](guide.md#links-that-hold-only-a-title). |
| `withPageTreeResolver(reference -> entries)` | `pageTrees(request -> entries)`, with the macro in `request.reference()`. |
| `new PageTreeReference(macro, root, parameters)` and `new ExcerptIncludeReference(page, excerptName, parameters)` | The same without `root` and `excerptName`. `root()` and `excerptName()` now read `parameters`. |
| `PageTreeReference.root()` being `null` for a keyword such as `@self`, or for none | `root()` is never `null`. It returns the [keyword, or the default of the macro](guide.md#expanding-page-tree-and-children-macros). |
| `PageTreeReference.all()`, and `depth()` being the value of the parameter | `depth()` alone says how many levels to list, and it is empty for all of them. |
| `new PageTreeEntry(depth, title, pageNodeId)` | `PageTreeEntry.of(depth, title).withPageId(pageId)`. |
| Unresolved lookups grouped into page-only collections | One `List<UnresolvedResource>` holds every missing output dependency, with its reason, source pointer, and emitted fallback. Its [kinds](guide.md#unresolved-resources) carry the value that the matching resolver request holds. |
| `Adf.PanelType`, `Adf.TaskState`, `Adf.StatusColor`, `Adf.MediaLayout`, `Adf.TableLayout`, `Adf.TextAlign` | The same enums at the top level of `dev.nthings.adf4j.ast`, so `import static ...Adf.*` no longer brings them in. |
| `Panel.panelType()`, `TaskItem.state()`, `Status.color()`, `MediaSingle.layout()`, and `Alignment.align()` returning a `String` | They return the enum, or `null` for any other value. `attrs().text("panelType")` returns the text. |
| `MacroParams`, with `value(name)` and `values()` | `AdfExtension.macroParams()` returns the `Map<String, String>` itself. |
| `new AttachmentReference(...)` in the attachment inventory | `AttachmentEntry.of(fileId)`, then `withTitle`, `withMediaType`, and `withDownloadUrl`. `AttachmentReference` is now only the file that a document refers to, and the library creates it. |
| `ContentMetadata` constructor and accessors | Only the library creates it, under [new names](#metadata-names). |
| `withExtensionRenderers(List.of(extension -> markdown))` | `extensions((extension, context) -> markdown)`. The answer replaces the whole extension, while the body used to follow it. Add `"\n\n" + context.renderBody()` to keep the body. `null` still declines. |
| `withExcerptResolver(reference -> markdown)` | `excerpts(include -> excerpt)` returns an `ExcerptDefinition`, and the reference is `include.reference()`. For an excerpt held as Markdown, [use an `ExtensionRenderer`](guide.md#expanding-excerpt-include-macros). |
| A `placeholder` node, which holds a hint such as "Add a date", rendering as text | Renders nothing, as on the published page. The node stays in the AST. |
| Headerless tables promote the first data row | Default `GFM_EMPTY_HEADER` keeps all original rows as data. Promotion remains an explicit option. |

```java
import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.validation.AdfValidation;

var converter = AdfToMarkdown.builder()
    .resolvers(r -> r.files(file -> "downloads/" + file.fileId()))
    .build();
var context = DocumentContext.empty().withTitle("Report");
String markdown = converter.convert(adfJson, context).requireSuccess().body();

var document = AdfJson.parse(adfJson).requireDocument();
AdfValidation.requireValid(document); // Before submitting generated/edited ADF.
```

`AdfValidation.validate(json)` checks the original JSON against the bundled ADF schema. `validate(document)` checks serialized AST content. `requireValid(...)` takes either one and returns the document or throws. Schema conformance does not guarantee acceptance by a particular Atlassian product.

Authoring factories reject out-of-range heading/indentation levels, border sizes, and incompatible code marks. Contextual constraints, such as alignment inside a panel, are checked by `AdfValidation`. Raw records and parsing remain tolerant to preserve existing content.

## Option names

| Previous method | 2.0 method |
| --- | --- |
| `withUnknownNodePolicy` | `unknownNodes` on the builder |
| `withTableFallback`, `withHtmlVisualMarks`, `withImageSizeAttributes`, `withCollapseHardBreaks`, `withEscapeParentheses` | The same name without `with`, in the `markdown` section |
| `withMediaResolver`, `withAttachmentResolver` | `files`, in the `resolvers` section |
| `withPageLinkResolver`, `withPageTreeResolver`, `withExcerptResolver`, `withExtensionRenderers` | `pageLinks`, `pageTrees`, `excerpts`, `extensions`, in the `resolvers` section |
| `withDocumentTitle`, `withAttachments` | `withTitle`, `withAttachments` on `DocumentContext` |

```java
import dev.nthings.adf4j.markdown.TableFallback;
import dev.nthings.adf4j.options.PageLink;
import dev.nthings.adf4j.options.UnknownNodePolicy;

AdfToMarkdown.builder()
    .unknownNodes(UnknownNodePolicy.SKIP)
    .markdown(m -> m.tableFallback(TableFallback.HTML))
    .resolvers(r -> r.pageLinks(link -> PageLink.of("pages/" + link.pageId() + ".md")))
    .build();
```

## Metadata names

Java accessors, JSON keys, and `analyze --select` sections share one set of names:

| Previous name | 2.0 name |
| --- | --- |
| `pageIds` | `pages` |
| `externalUrls` | `links` |
| `mentionRefs` | `mentions` |
| `attachmentRefs` | `attachments` |
| `pageTreeRefs` | `pageTrees` |
| `excerptRefs` | `excerptIncludes` |
| `outline` | `headings`, a list of `OutlineHeading` instead of `HeadingReference` |

`excerpts` and `referencedFileIds` keep their names, and `referencedFileIds()` returns a `List`. `unlistedAttachments` is new: it holds the names of files that a macro gives without an id. The `parameters` of an excerpt include hold only its named parameters, because `page` is the unnamed one. The guide explains [what each name holds](guide.md#planning-fetches-with-analyze-first).

The text of a heading joins its parts as the heading shows them, with an added space only beside an image. A heading with `micro` next to a bold `service` now has the anchor `microservice` instead of `micro-service`.

## Quality and diagnostics

- `isSuccess()` reports whether the operation completed. It is false exactly when a diagnostic has `ERROR` severity.
- `hasWarnings()` reports lost or replaced content, missing dependencies, and failed callbacks. An unresolved image is a warning. It is not a success check.
- `Diagnostic.impact()` says what one occurrence did to the output. Cosmetic loss, such as an omitted text color or a synthesized table header, is `INFO` with an impact other than `NONE`. No impact is not a proof of visual equivalence.
- `unresolved()` lists missing output dependencies, and each entry also has a warning. The guide covers [unresolved resources](guide.md#unresolved-resources).

Java exceptions remain available through `cause()` but never enter JSON output. Metadata describes source content; arbitrary replacement Markdown from extension renderers is not analyzed. Paths follow position in the document, so a node or mark instance reused in several places is reported at each of them. The [reference](reference.md#diagnostics) lists every code.

## CLI

| Previous usage | 2.0 usage |
| --- | --- |
| `convert --fail-on-lossy` | `--fail-on-warning`, `--fail-on-changes`, or `--fail-on-unresolved`, according to the intended gate. |
| `validate` only checking the document envelope | Full schema validation by default; `--parse-only` requests tolerant parsing checks. |
| `analyze` returning bare metadata | `{ ok, hasWarnings, diagnostics, metadata, error? }`; `--select` filters inside `metadata`. |
| `validate -f json` returning `valid` | `ok`, `hasWarnings`, `diagnostics`, and `error` on failure. |
| `macro` in JSON output as `pagetree` or `children` | `PAGETREE` or `CHILDREN`, like every other enum value. |
| `depth` left out of a page tree in JSON output | `null`, like every other missing value. |
| `--media-url` and `--attachment-url` leaving out a value that the document lacks, such as `https://cdn//id` | The template does not apply. The resource renders as it would without a template. |
| `--page-url` and `--page-map` dropping the fragment of a link | The fragment is kept, unless the destination has its own. |
| `--page-tree-map` with `{ "pagetree": { "<root>": [{ "depth", "title", "pageNodeId" }] } }` | `[{ "macro": "PAGETREE", "root": "<root>", "entries": [{ "depth", "title", "pageId" }] }]`. Leave `root` out where it was `""`. |
| `--excerpt-map` with `[{ "page", "name", "markdown" }]` | `[{ "page", "excerptName", "markdown" }]` |
| `--extension-map` with `[{ "type", "key", "template" }]` | `[{ "extensionType", "extensionKey", "template" }]` |
| Numbers as text in map files, such as `"title": 7` | Strings, such as `"title": "7"`. `depth` is a number. |
| `convert` printing `N warning(s), M error(s), lossy=...` on stderr | One line per diagnostic code, with its first occurrence and the count, as `analyze` prints. `--fail-on-unresolved` lists every unresolved dependency. |
| Conversion JSON rendering excerpts a second time | Source excerpt names are included in metadata. The body contains the rendered document. |

`convert -f json` returns `$schema`, `ok`, `body`, `hasWarnings`, `diagnostics`, `metadata`, `unresolved`, and `error` on failure. Content failures still produce JSON and exit 3. Quality gates exit 4 and retain the output for inspection.

Use `--config config.json` for everything that the flags of `convert` say about rendering, resolvers, and the document. Each flag [replaces one key](reference.md#resolver-flags) of the configuration. A flag without a value only turns its feature on, so set a boolean to `false` in the configuration.

```json
{
  "unknownNodes": "PLACEHOLDER",
  "markdown": {
    "tableFallback": "GFM_EMPTY_HEADER"
  },
  "context": {
    "title": "Report",
    "attachments": [
      {
        "fileId": "file-1",
        "title": "guide.pdf",
        "downloadUrl": "downloads/guide.pdf"
      }
    ]
  }
}
```

The reference describes the [configuration](reference.md#portable-configuration) and the [JSON output](reference.md#json-output), with a schema for each.

## JavaScript and TypeScript

The second argument is now the [portable configuration](reference.md#portable-configuration), with `markdown`, `resolvers`, and `context` sections. `analyze` is available for planning fetches before conversion. The first argument can also be the ADF as an object, as in a response of the Jira REST API. Result types discriminate on `ok`; a failure always has `error`, and a failed conversion has an empty body.

```js
const config = {
  markdown: { collapseHardBreaks: true },
  context: { title: "Report", attachments },
};
const analysis = adf4j.analyze(adfJson, config);
if (!analysis.ok) throw new Error(analysis.error);

const result = adf4j.convert(adfJson, config);
if (!result.ok) throw new Error(result.error);
console.log(result.body);
```

Use `loadAdf4j({ imageUrl, wasmUrl })` for custom assets, with file URLs in Node. The `imagePath`/`wasmPath` aliases and the `ADF4J_WASM_JS`/`ADF4J_WASM` environment variables are removed, and no other image is tried when yours fails. `timeoutMs` is removed too: a failed load rejects at once with its cause, and can be retried.
