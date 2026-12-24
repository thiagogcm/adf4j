# Getting started

This page gets one ADF JSON document converted to GitHub-Flavored Markdown. For resolver recipes and deeper concepts, use the [guide](./guide.md). For complete tables of options, mappings, diagnostics, and CLI flags, use the [reference](./reference.md).

## Requirements

adf4j requires **JDK 25**. To convert ADF to Markdown, depend on `adf4j-markdown`:

```xml
<dependency>
  <groupId>dev.nthings</groupId>
  <artifactId>adf4j-markdown</artifactId>
  <version>2.0.0</version>
</dependency>
```

Each artifact is a JPMS module. The other two require `adf4j-core` transitively, so one dependency and one `requires` line are enough for each task:

| Task | Artifact | Module | Packages |
| --- | --- | --- | --- |
| Parse, build, write, and analyze ADF | `adf4j-core` | `dev.nthings.adf4j.core` | `dev.nthings.adf4j`, `.ast`, `.metadata`, `.options`, `.result` |
| Convert to Markdown and extract metadata | `adf4j-markdown` | `dev.nthings.adf4j.markdown` | `dev.nthings.adf4j.markdown` |
| Validate against the ADF schema | `adf4j-validation` | `dev.nthings.adf4j.validation` | `dev.nthings.adf4j.validation` |

If your application uses modules:

```java
requires dev.nthings.adf4j.markdown;
```

Packages named `internal` are not API.

Confluence Cloud exposes ADF at `body.atlas_doc_format.value` when the REST API request uses `body-format=atlas_doc_format`. Jira rich-text fields also use ADF. Confluence Server and Data Center use storage-format XHTML instead.

## Convert a document

```java
import dev.nthings.adf4j.markdown.AdfToMarkdown;

AdfToMarkdown converter = AdfToMarkdown.create();
String markdown = converter.convert(adfJson).requireSuccess().body();
```

`AdfToMarkdown` is immutable and thread-safe, so one converter can serve many documents. To change options, supply resolvers, or pass a title and attachments, see [Configuring a conversion](./guide.md#configuring-a-conversion).

## Example

**Input ADF:**

```json
{
  "type": "doc",
  "version": 1,
  "content": [
    {
      "type": "heading",
      "attrs": { "level": 1 },
      "content": [{ "type": "text", "text": "Release Notes" }]
    },
    {
      "type": "paragraph",
      "content": [
        { "type": "text", "text": "See the " },
        {
          "type": "text",
          "text": "migration guide",
          "marks": [
            { "type": "link", "attrs": { "href": "https://example.com/guide" } }
          ]
        },
        { "type": "text", "text": " before upgrading." }
      ]
    },
    {
      "type": "panel",
      "attrs": { "panelType": "warning" },
      "content": [
        {
          "type": "paragraph",
          "content": [{ "type": "text", "text": "This release drops Java 21." }]
        }
      ]
    },
    {
      "type": "bulletList",
      "content": [
        {
          "type": "listItem",
          "content": [
            {
              "type": "paragraph",
              "content": [{ "type": "text", "text": "Faster parsing" }]
            }
          ]
        },
        {
          "type": "listItem",
          "content": [
            {
              "type": "paragraph",
              "content": [
                { "type": "text", "text": "New " },
                {
                  "type": "text",
                  "text": "analyze()",
                  "marks": [{ "type": "code" }]
                },
                { "type": "text", "text": " API" }
              ]
            }
          ]
        }
      ]
    }
  ]
}
```

**Output Markdown:**

```markdown
# Release Notes

See the [migration guide](https://example.com/guide) before upgrading.

> [!WARNING] This release drops Java 21.

- Faster parsing
- New `analyze()` API
```

The warning panel becomes a GFM alert, the link renders inline, and the code mark becomes a backtick span. The full mapping table is in the [reference](./reference.md#adf-to-markdown-mapping).

## Inspect diagnostics and metadata

`requireSuccess()` throws `AdfException` when the conversion fails. Keep the result instead when you need its diagnostics, metadata, or unresolved references:

```java
import dev.nthings.adf4j.markdown.MarkdownResult;
import dev.nthings.adf4j.result.Diagnostic;

MarkdownResult result = converter.convert(adfJson);
String body = result.body();

if (result.hasWarnings()) {
  for (Diagnostic diagnostic : result.diagnostics()) {
    if (diagnostic.severity() != Diagnostic.Severity.INFO) {
      log.warn("Conversion issue [{}]: {}", diagnostic.code(), diagnostic.message());
    }
  }
}
```

Check `isSuccess()` before consuming output. `hasWarnings()` reports lost content and missing dependencies; cosmetic loss, such as an omitted text color, is an `INFO` diagnostic. See [Results and diagnostics](./guide.md#results-and-diagnostics).

`result.metadata()` exposes [references, attachments, excerpts, and headings](./guide.md#planning-fetches-with-analyze-first). `result.unresolved()` lists resolver lookups that stayed unresolved during this render.

## Use the CLI

Download the native executable for your OS from the [latest GitHub release](https://github.com/thiagogcm/adf4j/releases/latest), extract it, and run `adf4j`.

```bash
adf4j convert doc.adf.json
adf4j analyze --select referencedFileIds,headings doc.adf.json
adf4j validate --fail-on-warning doc.adf.json
```

Input comes from `<input-file>` or stdin:

```bash
cat doc.adf.json | adf4j convert -t "My Page" -o out.md
```

Stdout contains only the requested output. Diagnostics and warnings go to stderr, so shell redirection stays clean. Invalid input exits 3. The `-o` flag writes output atomically.

## Next

- [Guide](./guide.md): resolver patterns, macros, attachments, options, and AST usage.
- [Reference](./reference.md): complete option, mapping, diagnostic, safety, CLI, and exit-code tables.
- [Architecture](./architecture.md): internals for contributors and advanced integrators.
