# adf4j

Java tools for Atlassian Document Format (ADF). adf4j converts Confluence and Jira rich-text JSON to GitHub-Flavored Markdown, extracts document metadata, validates ADF structure, and builds ADF documents in code.

- **Library:** three artifacts on Maven Central. Depend on the one you need. The first two bring in `adf4j-core`.
  - `dev.nthings:adf4j-markdown` converts ADF to Markdown.
  - `dev.nthings:adf4j-validation` validates documents against the ADF schema.
  - `dev.nthings:adf4j-core` parses, builds, and writes ADF, and extracts metadata.
- **CLI:** native executables for Linux, macOS, and Windows, attached to each [GitHub release](https://github.com/thiagogcm/adf4j/releases).
- **WASM:** `@nthings.dev/adf4j-wasm`, published to npm and attached to each GitHub release.

adf4j is immutable, thread-safe, dependency-light, and I/O-free. It never calls Confluence, a CDN, or a database. Page, media, attachment, and macro lookups stay in your application through resolver callbacks.

> [!WARNING]
>
> This project is maintained **WITH** AI agents assistance. While the output was reviewed and validated against a Confluence wiki containing roughly 2,000 pages, edge cases and unforeseen scenarios may remain. Please report any issues.

## Install

```xml
<dependency>
    <groupId>dev.nthings</groupId>
    <artifactId>adf4j-markdown</artifactId>
    <version>2.0.0</version>
</dependency>
```

## Convert ADF

```java
import dev.nthings.adf4j.markdown.AdfToMarkdown;

String markdown = AdfToMarkdown.create().convert(adfJson).requireSuccess().body();
```

A converter is immutable and thread-safe, so configure it once and pass what differs by document with each call:

```java
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.options.PageLink;

var converter =
    AdfToMarkdown.builder()
        .markdown(m -> m.htmlVisualMarks(true))
        .resolvers(r -> r.pageLinks(link -> PageLink.of("pages/" + link.pageId() + ".md")))
        .build();
var result = converter.convert(adfJson, DocumentContext.of(title, attachments));
```

## Build ADF

```java
import static dev.nthings.adf4j.ast.Adf.*;

import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.ast.PanelType;

var document =
    doc(
        heading(2, "Release notes"),
        paragraph(text("Shipped by "), mention("5b10a2844c20165700ede21g", "@Ana"), text(".")),
        panel(PanelType.WARNING, paragraph(text("Restart required", strong()))),
        bulletList(listItem("Faster search"), listItem("New exports")));

String json = AdfJson.write(document);
```

The compiler enforces ADF's nesting rules and most of its mark rules: a heading in a list item, a panel with no content, or alignment on a text run doesn't compile. See [Building documents](docs/guide.md#building-documents).

## CLI

Download the archive for your platform from the [latest release](https://github.com/thiagogcm/adf4j/releases/latest), extract it, and run `adf4j`.

```bash
adf4j convert doc.adf.json
cat doc.adf.json | adf4j convert -t "My Page" -o out.md
adf4j analyze --select referencedFileIds,headings doc.adf.json
adf4j validate doc.adf.json
```

Input comes from a file argument or stdin. Stdout contains only the requested output, while diagnostics go to stderr. Invalid input exits 3. Run `adf4j <command> --help` for command-specific flags.

## WASM

```bash
npm install @nthings.dev/adf4j-wasm
```

```js
import { loadAdf4j } from "@nthings.dev/adf4j-wasm";

const adf4j = await loadAdf4j();
const result = adf4j.convert(adfJsonString, { context: { title: "Page title" } });
if (!result.ok) {
  throw new Error(result.error);
}
console.log(result.body);
```

`convert` returns an outcome with `ok`, `body`, `hasWarnings`, diagnostics, source metadata, and unresolved resources. Failures include `error` and an empty body. The second argument is the optional [portable configuration](docs/reference.md#portable-configuration), which the CLI reads too. `analyze` extracts metadata without rendering.

One entry point runs in Node.js, Bun, Deno, and the browser. The npm package bundles the GraalVM Web Image loader and the compiled `.wasm`. In Vite, add the shipped plugin (`import adf4jWasm from '@nthings.dev/adf4j-wasm/vite'`) or set `optimizeDeps.exclude: ['@nthings.dev/adf4j-wasm']`. See the [package README](adf4j-wasm/src/npm/README.md) for bundler, runtime, and self-hosting details.

## Chrome extension

`adf4j-chrome-ext` is a local Manifest V3 extension for Confluence Cloud. It adds a floating `Copy as markdown` button to detected Confluence pages, fetches the published page body as `atlas_doc_format`, converts it with `adf4j-wasm`, and writes Markdown to the clipboard.

Build the unpacked extension with `just chrome-ext`, then load `adf4j-chrome-ext/dist` from `chrome://extensions`.

## Documentation

| Doc | Use it for |
| --- | --- |
| [Getting started](docs/getting-started.md) | Install, convert a first document, inspect results, and run the CLI. |
| [Guide](docs/guide.md) | Resolver patterns, macros, attachments, options, and AST usage. |
| [Reference](docs/reference.md) | Complete option, mapping, diagnostic, safety, CLI, and exit-code tables. |
| [Migrating to 2.0](docs/migration-2.md) | What changed from 1.x in the Java API, the CLI, and the npm package. |
| [Architecture](docs/architecture.md) | Internal design for contributors and advanced integrators. |

The local [ADF spec snapshot](docs/spec/README.md) mirrors Atlassian's format for offline reference.

## Build from source

The repository uses [`just`](https://just.systems) as its task runner. Local development and CI run the same recipes, and `just` alone lists them. The recipes for Node need version 24 or newer.

```bash
just verify     # compile, test, coverage gate, and format checks
just native     # GraalVM native CLI executable
just wasm       # GraalVM WASM web image
just chrome-ext # unpacked Confluence Cloud Chrome extension
```

Each recipe wraps the Maven wrapper, so `./mvnw verify` also works.

## Release

Releases use JReleaser and GitHub Actions. See [RELEASE.md](RELEASE.md).

## License

[Apache-2.0](LICENSE).
