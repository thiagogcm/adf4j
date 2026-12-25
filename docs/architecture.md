# Architecture

This document describes adf4j internals for contributors and advanced integrators. For first use, see [Getting started](./getting-started.md). For integration recipes, see the [Guide](./guide.md). For option, mapping, diagnostic, and CLI tables, see the [Reference](./reference.md).

## Design goals

1. **Correct GFM output:** Prefer valid GitHub-Flavored Markdown. Use HTML, placeholders, or diagnostics when GFM cannot express the ADF construct.
2. **Visible loss:** Report each occurrence once, with its cause, its position, and what it did to the output.
3. **Safe defaults:** Treat ADF as untrusted input. Bound parser depth, sanitize URL schemes, and isolate callback failures.
4. **Small public API:** Export a focused JPMS surface and keep implementation packages internal.
5. **Reusable converters:** A converter is immutable and holds only options and callbacks. What differs by document arrives with each call. The pipeline behind it is process-wide and stateless.

## System context

adf4j is an embeddable transformation library. It accepts an ADF JSON string, a `ParseResult`, or a parsed `AdfDocument`, then returns Markdown plus metadata and diagnostics. It also writes an `AdfDocument` back to ADF JSON, whether parsed or built with `Adf`. It does not perform network, filesystem, or database I/O.

```mermaid
flowchart LR
    src["ADF JSON<br/>(Confluence / Jira)"] --> api["AdfToMarkdown"]
    api --> engine["Conversion engine"]
    engine --> md["GFM Markdown"]
    engine --> meta["ContentMetadata"]
    engine --> diag["Diagnostics"]
    engine -->|resolver callbacks| host["Host application"]
    host -->|URLs, page trees, excerpts| engine
    host -->|ADF, DocumentContext| api
    cli["adf4j-cli"] --> api
    wasm["adf4j-wasm"] --> api
```

The host application owns Confluence access, CDN URLs, page hierarchy, and macro-specific data. adf4j owns parsing, analysis, Markdown rendering, escaping, and diagnostics.

## Module and package structure

```mermaid
flowchart BT
    markdown["adf4j-markdown"] --> core["adf4j-core"]
    validation["adf4j-validation"] --> core
    cli["adf4j-cli"] --> markdown
    cli --> validation
    wasm["adf4j-wasm"] --> markdown
```

| Artifact | JPMS module | Role |
| --- | --- | --- |
| `adf4j-core` | `dev.nthings.adf4j.core` | AST, parser, writer, and renderer-neutral analysis. |
| `adf4j-markdown` | `dev.nthings.adf4j.markdown` | Markdown renderer and its options. |
| `adf4j-validation` | `dev.nthings.adf4j.validation` | Validation against the bundled ADF schema. |
| `adf4j-cli` | None | Command-line wrapper over the library, shipped as native executables. |
| `adf4j-wasm` | None | Optional WebAssembly packaging under the `wasm` profile. |
| `adf4j-integration-tests` | One per library artifact | Small modular applications, each with a single library artifact as its only dependency, and the examples of the documentation. |

Only the three library artifacts are published to Maven Central. `adf4j-markdown` and `adf4j-validation` require `adf4j-core` transitively, and each exports the one package named after it. `adf4j-core` exports the rest.

`adf4j-integration-tests` sees the library the way an outside application does. A missing export, a missing `requires transitive`, or a wrong dependency scope fails its build.

