# Reference

Lookup tables for options, ADF to Markdown rendering, diagnostics, URL safety, CLI flags, and exit codes. For task recipes, see the [guide](./guide.md). For internals, see the [architecture](./architecture.md).

## Options

[Configuring a conversion](./guide.md#configuring-a-conversion) shows how to set each group.

### Converter options

Set `unknownNodes` on `AdfToMarkdown.builder()`, and the others in its `markdown` section. The [portable configuration](#portable-configuration) has the same names and the same shape.

| Option | Default | Effect |
| --- | --- | --- |
| `unknownNodes` | `PLACEHOLDER` | Renders unknown nodes as a placeholder, skips them, preserves raw JSON, or fails. Unknown marks always drop. |
| `tableFallback` | `GFM_EMPTY_HEADER` | Controls headerless GFM tables: promote first row, synthesize an empty header (`GFM_EMPTY_HEADER`), or force `HTML`. Complex tables always use HTML. |
| `htmlVisualMarks` | `false` | Preserves visual marks as inline HTML. CSS values are allowlisted; see [URL handling and safety](#url-handling-and-safety). |
| `imageSizeAttributes` | `false` | Emits non-GFM `{width= height=}` image attributes. |
| `collapseHardBreaks` | `false` | Renders hard breaks as plain newlines instead of two-space GFM hard breaks. |
| `escapeParentheses` | `false` | Backslash-escapes literal `(` and `)` in text and image alt text. |

### Resolvers

Set these callbacks in the `resolvers` section of the builder. Pass `null` to remove one, or no renderers to `extensions`. Where the answers are known in advance, [configured resolvers](#configured-resolvers) give them as data.

| Method | Default | Effect |
| --- | --- | --- |
| `files` | `null` | Turns the files behind media nodes and attachment macros into URLs. Not consulted for a media node with its own `url` or without an `id`. `null` or blank falls back to the inventory `downloadUrl`, then the `media:<collection>/<id>` or `attachment:<fileId>` placeholder. |
| `pageLinks` | `null` | Turns Confluence pages and folders into a `PageLink`: a URL and a title. The URL replaces the whole original one, including its query and fragment. The title labels smart cards, and wins over the one that a card carries. `null` or blank keeps the original URL, the label of the card, or plain page-tree text. |
| `pageIds` | `null` | Finds the id of a page that a link names only by space and title, so that `pageLinks` can answer for the link. Not consulted without `pageLinks`, or for a link that holds an id. `null` or blank keeps the link as it is. |
| `pageTrees` | `null` | Expands `pagetree` and `children` macros. An empty list means no descendants. `null` keeps the token. |
| `excerpts` | `null` | Expands `excerpt-include` macros into the blocks of an `ExcerptDefinition`. Empty content suppresses output. `null` keeps the placeholder. Called at most once per distinct reference per conversion. An excerpt that includes itself, directly or through others, expands once, and the inner include keeps its placeholder. |
| `extensions` | empty | Custom renderers consulted before built-ins. The first answer other than `null` replaces the whole extension, and an empty string suppresses it. Output is inserted verbatim. |

A `RuntimeException` from a resolver or renderer records `CALLBACK_FAILED` and uses the fallback.

### Document context

Pass a `DocumentContext` with each document. The `context` object of the portable configuration has the same fields, except `id`.

| Field | Default | Effect |
| --- | --- | --- |
| `id` | `null` | Your own id for the document. Callbacks get it back in `document()`. Nothing else reads it. |
| `title` | `null` | Prepends a level-1 heading to a successful conversion, including an empty document. Newlines collapse to spaces and Markdown punctuation is escaped. Blank emits nothing. Not reflected in metadata. |
| `attachments` | `null` | The page's attachment inventory, for attachment macros, media file nodes, and the `attachments` macro. `null` means unknown; a list, even an empty one, is authoritative. Entries are keyed by `fileId`: a blank one is ignored and the first per id wins. Ids and titles match trimmed and case-insensitively. A `downloadUrl` becomes the default link destination. |

### Portable configuration

`ConversionOptions.fromJson(json)` reads the configuration that the CLI and WASM share:

```json
{
  "$schema": "https://raw.githubusercontent.com/thiagogcm/adf4j/main/docs/schemas/v2/conversion-options.schema.json",
  "unknownNodes": "PLACEHOLDER",
  "markdown": { "tableFallback": "GFM_EMPTY_HEADER", "htmlVisualMarks": true },
  "resolvers": { "pageLinks": { "template": "pages/{pageId}.md" } },
  "context": {
    "title": "Report",
    "attachments": [{ "fileId": "file-1", "title": "guide.pdf", "downloadUrl": "files/guide.pdf" }]
  }
}
```

- Every key is optional, and `null` counts as an absent key. Blank input is the defaults.
- Keys and enum values have the names of the Java API.
- `$schema` is for editors. Its value is the `$id` of the [schema](schemas/v2/conversion-options.schema.json), which lists every key.
- Invalid input throws `AdfException` with one `INVALID_OPTIONS` diagnostic.

### Configured resolvers

The `resolvers` section of the portable configuration answers the same lookups as the [resolvers](#resolvers) of the builder, with data instead of callbacks:

```json
{
  "resolvers": {
    "files": {
      "media": { "template": "https://cdn.example.com/{collection}/{id}" },
      "attachments": { "urls": { "file-1": "files/guide.pdf" }, "template": "files/{fileId}" }
    },
    "pageLinks": {
      "urls": { "123": "overview.md" },
      "template": "pages/{pageId}.md",
      "titles": { "123": "Overview" }
    },
    "pageIds": [{ "spaceKey": "DOCS", "title": "Overview", "pageId": "123" }],
    "pageTrees": [
      { "macro": "PAGETREE", "root": "Home", "entries": [{ "depth": 0, "title": "Overview", "pageId": "123" }] }
    ],
    "excerpts": [{ "page": "DOCS:Onboarding", "excerptName": "summary", "markdown": "Read this first." }],
    "extensions": [{ "extensionType": "com.example", "extensionKey": "chart", "template": "![chart]({src})" }]
  }
}
```

| Key | Answers for | Value |
| --- | --- | --- |
| `files.media` | Media nodes | URLs by media id. Placeholders: `{id}`, `{collection}`, `{localId}`. |
| `files.attachments` | Attachment macros, such as `viewpdf` | URLs by file id. Placeholders: `{fileId}`, `{title}`. |
| `pageLinks` | Page links, smart cards, and page-tree entries | URLs by page id. Placeholder: `{pageId}`. `titles` holds the labels of smart cards by page id. |
| `pageIds` | Links that name a page [only by its title](guide.md#links-that-hold-only-a-title) | The `pageId` for one `spaceKey` and `title`, in any case. `pageLinks` then answers for that id. |
| `pageTrees` | `pagetree` and `children` macros | The `entries` for one `macro` and `root`, which is as in [`pageTrees[]`](#json-output). Leave `root` out for a macro that names none. Only `title` is required in an entry. |
| `excerpts` | `excerpt-include` macros | The `markdown` for one `page` and `excerptName`. Leave the name out for the unnamed excerpt. |
| `extensions` | Any extension | A Markdown `template` for one `extensionKey`, and for one `extensionType` if present. Each `{name}` becomes the macro parameter of that name, or nothing. |

**URLs.** A URL in `urls` wins over the `template`, and a blank one leaves the resource to the template. The template percent-encodes the values that it inserts, and any other placeholder is an error. It does not apply to a resource that lacks a value it uses, such as media without a `collection`, which then has no configured URL. A page link keeps its fragment, such as `#Rollout-plan`, unless the URL has its own.

**Lists.** The first match answers, and an `extensions` entry for `excerpt-include` comes before `excerpts`. An empty `entries`, `markdown`, or `template` is an answer that renders nothing. What no entry matches keeps its placeholder.

**Unsanitized Markdown.** `markdown` and `template` are inserted as they are, and so are the macro parameters in a `template`. Those come from the document, so use `extensions` only with documents that you trust, or [escape them in Java](guide.md#rendering-custom-macros-and-extensions).

## ADF to Markdown mapping

Default rendering behavior. Markdown escaping, anchors, autolinks, and URL sanitization are applied automatically.

### Blocks

| ADF construct | Rendered as |
| --- | --- |
| `heading` levels 1 to 6 | `#` through `######`; other levels clamp into the range. An `<a id>` precedes any heading at a level a `toc` macro covers, any with an explicit `anchor` macro, and any in an [included page](guide.md#including-a-whole-page) whose generated anchor another heading already has. |
| `paragraph` | Text block. |
| `bulletList` / `orderedList` | `-` / `1.` items, with nesting and `order` honored. |
| `taskList` | `- [x]` or `- [ ]`. |
| `decisionList` | Items with an escaped decision label, such as `- \[decision:DECIDED\] Ship it`. |
| `blockquote` | `>` quote blocks. |
| `codeBlock` | Fenced code block with a widened fence when needed. |
| `panel` | GFM alert: note, warning, caution, or tip. |
| `rule` | `---`. |
| `table` | GFM pipe table or HTML fallback. |
| `expand` / `nestedExpand` | `<details><summary>...</summary>...</details>`. |
| `layoutSection` / `layoutColumn` | Columns flattened into sequential blocks. |
| `mediaSingle` / `mediaGroup` / `media` | Image or file link. The destination is the node's `url`, else the `FileResolver` answer, else the inventory `downloadUrl`, else a `media:` placeholder. |

A media node is an image when its `__fileMimeType` or `mediaType` attribute says so, else the inventory entry's `mediaType`, else a file-name extension. Otherwise it renders as a link. The media `type` attribute (`file`, `link`, `external`) plays no part.

### Inlines and marks

| ADF construct | Rendered as |
| --- | --- |
| `text` | Escaped Markdown text. Parentheses escape only when `escapeParentheses` is enabled. A bare URL that would hide Markdown from GitHub's automatic links takes a backslash, such as `https\://example.com/\~me`. |
| `strong` / `em` / `strike` / `code` | `**bold**`, `*italic*`, `~~strike~~`, or backtick code. Where CommonMark would leave the delimiters literal, as in `**Note:**text`, the HTML `<strong>`, `<em>`, or `<del>`. |
| `underline` / `subsup` | HTML `<u>`, `<sub>`, or `<sup>`. |
| `link` | `[text](url)` with URL scheme sanitization. A link over blank text keeps a blank label. A `#fragment` in the form that Confluence writes becomes the [anchor of its section](#lossy-and-by-design-behaviours). |
| Visual marks | Dropped by default. With `htmlVisualMarks`, one combined `<span style>`, or `<div align>` for `alignment`. |
| `indentation` | Non-breaking spaces before a paragraph or heading, 4 per level up to level 6. |
| `annotation` / `breakout` / `fragment` / `dataConsumer` | No effect on the output. |
| `hardBreak` | Two-space GFM hard break, or soft newline with `collapseHardBreaks`. A space in a heading, a `<br>` in a table cell. |
| `mention` | `@DisplayName`, else `@<id>`, else `@unknown`. |
| `emoji` | Unicode glyph, or shortname when no glyph exists. |
| `date` | ISO `YYYY-MM-DD` in UTC. |
| `status` | Escaped bracket label, such as `\[Blocked\]`. |
| `placeholder` | Nothing, [as on the published page](#lossy-and-by-design-behaviours). |
| `inlineCard` / `blockCard` / `embedCard` | `[title](url)`, with the title from the `PageLinkResolver`, else from the `data` of the card. Without a title, an autolink, or `[url](destination)` once the resolver changes the destination. Without a URL, the title as text or an escaped card token. |
| `mediaInline` | Inline image or file link, resolved like `media`. |

### Confluence macros and extensions

| Macro / extension | Rendered as |
| --- | --- |
| `toc` | Nested bullet list of heading links. A heading sits under the closest higher one before it, even when it skips levels. |
| `anchor` | `<a id="..."></a>`. |
| `pagetree` / `children` | Resolver-supplied page list, else `{{pagetree}}`, `{{pagetree:<root>}}`, `{{children}}`, or `{{children:<depth>}}`. |
| `excerpt` | Its body, also exposed as `ContentMetadata.excerpts()`. |
| `excerpt-include` | The excerpt from the `ExcerptResolver`, else an escaped placeholder. |
| `attachments` | Links from the supplied attachment inventory, else extension placeholder when no inventory was supplied. |
| `viewpdf` | `[PDF: <name>](url)` once it carries a file id or its name matches the attachment inventory, else `\[PDF: <name>\]`. |
| `iframe` | `[Embedded content](url)`, or `\[Embedded content\]` without a `src`. |
| Bodied `chart` or `chart:*` | Italic caption plus the body data table. |
| Modern `com.atlassian.chart` | Italic caption; the data table renders wherever its own node appears. |
| Bodyless `chart` or `chart:*` | The node's `text`, else an escaped `\[Chart: <title>\]` label plus `WARNING`. |
| `inline-media-image` | Standard media rendering. |
| `syncBlock` / `bodiedSyncBlock` | Escaped sync-block token; bodied sync blocks also render their body. |
| Custom extension | `ExtensionRenderer` output, else the node's `text`, else extension placeholder plus `WARNING`. |
| Other macro with a body | Same header fallback, then the body blocks. This includes a bodied `pagetree` or `attachments`, which never expands. |
| `multiBodiedExtension` | Same header fallback, then every frame's body blocks. |
| Unknown node | Controlled by [`unknownNodes`](#converter-options). |

## Diagnostics

A `Diagnostic` reports one occurrence of an issue. `MarkdownResult.diagnostics()` holds parse diagnostics first, then what rendering met, in rendering order. Content that rendering never visits reports nothing. `AnalysisResult.diagnostics()` holds only the parse diagnostics. `diagnosticsByCode()` groups them by cause, in the order each cause first occurred.

| Accessor | Value |
| --- | --- |
| `code()` | The cause. Codes are stable; match on them. |
| `severity()` | Fixed by the code. |
| `impact()` | What this occurrence did to the output. |
| `path()` | JSON Pointer to the occurrence. The empty pointer is the whole input. Content that a macro brings from another page has the pointer of that macro. |
| `message()` | English text for people. |
| `details()` | Facts as strings. The tables below list the keys for each code. |
| `cause()` | The exception behind the issue, or `null`. Java only. |

### Severity

| Severity | Meaning | Example |
| --- | --- | --- |
| `INFO` | The output has all the content, perhaps with less style or a different structure. | Text color omitted. |
| `WARNING` | Content was dropped or replaced, a dependency is missing, or the input is off-spec. | Unsupported macro replaced with a placeholder. |
| `ERROR` | The operation failed. Empty output can also be a successful result. | Invalid JSON. |

A result succeeds exactly when it has no `ERROR` diagnostic, as `isSuccess()` tells. `hasWarnings()` is true when any diagnostic is a `WARNING`.

### Impact

| Impact | The output |
| --- | --- |
| `NONE` | Shows everything the occurrence stands for, or nothing was rendered. |
| `STYLE_OMITTED` | Has the content without its visual style. |
| `STRUCTURE_CHANGED` | Has the content in a different structure. |
| `PLACEHOLDER` | Has a label, token, or synthetic reference instead of the content. |
| `CONTENT_DROPPED` | Has no trace of the content. |

### Input codes

These describe the input, so their impact is always `NONE`.

| Code | Severity | Raised when | Details |
| --- | --- | --- | --- |
| `EMPTY_INPUT` | `ERROR` | Input is blank. | |
| `INVALID_JSON` | `ERROR` | Payload is not valid JSON, exceeds the depth-100 nesting cap, or holds a number too large to read. | `line`, `column` when known |
| `INVALID_ROOT_TYPE` | `ERROR` | Root is not a JSON object. | |
| `INVALID_ROOT_NODE` | `ERROR` | Root `type` is not `"doc"`. | `type` when present |
| `INVALID_VERSION` | `ERROR` | Root `version` is missing, fractional, or neither a number nor a numeric string. | |
| `INVALID_CONTENT` | `ERROR` | Root `content` is not an array. | |
| `UNSUPPORTED_VERSION` | `WARNING` | Root `version` is not `1`; parsing continues best effort. | `version` |
| `UNPRESERVED_JSON` | `WARNING` | Malformed JSON has no place in the AST and would be lost on write; rendering is unaffected. A `version` that isn't the integer it reads as, such as `"1"` or `1.5`, is one case. | `type`, `field` |
| `SCHEMA_VIOLATION` | `ERROR` | `AdfValidation` found content that the ADF schema rejects. The schema often allows several forms of a node, and only the errors of the closest one are reported. | `keyword` |
| `INVALID_OPTIONS` | `ERROR` | The [portable configuration](#portable-configuration) is malformed. `path()` points into the configuration, not into the document. | `line`, `column` when it is not readable as JSON |

Any parse `ERROR` means no document: `ParseResult.isSuccess()` is false and the body is empty.

### Conversion codes

Only a conversion reports these.

| Code | Severity | Impact | Raised when | Details |
| --- | --- | --- | --- | --- |
| `UNKNOWN_NODE_PLACEHOLDER` | `WARNING` | `PLACEHOLDER` | An unknown node renders under `PLACEHOLDER`. | `type` |
| `UNKNOWN_NODE_SKIPPED` | `WARNING` | `CONTENT_DROPPED` | An unknown node is dropped, either under `SKIP` or because its parent has no place for a placeholder, such as a list between its items. | `type` |
| `UNKNOWN_NODE_PRESERVED` | `INFO` | `NONE` | An unknown node renders as raw JSON under `PRESERVE_RAW`. | `type` |
| `UNKNOWN_NODE_REJECTED` | `ERROR` | `NONE` | An unknown node fails the conversion under `FAIL`. | `type` |
| `MISPLACED_NODE_DROPPED` | `WARNING` | `CONTENT_DROPPED` | A known node is dropped because its parent cannot hold it, such as a paragraph directly in a list. | `type`, `parent` |
| `UNKNOWN_MARK_DROPPED` | `WARNING` | `CONTENT_DROPPED` | An unknown mark on text, media, a paragraph, or a heading is dropped. | `type` |
| `UNSUPPORTED_MACRO` | `WARNING` | `PLACEHOLDER` | An extension renders as an `[Extension: ...]` placeholder, or a chart without its data as `[Chart: ...]`. | `extensionType`, `extensionKey` |
| `CALLBACK_FAILED` | `WARNING` | `NONE` | A resolver or renderer threw. What the output shows instead has its own diagnostic. | `callback` |
| `MEDIA_UNRESOLVED` | `WARNING` | `PLACEHOLDER` | A media node has no destination. | `id`, `reason` |
| `ATTACHMENT_UNRESOLVED` | `WARNING` | `PLACEHOLDER` | An attachment is not in the inventory or has no destination. | `fileId` or `name`, `reason` |
| `ATTACHMENT_INVENTORY_MISSING` | `WARNING` | `PLACEHOLDER`, or `NONE` when the macro carries its own fallback text | An `attachments` macro renders without an inventory. | `reason` |
| `PAGE_TREE_UNRESOLVED` | `WARNING` | `PLACEHOLDER` | A `pagetree` or `children` macro has no entries to list. | `macro`, `root`, `reason` |
| `PAGE_UNRESOLVED` | `WARNING` | `NONE`, because the title renders as text; `CONTENT_DROPPED` for an untitled entry | A page-tree entry has no destination. | `pageId`, `reason` |
| `EXCERPT_UNRESOLVED` | `WARNING` | `PLACEHOLDER` | An `excerpt-include` has no content. | `page`, `excerptName`, `reason` |
| `VISUAL_MARK_OMITTED` | `INFO` | `STYLE_OMITTED` | A visual mark has no form in the output, or a formatting mark sits beside `code`. | `type` |
| `TABLE_RESTRUCTURED` | `INFO` | `STRUCTURE_CHANGED` | A headerless table gets a header row. | `header`: `synthesized` or `promoted` |
| `LAYOUT_FLATTENED` | `INFO` | `STRUCTURE_CHANGED` | Two or more layout columns render one after another. | `columns` |

`id` appears only when the document names one. `requireSuccess()`, and methods that return a value instead of a result, such as `AdfValidation.requireValid(...)`, throw `AdfException` with these diagnostics.

## Lossy and by-design behaviours

These outcomes are expected for the selected options or for GFM limits. The [conversion codes](#conversion-codes) say which ones raise a `WARNING`.

| Behaviour | Detail |
| --- | --- |
| Visual marks dropped | Color, background, border, font size, and alignment have no GFM equivalent unless `htmlVisualMarks` is enabled. Even then, a value outside the CSS allowlist stays dropped. |
| Formatting beside `code` | Code is literal, so `strong`, `em`, and every other formatting mark on the same text is dropped. A `link` stays. |
| Misplaced nodes | A node in a parent that cannot hold it, such as a paragraph directly in a list or a table row, is dropped with a `WARNING`. Unknown nodes there are dropped too, unless the policy is `FAIL`. |
| Table HTML fallback | Tables with spans, number columns, block-level cell content, or non-canonical headers use raw HTML. |
| `GFM_PROMOTE_FIRST_ROW` row promotion | Promotion is opt-in. The default `GFM_EMPTY_HEADER` synthesizes an empty header and keeps every original row as data. |
| Editor hints | The text of a `placeholder` node, such as "Add a date", tells an author what to write, and Confluence hides it once the page is published. The output and the outline leave it out, with no diagnostic. It stays in the AST, where `walk(Placeholder.class)` finds it. |
| Media and attachment placeholders | Without an attachment inventory carrying `downloadUrl`s or resolvers, media and attachments render to inert `media:` or `attachment:` destinations. A media node with no `id` renders to a bare `media` destination. |
| Unsupported macros | No built-in or custom renderer means the node's `text` when it has one, with no diagnostic. Otherwise a placeholder. A body still renders below the placeholder. |
| Dynamic page-list macros | `pagetree` and `children` need caller-supplied hierarchy. Without it they emit tokens and are recorded in `unresolved()`. |
| Excerpts | `excerpt` renders its body. `excerpt-include` needs an `ExcerptResolver`; without one, the placeholder is recorded in `unresolved()`. Within a paragraph or a heading, an excerpt of one paragraph joins the text beside it. Any other excerpt stands on its own, between the paragraphs or headings that it splits. An excerpt can include others, up to 8 levels deep and 1,000 nested excerpts per conversion. An include past those limits, or one that would include itself, keeps the placeholder too. Pages that an `ExtensionRenderer` [includes](guide.md#including-a-whole-page) count towards the same limits. |
| Charts | Bodied charts keep caption and body data. Modern charts keep caption only because their data table is a separate node. Legacy bodyless charts lost their data, so only a label with the title stays, with a `WARNING`. |
| Migration macros | `inline-media-image` follows normal media rendering and contributes its file ID to metadata. |
| Adjacent lists | Two lists of the same Markdown kind that would merge are separated by an invisible `<!-- -->` comment, however they were produced. |
| Metadata scope | `ContentMetadata` reports what renders. A misplaced child contributes nothing, and a macro with a body adds no reference of its own, except an `excerpt`, which is a definition. |
| Heading anchors | Explicit anchors are reserved first, so a generated slug never collides with one. `ContentMetadata.headings()` covers all rendered inlines, with a macro counted by its fallback label. |
| Links within the page | `#Known-issues`, and `#ReleaseNotes-KnownIssues` from the old editor, go to the anchor of the heading "Known issues". The second form needs the page title in `DocumentContext`. The `legacyAnchorId` of an `anchor` macro goes to the anchor that the macro renders. Any other fragment stays as it is. For links to other pages, see [Links to a section](guide.md#links-to-a-section). |

## URL handling and safety

ADF input is untrusted. Link, card, media, and macro destinations are scheme-sanitized against this allow-list:

```text
http  https  mailto  tel  ftp  ftps  media  attachment
```

Unsafe schemes such as `javascript:`, `data:`, `vbscript:`, and `file:` have the scheme colon percent-encoded after control-character cleanup. The HTML table fallback also sanitizes URLs.

Caller-provided Markdown from `ExtensionRenderer` is inserted verbatim. Escape untrusted values with `ExtensionContext.escape(text)` before returning them.

`htmlVisualMarks` allowlists CSS values. A color or font size must be a hex color, a keyword, a number with an optional unit or `%`, or an `rgb()`, `rgba()`, `hsl()`, or `hsla()` call. A border needs a numeric size and an allowed color. Any other value drops that declaration and leaves the text in place, so ADF can't end a declaration or load a resource.

## CLI

```text
adf4j <command> [options] [<input-file>]
```

Input comes from `<input-file>` or stdin (also when the file is `-`) and must be UTF-8. Stdout contains only the requested output. Diagnostics and warnings go to stderr, with one line per code that shows the first occurrence and the count. With `--fail-on-unresolved`, `convert` prints one line for each unresolved dependency. `validate` instead reports every diagnostic as its stdout output. `-o` writes atomically. Help output honors the `NO_COLOR` environment variable.

| Command | Library method | Output |
| --- | --- | --- |
| `convert` | `AdfToMarkdown.convert(...)` | Markdown body by default, or full JSON with `-f json`. |
| `analyze` | `AdfAnalysis.analyze(...)` | Metadata JSON by default, or text with `-f text`. |
| `validate` | `AdfValidation.validate(...)` | Schema conformance and diagnostics as text by default, or JSON with `-f json`. |

Root flags (before any command): `-h, --help` and `-V, --version`.

Flags shared by every command:

| Flag | Effect |
| --- | --- |
| `-h, --help` | Show the command's help. |
| `-v, --verbose` | Show stack traces on error. |
| `-q, --quiet` | Suppress stderr diagnostics and warnings. `error:` lines for failures that abort the command still print. |
| `-o, --output FILE` | Write output to `FILE` instead of stdout. |
| `--compact` | Single-line JSON instead of pretty. |

The CLI is built on [aesh](https://aeshell.github.io/), which also provides shell completion and generated docs: `adf4j --aesh-completion bash|zsh|fish|pwsh` prints a completion script (`--aesh-completion-install` installs it after a prompt), and `adf4j --aesh-doc markdown|asciidoc` prints full CLI documentation. Completion scripts call the command as `adf4j`, so the binary must be on the `PATH` under that name.

### convert

| Flag | Effect |
| --- | --- |
| `-f, --format body\|json` | `body`, the default, prints the rendered output. `json` prints body, `hasWarnings`, diagnostics, metadata, and unresolved references. |
| `--config FILE` | Read the [portable configuration](#portable-configuration) from `FILE`. The other flags override it. |
| `--fail-on-warning` | Exit 4 when warnings are present. |
| `--fail-on-changes` | Exit 4 when a diagnostic has an [impact](#impact) other than `NONE`. |
| `--fail-on-unresolved` | Exit 4 when the output has unresolved dependencies, and list each one on stderr. |
| `--attachments FILE` | Supplies the attachment inventory. |
| `-t, --title TITLE` | Prepend a level-1 heading. |
| `-c, --collapse-hard-breaks` | Render hard breaks as soft breaks. |
| `-p, --escape-parentheses` | Escape literal `(` and `)`. |
| `--image-size` | Emit non-GFM image size attributes. |
| `--html-visual-marks` | Keep visual marks as inline HTML. |
| `--unknown-nodes V` | `placeholder`, `skip`, `fail`, or `preserve-raw`. |
| `--table-fallback V` | `gfm-promote-first-row`, `gfm-empty-header`, or `html`. |

`convert` also takes the [resolver flags](#resolver-flags).

### analyze

| Flag | Effect |
| --- | --- |
| `-f, --format json\|text` | Output format; `json` is the default. `text` carries the same data as one line per item. |
| `--select SECTIONS` | Comma-separated subset of `pages`, `links`, `mentions`, `attachments`, `referencedFileIds`, `unlistedAttachments`, `pageTrees`, `excerptIncludes`, `excerpts`, `headings`. Defaults to every section. |
| `--attachments FILE` | Supplies the attachment inventory, so attachment macros can contribute file IDs. |

`analyze` takes no rendering or resolver flags. It extracts metadata without rendering, so the inventory is its only input besides the document, and its diagnostics are those of the parse. To see what a conversion loses, use `convert -f json`.

### validate

| Flag | Effect |
| --- | --- |
| `-f, --format text\|json` | Output format; `text` is the default. |
| `--fail-on-warning` | Exit 4 when `--parse-only` finds a warning. Schema validation reports only errors, which exit 3. |
| `--parse-only` | Check parseability without full schema validation. |

### Resolver flags

`convert` takes these flags. Each is shorthand for one key of the [portable configuration](#portable-configuration) and replaces its value. A `*-map` file, like an `--attachments` file, holds the JSON value of its key, and a mistake in it is a usage error.

| Flag | Key |
| --- | --- |
| `--media-url TPL` | `resolvers.files.media.template` |
| `--media-map FILE` | `resolvers.files.media.urls` |
| `--attachment-url TPL` | `resolvers.files.attachments.template` |
| `--attachment-map FILE` | `resolvers.files.attachments.urls` |
| `--page-url TPL` | `resolvers.pageLinks.template` |
| `--page-map FILE` | `resolvers.pageLinks.urls` |
| `--page-title-map FILE` | `resolvers.pageLinks.titles` |
| `--page-id-map FILE` | `resolvers.pageIds` |
| `--page-tree-map FILE` | `resolvers.pageTrees` |
| `--excerpt-map FILE` | `resolvers.excerpts` |
| `--extension-map FILE` | `resolvers.extensions` |
| `--attachments FILE` | `context.attachments` |

[Configured resolvers](#configured-resolvers) describes each value. The CLI warns on stderr about each `excerpts` or `extensions` value, from a flag or from the `--config` file, because its Markdown is not sanitized.

### JSON output

`ResultJson.write(...)` gives the same JSON in Java. Its [schema](schemas/v2/operation-result.schema.json) covers every command, and `$schema` holds the `$id` of that schema, which changes when the format does. Keys and enum values have the names of the Java API.

| Command | Top-level keys |
| --- | --- |
| `convert -f json` | `$schema`, `ok`, `body`, `hasWarnings`, `diagnostics`, `metadata`, `unresolved`, `error?` |
| `analyze` | `$schema`, `ok`, `hasWarnings`, `diagnostics`, `metadata`, `error?`; `--select` filters metadata sections. |
| `validate -f json` | `$schema`, `ok`, `hasWarnings`, `diagnostics`, `error?` |

| Key | Value |
| --- | --- |
| `error` | On failure only: the first error with its code and path, and the number of errors when there are more. |
| `diagnostics[]` | `{ code, severity, impact, path, message, details }` |
| `pages`, `links`, `referencedFileIds` | Arrays of strings: page node ids, URLs, and file ids. |
| `unlistedAttachments[]` | The name of a file that an attachment macro gives by name alone and that is not in the inventory. |
| `mentions[]` | `{ id, text }`. `text` is `null` when the mention states none. |
| `attachments[]` | `{ fileId, title, mediaType, downloadUrl }` |
| `pageTrees[]` | `{ macro, root, depth, parameters }`. `macro` is `PAGETREE` or `CHILDREN`. `root` is a title or a [keyword](guide.md#expanding-page-tree-and-children-macros). `depth` is how many levels the macro lists, or `null` for all of them. |
| `excerptIncludes[]` | `{ page, excerptName, parameters }`. `page` is the macro's unnamed parameter; `parameters` holds the named ones. |
| `excerpts[]` | `{ name }` describing source excerpts. |
| `headings[]` | `{ level, text, anchor }` |
| `unresolved[]` | `{ kind, path, reason, fallback }` and the value for its kind, listed below. |

| `unresolved[].kind` | Value |
| --- | --- |
| `MEDIA` | `media`: `{ id, collection, localId }` |
| `ATTACHMENT` | `reference`, shaped like `attachments[]` |
| `UNLISTED_ATTACHMENT` | `name`, or `null` if the macro names no file |
| `ATTACHMENT_INVENTORY` | None |
| `PAGE` | `pageId` |
| `PAGE_TREE` | `reference`, shaped like `pageTrees[]` |
| `EXCERPT` | `reference`, shaped like `excerptIncludes[]` |

`reason` is `NO_ANSWER`, `MISSING_INVENTORY`, or `CALLBACK_FAILED`.

## Exit codes

| Code | Meaning |
| --- | --- |
| `0` | Success. |
| `1` | I/O error: a missing or unreadable input or map file, input that isn't UTF-8, or a failed write. |
| `2` | Usage error: unknown flag or command, invalid option value, unknown placeholder, or invalid map file. |
| `3` | Content failure: input that is blank, malformed JSON, or without a valid ADF root; an unknown node under `--unknown-nodes fail`; or a schema violation that `validate` finds. |
| `4` | Quality gate: `--fail-on-warning`, `--fail-on-changes`, or `--fail-on-unresolved`. |
| `70` | Unexpected internal error. |

Every command exits 3 on invalid input and still writes its stdout: an empty body for `convert`, empty metadata for `analyze`, and the report for `validate`. Diagnostics print as `[SEVERITY] CODE at /json/pointer: message`. A valid document with warnings exits 0 unless you add `--fail-on-warning`, `--fail-on-changes`, or `--fail-on-unresolved`.

## Distribution

Releases include GraalVM native executables for Linux, macOS, and Windows, plus a WebAssembly build.

The CLI jar is not a standalone fat jar. To run it on the JVM, put adf4j and its dependencies on the class or module path.

The WASM build exposes `convert(adf, config?)`, `analyze(adf, config?)`, and `version()`. `adf` is the JSON text or the parsed object, `config` is the [portable configuration](#portable-configuration) and results are the [JSON output](#json-output), both shared with the CLI. `analyze` reads only `context.attachments` from the configuration. Callbacks exist only in Java, so give the answers as [configured resolvers](#configured-resolvers).
