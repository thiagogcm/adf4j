# adf4j-wasm

WebAssembly build of [adf4j](https://github.com/thiagogcm/adf4j), callable from Node.js, Bun, Deno, or a browser with no JVM. It converts Atlassian Document Format (ADF) JSON to GitHub-Flavored Markdown.

```bash
npm install @nthings.dev/adf4j-wasm
```

The same entry point works everywhere; `loadAdf4j()` detects the runtime and loads the matching assets. The first call boots the ~4 MB module once and caches it, so reuse the resolved API.

## Node.js, Bun, Deno

```js
import { loadAdf4j } from "@nthings.dev/adf4j-wasm";

const adf4j = await loadAdf4j();

const result = adf4j.convert({
  version: 1,
  type: "doc",
  content: [
    {
      type: "paragraph",
      content: [{ type: "text", text: "Hello from ADF" }],
    },
  ],
});

if (!result.ok) {
  throw new Error(result.error);
}
console.log(result.body);
```

CommonJS works too on Node 22+ and Bun (`const { loadAdf4j } = require('@nthings.dev/adf4j-wasm')`). Deno needs read access to the bundled assets: `deno run --allow-read your-script.js`.

## Vite

Vite pre-bundles dependencies for dev, which rewrites the package's internal asset URLs and would stop the `.wasm` from loading. Exclude the package from pre-bundling. The package ships a one-line plugin that does exactly this:

```js
import { defineConfig } from "vite";
import adf4jWasm from "@nthings.dev/adf4j-wasm/vite";

export default defineConfig({
  plugins: [adf4jWasm()],
});
```

Or set it by hand instead of using the plugin:

```js
export default defineConfig({
  optimizeDeps: { exclude: ["@nthings.dev/adf4j-wasm"] },
});
```

Then call it from your app code. Vite emits the generated JavaScript and `.wasm` as build assets automatically:

```js
import { loadAdf4j } from "@nthings.dev/adf4j-wasm";

const adf4j = await loadAdf4j();
console.log(adf4j.convert(adfJsonString).body);
```

Both dev (`vite`) and production (`vite build`) work with no other configuration.

## Other bundlers

The package references its assets with static `new URL('./asset', import.meta.url)` expressions, so webpack 5, Rollup, esbuild, and Parcel emit and resolve them without extra configuration. If a bundler relocates the assets in a way the loader cannot find, point it at the served URLs:

```js
await loadAdf4j({ imageUrl: "/adf4j-wasm.js", wasmUrl: "/adf4j-wasm.js.wasm" });
```

To self-host the assets (for example by copying them into a `public/` directory), resolve them from the package's subpath exports:

```js
import imageUrl from "@nthings.dev/adf4j-wasm/adf4j-wasm.js?url";
import wasmUrl from "@nthings.dev/adf4j-wasm/adf4j-wasm.js.wasm?url";

await loadAdf4j({ imageUrl, wasmUrl });
```

In Node.js, pass file URLs for custom assets. Without a `wasmUrl`, the loader takes the module beside your `imageUrl`. A failed load rejects with its cause, and the next call to `loadAdf4j` tries again. The loader has no timeout.

## API

| Call | Result |
| --- | --- |
| `convert(adf, config?)` | Conversion outcome with Markdown, source metadata, diagnostics, and unresolved resources. |
| `convertBody(adf, config?)` | Lightweight conversion outcome with only `ok`, `body`, and `error` (on failure), skipping metadata/diagnostics serialization. |
| `createConverter(config?)` | Reusable converter (`convert(adf, context?)`, `convertBody(adf, context?)`) that parses options and resolvers once. |
| `analyze(adf, config?)` | Source metadata and parse diagnostics, without rendering. Reads only `context.attachments` of `config`. |
| `version()` | Package version. |

`adf` is a JSON string, or the parsed object, such as a rich text field in a response of the Jira REST API. Both operations expose `ok`, `hasWarnings`, and `diagnostics`. Failure includes `error`, the first error with its code and path; failed conversion always has an empty body. TypeScript narrows the outcome on `ok`.

```js
const config = {
  markdown: { collapseHardBreaks: true, tableFallback: "GFM_EMPTY_HEADER" },
  resolvers: { pageLinks: { template: "pages/{pageId}.md" } },
  context: {
    title: "Quarterly report",
    attachments: [
      {
        fileId: "file-1",
        title: "report.xlsx",
        downloadUrl: "https://example.com/downloads/report.xlsx",
      },
    ],
  },
};
const analysis = adf4j.analyze(adfJsonString, config);
if (!analysis.ok) throw new Error(analysis.error);
console.log(analysis.metadata.referencedFileIds);

const result = adf4j.convert(adfJsonString, config);
if (!result.ok) throw new Error(result.error);
console.log(result.body);
```

Omitted attachments mean the inventory is unknown; `[]` is authoritative. Unknown configuration keys and wrong field types return a result with `ok: false` and an `INVALID_OPTIONS` diagnostic, whose `path` points into the configuration.

`resolvers` holds the URLs, page trees, excerpts, and extension templates that a document only points to. The [reference](https://github.com/thiagogcm/adf4j/blob/main/docs/reference.md#configured-resolvers) describes each key. Resolver callbacks exist only in Java.

Conversion results also contain:

| Field | Meaning |
| --- | --- |
| `metadata` | What the document contains and refers to: pages, links, mentions, attachments with their file ids, names of files without an id, macros, excerpts, and headings. |
| `unresolved` | One entry per missing output dependency: `{ kind, path, reason, fallback }`, and the value that identifies it, such as `media` or `pageId`. `kind` discriminates the TypeScript union. |
| `hasWarnings` | At least one `WARNING`: content was lost or replaced, or a dependency is missing. This does not indicate success. |
| `diagnostics` | One entry per occurrence: `{ code, severity, impact, path, message, details }`. `code` is stable, `path` is a JSON Pointer, and `impact` says what the occurrence did to the output. |

The package exports `conversion-options.schema.json` and `operation-result.schema.json` for editors and automated consumers. Every result states the URL of its schema in `$schema`. Java exception causes never appear in portable output.
