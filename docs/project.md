---
title: "adf4j"
description: "Java library and CLI for converting Atlassian Document Format (ADF) JSON to GitHub-Flavored Markdown (GFM)"
tags: ["Java", "ADF", "Markdown"]
---

## What it does

adf4j converts Atlassian Document Format (ADF) JSON to GitHub-Flavored Markdown. It also extracts references, attachments, mentions, excerpts, and heading outlines so callers can inspect a document before rendering it.

The public entry point is `AdfToMarkdown`: `convert(json)` returns the body, metadata, diagnostics, and unresolved references.

`AdfAnalysis.analyze(json)` returns the metadata without rendering. `AdfJson` reads and writes ADF itself: `AdfJson.parse(json)` validates the root and returns the typed AST with its diagnostics, and `AdfJson.write(document)` turns an AST back into ADF JSON without loss. `Adf` builds documents in code, with the compiler enforcing ADF's nesting rules and most of its mark rules.

## Design choices

**No I/O:** ADF stores many resources by ID, not URL. adf4j never fetches those resources itself. Callers provide media, attachment, page, page-tree, excerpt, and extension resolvers when they want environment-specific output.

**Three phases:** Conversion runs parse, analyze, then render. Analysis builds the heading outline and metadata before rendering, which lets table-of-contents macros and unique heading anchors work in a single forward render pass.

**Reusable converters:** `AdfToMarkdown` is immutable and thread-safe, and an instance is just its options and callbacks over one process-wide pipeline. The title and attachments of each document go with the call, in a `DocumentContext`.

**Safe defaults:** Input is treated as untrusted. JSON depth is bounded, URL schemes are sanitized, and resolver failures fall back to placeholders instead of aborting the whole document.

**Forward-compatible AST:** Every record keeps its node's complete attributes, children, and marks, so documents survive a parse and write. Unknown nodes are preserved as raw JSON in the AST. Rendering behavior is controlled by `UnknownNodePolicy`: placeholder, skip, preserve raw, or fail.

## Example

```java
import dev.nthings.adf4j.markdown.AdfToMarkdown;

String markdown = AdfToMarkdown.create().convert(adfJson).requireSuccess().body();
```

For metadata and diagnostics:

```java
import dev.nthings.adf4j.markdown.MarkdownResult;
import dev.nthings.adf4j.metadata.ContentMetadata;

MarkdownResult result = AdfToMarkdown.create().convert(adfJson);
String body = result.body();
ContentMetadata metadata = result.metadata();
boolean warnings = result.hasWarnings();
```

## Technical snapshot

- **Runtime:** Java 25.
- **Build:** Maven multi-module project.
- **Library artifacts:** `adf4j-core`, `adf4j-markdown`, and `adf4j-validation`, each a JPMS module.
- **Tools:** `adf4j-cli` and optional `adf4j-wasm`.
- **Dependencies:** CommonMark with GFM extensions, JSpecify, and, for validation only, json-schema-validator and Jackson.

adf4j is a focused converter for Markdown-based workflows that need control over Confluence and Jira IDs, links, attachments, and macros.