Its `documentation` module checks the examples in `README.md` and `docs`. It compiles and runs the Java examples, and reads the JSON ones. A Java example uses the imports that its page has shown so far, plus the names in `ExampleContext`. One that must fail has the info string `java does-not-compile`. The tests of `adf4j-cli` run the CLI examples, and compare the flags in the [reference](reference.md#cli) with the help of each command.

| Package | Contains |
| --- | --- |
| `dev.nthings.adf4j` | `AdfJson` and `AdfAnalysis`. |
| `dev.nthings.adf4j.ast` | Public AST records. |
| `dev.nthings.adf4j.markdown` | `AdfToMarkdown` and its builder, `MarkdownResult`, `TableFallback`, the portable `ConversionOptions`, and the Markdown-valued hook `ExtensionRenderer` with its `ExtensionContext`. |
| `dev.nthings.adf4j.options` | Renderer-neutral `UnknownNodePolicy`, `DocumentContext`, and the resolver hooks. |
| `dev.nthings.adf4j.result` | `ResultJson`, `ConversionResult`, `ParseResult`, `Diagnostic`, `UnresolvedResource`, `AnalysisResult`, `ValidationResult`, `AdfException`. |
| `dev.nthings.adf4j.metadata` | `ContentMetadata` and the values it lists, such as `AttachmentReference` and `OutlineHeading`. |
| `dev.nthings.adf4j.validation` | `AdfValidation` and the bundled ADF schema. |

Packages named `internal` are implementation detail. JPMS enforces that boundary: `adf4j-core` exports the internal packages its two siblings need to those modules only. Integrators should use `AdfToMarkdown`, `AdfJson`, `AdfAnalysis`, and `AdfValidation` plus the public option, result, metadata, and AST types.

## The conversion pipeline

`AdfPipeline` analyzes and renders a `ParseResult`, and it is renderer-neutral. `AdfToMarkdown` binds it to one `MarkdownAdfRenderer`. Neither holds state, so the whole process shares them. Each call passes its `DocumentContext`, `UnknownNodePolicy`, `ResourceResolvers`, and renderer backend, building a fresh `AttachmentInventory` and `RenderEnvironment`.

```mermaid
flowchart LR
    json["ADF JSON"] --> parse["Parse<br/>AdfParsingService"]
    parse --> ast["AdfDocument + parse diagnostics"]
    options["Converter options +<br/>DocumentContext"] --> analyze
    options --> render
    ast --> analyze["Analyze<br/>AdfDocumentAnalyzer"]
    analyze --> outline["Heading outline"]
    analyze --> metadata["ContentMetadata"]
    outline --> render["Render<br/>AdfDocumentRenderer"]
    ast --> render
    render --> body["Markdown body"]
    parse --> merge["Merge diagnostics"]
    render --> merge
    merge --> result["MarkdownResult"]
    metadata --> result
    body --> result
```

Phases:

| Phase | Component | Output |
| --- | --- | --- |
| Parse | `AdfParsingService` | `AdfDocument` plus parse diagnostics. |
| Analyze | `AdfDocumentAnalyzer` | Heading outline and `ContentMetadata`. |
| Render | `AdfDocumentRenderer` | Markdown body, unresolved resources, and render diagnostics. |

Analysis precedes rendering because rendering can depend on global document facts. A table-of-contents macro needs all headings, and heading anchors must be unique before the first rendered line. Analysis reports no diagnostics, because only a renderer knows what its output loses.

Public methods expose the pipeline at different depths:

- `AdfJson.parse()` runs parse only.
- `AdfAnalysis.analyze()` runs parse and analyze. It lives in `adf4j-core` and needs no renderer.
- `AdfToMarkdown.convert()` runs all three phases.

`analyze` and `convert` skip the parse when they take a `ParseResult` or an `AdfDocument`, and each has an overload that takes the `DocumentContext`. `convert(ParseResult)` lets callers parse once and render many times, under different converters, while preserving parse diagnostics in every render result.

## Phase 1: Parsing

`JsonReader` turns the text into plain maps and lists, `RootValidator` checks the document envelope, and `AdfAstParser` builds the AST from the maps.

```mermaid
flowchart TB
    raw["Raw JSON"] --> read["JsonReader<br/>depth capped at 100"]
    read --> validate["RootValidator"]
    read -->|invalid JSON| invalid["ParseResult with no document"]
    validate -->|any ERROR| invalid
    validate --> ast["AdfAstParser"]
    ast --> known["Known type -> typed record"]
    ast --> unknown["Unknown type -> Unknown* node with raw JSON"]
    ast --> unpreserved["Malformed JSON -> UNPRESERVED_JSON warning"]
    known --> result["ParseResult"]
    unknown --> result
    unpreserved --> result
```

Robustness checks:

- Blank input yields no document and an `EMPTY_INPUT` error. Invalid JSON yields no document and `INVALID_JSON`. Neither throws.
- Nesting is capped at depth 100, and a number at 1,000 characters.
- Root validation reports missing document, invalid root type, invalid root node, invalid version, invalid content, and unsupported version.
- Unsupported version is a warning; parsing continues best effort.

### AST type model

The AST is a sealed hierarchy of immutable records:

- `AdfNode` permits `AdfDocument`, `AdfBlock`, and `AdfInline`, plus the views `AdfCard`, `AdfExtension`, and `AdfMedia`, which carry the accessors of nodes that span blocks and inlines.
- `AdfBlock` covers paragraphs, headings, lists, tables, media, cards, layout, extensions, and `UnknownBlock`.
- `AdfInline` covers text-adjacent inline constructs and `UnknownInline`.
- `AdfMark` is a separate hierarchy for marks that decorate text and media, including `UnknownMark`.
- `AdfUnknown` covers `UnknownBlock`, `UnknownInline`, and `UnknownMark`, with their `type()`, `attrs()`, and `rawJson()`.
- `BlockCard` and `EmbedCard` are both blocks and inlines, because they occur inside paragraphs too.
- Sealed `*Content` interfaces such as `PanelContent` name the node types the schema allows inside each container. They are stricter than the schema in the places it leaves open: `blockTaskItem` children after the second, and `mediaSingle` and the column count of `layoutSection` inside `bodiedSyncBlock`. `Adf` takes them as parameter types, so built documents get their nesting checked at compile time, and non-empty containers take their first child as a separate parameter. `TextMark`, `ParagraphMark`, `HeadingMark`, and `MediaMark` do the same for marks.

A record mirrors its JSON node. It stores the complete `attrs` as `Attributes`, its `content` in source order, and its `marks`, whether or not the schema allows them there. Typed accessors such as `Heading.level()` and `Table.rows()` are lenient views over that data: they coerce scalars, read closed value sets as enums, apply defaults, and hide off-schema children, without changing what is stored. `AdfMedia`, `AdfCard`, and `AdfExtension` define the accessors shared by several node types, such as `AdfMedia.sourceType()` for the media `type` attribute. Markdown policy stays in the renderer.

Records defensively copy collections. `Adf` is the way to construct them: its factories supply the `attrs` a node requires, and `LocalIds` derives the required `localId`s from each node's content, so rebuilding is deterministic. `Attributes` holds plain JSON values and normalizes numbers, so equal documents compare equal and numbers beyond `long` and `double` keep every digit.

`AdfNode.walk`, `AdfDocument.nodeAt`, and `AdfDocument.rewrite` work on that structure alone: they visit every child that `content` holds, whether or not the schema allows it. `ChildNodes` is the one place that rebuilds a container with other children. The analyzer has its own walk, because it follows only the children that render.

### Unknown node handling

Unknown block and inline nodes keep their raw JSON in `Unknown*` nodes. The parser is the only code that decides what is unknown: `UnknownBlock.of(rawJson)` and its siblings read the JSON through it, so a node built in code equals the one that parsing returns, and it always holds writable JSON. Rendering behavior is deferred to `UnknownNodePolicy`. Unknown marks have no standalone rendering form, so they are always dropped with a warning.

### Writing

`AdfJson.write` turns an `AdfDocument` back into ADF JSON with `AdfJsonWriter`. A parsed document writes back as the same JSON, ignoring key order, null-valued keys, and empty `attrs`, `content`, or `marks`, and comparing numbers by value. Unknown nodes and marks write their raw JSON.

The parser reports anything that guarantee cannot cover as one `UNPRESERVED_JSON` warning: non-object array elements, unknown keys, and values of the wrong JSON type on structural fields. These occur only in malformed input. Duplicate keys are the one silent exception: `JsonReader` keeps the last value before the AST sees the node.

### Validation

`AdfValidation` checks the JSON tree, not the AST, so it sees what the parser would tolerate. The schema lists every node that a place allows in one `anyOf`, and a standard validator reports the errors of every branch: dozens for one mistake, or thousands when it is deeply nested. `TypedAnyOf` replaces that keyword. It evaluates only the branches whose `type` matches the node and reports the closest one. This also keeps the time to validate from doubling with each level of nesting. It never changes whether a document is valid.

`validate(AdfDocument)` checks the JSON that `AdfJson.write` gives, so a document nested past the parser's limit is `INVALID_JSON`: nothing could read that JSON back.

## Phase 2: Analysis

Analysis extracts information known before rendering:

- Heading outline and unique anchors.
- References to pages, external links, mentions, media, attachments, page-tree macros, and excerpt includes.
- Excerpt definitions.

`AdfDocumentAnalyzer` runs one `AdfNodeWalker` pass, which hands it every block and inline in document order, with its JSON Pointer. It passes each to two independent collectors:

| Collector | Purpose |
| --- | --- |
| `AdfHeadingCollector` | Builds heading text, anchors, and TOC level ranges. |
| `AdfContentMetadataExtractor` | Builds `ContentMetadata` in document order. |

The text of a heading is what the output shows, and only a `PageLinkResolver` knows the title of a smart link. In a conversion, the heading collector therefore asks the `ResourceResolver` for the titles of the cards in headings before rendering starts. The renderer reuses those answers.

The walker is the single home for what a node's children are, and it follows the renderer: it skips what never renders, such as a stray child of `mediaSingle` or the marks in a code block. Metadata therefore reports what renders. A macro with a body renders a placeholder over that body and never expands, so the macro itself references nothing, though its body does. The one exception is an `excerpt`, which counts as a definition. The extractor also reads the `AttachmentInventory`, so an inventoried file's reference carries its `downloadUrl`, and an `attachments` macro references every entry. A `viewpdf` macro with only a file name that the inventory lacks has no file id, so its name goes to `unlistedAttachments`.

The heading collector records all explicit anchors during the walk and reserves them before generating slugs, so a slug avoids an anchor wherever it sits in the document. Heading text covers every inline the heading renders, with a space only where the renderer also adds one, beside an image. A resolver's or custom renderer's answer isn't known yet, so a macro counts with its fallback label. An unknown inline counts as its `UnknownNodePolicy` renders it, and `AdfAnalysis` uses `PLACEHOLDER`, the converter's default. `HeadingOutline.anchorOf` finds the anchor behind a fragment that Confluence wrote, for a link within the document and, through `AnalysisResult.anchorOf`, for a link from another one. It compares letters and digits only, because the two editors treat spaces and punctuation in different ways.

`ContentMetadata` is a public deliverable. It lets callers build link graphs, search indexes, navigation sidebars, and fetch plans without rendering.

### Confluence layer

Confluence-specific knowledge is isolated, and all of it is internal:

- `internal.analyze.ConfluenceMacro` classifies an extension node from its type, key, and parameters. It is the single place macro parameters are normalized, and both analysis and rendering switch over its sealed cases.
- `internal.AttachmentInventory` indexes the caller's `DocumentContext.attachments()` for one call. It is keyed by `fileId`, with a separate title index for macros, and it distinguishes an unknown inventory from an empty one.
- `internal.AttachmentReferences` resolves a macro to an attachment and classifies images from MIME types and file names.
- `internal.ConfluenceSupport` finds the page or folder that a link points at, from its URL or its metadata. It decodes the id in a short link, or the space and title in a link without an id.

The AST stays product-neutral. Page links are decided in one place, `ConfluenceSupport.linkedPage`, shared by metadata extraction and `PageLinkResolver` rewriting. Its `LinkedPage` holds an id or only a title. For a title, `ResourceResolver` asks the `PageIdResolver` for the id before the `PageLinkResolver`, while metadata extraction, which has no resolver, keeps the URL as a plain link.

## Phase 3: Rendering

Shared rendering contracts live in `internal.render` (`AdfDocumentRenderer`, `RenderEnvironment`, `RenderEvents`); a backend returns only its body, and the pipeline reads diagnostics and unresolved lookups from `RenderEvents`, while the Markdown backend lives in `markdown.internal`. `MarkdownAdfRenderer` walks the AST with the precomputed heading outline and the converter's `MarkdownOptions` and extension renderers. It is stateless, and each call gets a fresh `RenderSession`.

Key state:

- `RenderEnvironment` is the renderer-neutral bundle built by `AdfPipeline`: heading outline, `DocumentContext`, `UnknownNodePolicy`, `AttachmentInventory`, `ResourceResolver`, `RenderEvents`, and the anchors in use. A document that an extension renderer includes gets its own outline, context, and inventory, and shares the rest. That keeps its anchors unique and its diagnostics in the same report.
- `RenderSession` wraps `RenderEnvironment` with Markdown-specific state: `MarkdownOptions` and the extension renderers.
- `RenderContext` is the immutable cursor. It holds the `RenderSession`, the `InlineSite` (`BODY`, `GFM_CELL`, or `HEADING`) that changes on descent and decides hard-break form, whether output there starts a line and so needs its block markers escaped, and the JSON Pointer of the node being rendered. The per-render `ResourceResolver` memoizes the answers for excerpts and cards, cuts cycles of excerpts and included documents, and limits how deep and how often they nest. Renderers descend through `children` and `at`, which take each pointer from the child's index in its parent's `content`, so every report locates content by position, never by object identity. `children` also reports each child that its parent cannot hold, so nothing leaves the output unnoticed. Content from another page has no position in the source, so `RenderContext.path()` is the macro that includes it.
- `RenderEvents` collects what the render reports: one diagnostic per occurrence, in rendering order, and the unresolved dependencies among them. It is the only source of loss diagnostics.
- `ExtensionCall` is one extension being rendered. It asks the custom renderers in order, serves as their `ExtensionContext`, and renders the body at most once, so a renderer that reads the body and declines reports nothing twice. Other lookups are renderer-neutral and live in `ResourceResolver`, and renderers record what stays unresolved after every fallback.
- `MarkdownWriter` escapes literal text under the render's `escapeParentheses` value.

`BlockRenderer` is the hub. It dispatches each block and renders the simple containers itself. Lists, tables, media, macros, cards, and marks each have a renderer. All state is in the `RenderContext`, so the renderers are static and call each other to recurse into nested blocks. `InlineRenderer` renders inline runs. It merges adjacent text nodes whose marks render identically, compared by rendered form rather than by the marks themselves, so a run gets one set of delimiters, and it tracks whether the next node starts a line. `InlineJoiner` joins the runs. It writes bold, italic, and strikethrough as Markdown delimiters where every CommonMark version reads them as markup, which depends on the characters on both sides, and as HTML tags elsewhere. Whole blocks from an excerpt split the run, so that each side is a paragraph of its own. The joiner also breaks a bare URL that would take the Markdown after it into GitHub's automatic link.

List subtrees render relative to their own starting column. Each parent list item indents its child blocks once by the width of its marker and following space, including lists inside panels, blockquotes, and expand containers. Task checkboxes are paragraph content, so their continuation indent comes from the two-character bullet prefix.

`MarkdownBlocks` joins and indents rendered blocks. Adjacent lists of the same Markdown kind are separated by an invisible `<!-- -->` comment, because blank lines alone merge them into one loose list. The check reads the rendered Markdown, not the AST, so it sees through transparent containers such as layouts and excerpts, and through every macro that expands to a list. A list nests in an item without a blank line only when CommonMark lets it interrupt a paragraph, which the rendered Markdown decides too.

### GFM fallback strategy

The renderer prefers native GFM and falls back only when needed:

- Complex tables use HTML. Each cell renders as a Markdown document, and `HtmlTableRenderer` converts it with CommonMark, so a cell supports whatever the body does.
- Visual marks drop by default or become inline HTML with `htmlVisualMarks`.
- Missing media and attachment URLs become inert placeholders.
- Unsupported macros become placeholders with diagnostics.
- Hard breaks adapt to heading, table-cell, or body context.

The complete behavior list is in [Lossy and by-design behaviours](./reference.md#lossy-and-by-design-behaviours).

### Text and URL safety

`MarkdownWriter` centralizes escaping and block-marker neutralization of literal text, and `MarkdownText` holds what no option changes: destinations, code spans, and code fence sizing. A blank line ends most Markdown and HTML constructs and leaves the rest to be read as Markdown. So whatever builds a one-line construct, such as a label, a code span, or an HTML attribute, also replaces the line breaks in it, and `LiteralTextOracleTests` checks that no text adds structure.

URL destinations are scheme-sanitized before output. `htmlVisualMarks` allowlists CSS values and drops anything else. `ExtensionRenderer` is the exception, because its Markdown is inserted verbatim.

## Extensibility model

The `resolvers` section of the builder takes functional hooks for caller-owned data:

| Hook                | Caller supplies            |
| ------------------- | -------------------------- |
| `FileResolver`      | Media and attachment URLs. |
| `PageLinkResolver`  | Page URLs and titles.      |
| `PageIdResolver`    | Page ids by title.         |
| `PageTreeResolver`  | Page hierarchy entries.    |
| `ExcerptResolver`   | Excerpt blocks.            |
| `ExtensionRenderer` | Custom extension Markdown. |

Each resolver takes one request, a sealed interface that only `internal.Requests` implements, so a request can gain accessors without breaking a resolver. Every request carries the JSON Pointer of the node that needs the answer, and the `DocumentContext` of the document being converted. One converter can therefore serve a whole export, although its hooks are fixed when it is built.

Hooks that throw emit `CALLBACK_FAILED` and use normal fallback. Returning `null`, a blank URL, or a blank page id declines a resource lookup. An `ExtensionRenderer` receives the `AdfExtension` node and an `ExtensionContext`, and declines with `null` too. Non-null answers are authoritative. The attachment inventory is data rather than a hook: `DocumentContext.attachments()`, where `null` means unknown and a list is authoritative.

The internal `ResourceResolvers` groups the renderer-neutral hooks, so the pipeline takes them without knowing the backend.

The [portable JSON](#portable-json) can describe the same hooks as data. `ConfiguredResolvers` turns that data into ordinary callbacks, so nothing after `ConversionOptions.toBuilder()` knows where an answer came from.

## Error handling and diagnostics

adf4j reports most problems as data:

| Type | Carries |
| --- | --- |
| `ParseResult` | Parse diagnostics and the document, present exactly when the parse succeeded. |
| `MarkdownResult` | Body, metadata, diagnostics, and unresolved resources. |
| `Diagnostic` | Code, impact, one path, message, details, optional cause. The code fixes the severity. |
| `UnresolvedResource` | The typed reference that has no answer, its path, reason, and fallback. |

The [reference](./reference.md#diagnostics) defines every code, severity, and impact.

Every type here is a sealed interface over a record in an `internal` package. Callers cannot build one in a state that the library never produces, and new facts can join it without breaking them. `ConversionResult` stays open, so that another renderer can define its own result. `CallbackTracker` reports failures into the same list as the renderers, so a failure precedes the unresolved dependency it caused. `UnknownNodePolicy.FAIL` returns a failed result: `RenderEvents` records each rejected node as an `ERROR`, and the pipeline then discards the body. No exception passes through the caller's callbacks.

`AdfException` is the only exception that adf4j throws for bad data. It extends `RuntimeException`. `IllegalArgumentException` and `NullPointerException` mean that the calling code misused the API.

## Portable JSON

The CLI and the WASM build share two documents. Each has one public class and one schema in `docs/schemas/v2`, which the npm package also ships.

| Document | Class | Artifact |
| --- | --- | --- |
| Result of any operation | `ResultJson` writes it | `adf4j-core` |
| Configuration of a conversion | `ConversionOptions` reads it | `adf4j-markdown` |

They are apart because a configuration names Markdown options, while a result can come from an analysis or a validation that has no renderer. Keys and enum values are the names of the Java API. The golden tests check every result against its schema, and the tests of `ConversionOptions` check that the reader and the schema agree. A change that breaks a consumer gets a new version folder, and so a new `$schema` value.

`OptionsReader` walks the configuration with `OptionValue`, which knows where each value is. That is how an error names the full key and points to the value. The CLI has no reader of its own: `CliConfig` puts the value of each flag at its key in the configuration, and maps the path of an error back to the flag.

## Concurrency and lifecycle

`AdfToMarkdown` is immutable and thread-safe. An instance is just its options and callbacks over the one static `AdfPipeline`. A `Builder` is mutable and not thread-safe, and a converter keeps no reference to it. `AdfJson` and `AdfAnalysis` are static in the same way. The pipeline, parser, analyzer, and renderer are stateless, and per-call mutable state, such as a `RenderSession` or the report of an `AdfAstParser`, is created fresh and never shared.

Recommended lifecycle:

1. Build a converter once, share it freely across threads, and pass each document with its `DocumentContext`.
2. When a callback depends on the page being converted, derive a converter for that page with `toBuilder()`. There is nothing to build beyond the instance itself.
3. To render one document with several converters, parse once with `AdfJson.parse()` and pass the `ParseResult` to each converter.

## Dependencies and packaging

The library targets JDK 25 and uses:

| Dependency | Used by | Purpose |
| --- | --- | --- |
| Jackson | `adf4j-validation` | The JSON tree that json-schema-validator reads. |
| CommonMark plus GFM extensions | `adf4j-markdown` | Markdown parsing and HTML conversion for table fallback (`markdown.internal`). |
| json-schema-validator | `adf4j-validation` | Schema validation in `AdfValidation`. It logs through SLF4J, so the CLI binds the no-op provider. |
| JSpecify | All three | Nullness annotations. |

`adf4j-cli` is a thin wrapper built on [aesh](https://aeshell.github.io/). Commands are annotated classes; the aesh annotation processor generates command metadata and field accessors at compile time (plus the matching `META-INF/native-image` configs), so command parsing stays reflection-free in the native image. The CLI reads its configuration files with Jackson in tree mode. Release artifacts are native executables plus the optional WASM build. The CLI jar is not a fat jar.

## Key design decisions

| Decision | Rationale | Trade-off |
| --- | --- | --- |
| Parse, analyze, render pipeline | Rendering needs global heading and metadata facts. | One extra tree traversal. |
| Sealed AST records | Compile-time exhaustiveness and immutable data. | Adding a node type touches exhaustive switches. |
| Unknown nodes preserved | Forward compatibility with newer ADF. | Larger public AST surface. |
| Records keep raw `attrs` behind typed accessors | Lossless by construction, with one source of truth. | Accessors coerce on each read. |
| Wide `AdfBlock`/`AdfInline` children | Off-schema input stays renderable. | Record constructors accept any nesting. |
| `Adf` factories typed by sealed `*Content` and mark interfaces derived from the schema | The compiler enforces nesting and marks. | Attribute ranges and context rules, such as alignment inside a panel, stay unchecked. `List` overloads check required children at runtime. |
| `localId`s derived per node in `doc` | Rebuilt documents write the same JSON, and an item's id ignores its state and other items. A hash of the whole document would change every id on any edit. | `doc` and `append` rebuild the tree, editing an item changes its id, and a list's id depends on its position. |
| `withX` methods on records for optional attributes | Immutable, discoverable, and consistent with `DocumentContext` and `AttachmentEntry`. | Only common attributes have one; the rest go through `Attributes.with`. |
| One analysis walk with two collectors | Metadata and outline share traversal cost. | The collectors must stay independent, and the walker must track what the renderer renders. |
| Own JSON reader and writer in `internal.json` | With Jackson the WASM module is four times as large, and its size sets its load time. Users of `adf4j-core` and `adf4j-markdown` get no JSON library. | About 450 lines to maintain. The tests compare them with Jackson on edited JSON. |
| `JsText` copies text between JavaScript and WASM | GraalVM's own conversions took almost half of the time of a conversion. | It calls exports that GraalVM does not document, so a new version can break it. The npm package tests catch that. |
| List separation reads rendered Markdown | It sees through transparent containers and macros that expand to lists. | It depends on the output's line shape, not the AST. |
| Diagnostics as data | Callers can inspect quality without catching exceptions. | Callers must check `hasWarnings()` or severity. |
| Guarded resolver callbacks | I/O and environment state stay in the host application. | Callers must implement resolvers for real URLs and page trees. |
| JPMS encapsulation | Stable public API over changeable internals. | Internals are unavailable to integrations. |
| Immutable converter over a shared stateless pipeline | Thread-safe, and one converter serves a whole export. | A call with different options needs another converter. |
| `DocumentContext` per call | A title or an inventory never leaks from one document into the next. | Two overloads for each kind of input. |
| Options built in sections through one builder | One route to each setting, grouped like the portable JSON, and new settings break no caller. | Options cannot be passed around on their own, except as JSON. |
