/** One file of the page's attachment inventory, supplied by the caller. */
export interface Adf4jAttachmentEntry {
  fileId: string;
  title?: string | null;
  mediaType?: string | null;
  downloadUrl?: string | null;
}

/** URLs for one kind of resource. A URL in `urls` wins over the template, unless it is blank. */
export interface Adf4jUrlLookup {
  /** URL by resource id. */
  urls?: Record<string, string | null> | null;
  /**
   * URL for the others. Its placeholders are filled with percent-encoded values. It does not apply
   * to a resource that lacks a value it uses.
   */
  template?: string | null;
}

/** URLs and titles of pages. */
export interface Adf4jPageLinks extends Adf4jUrlLookup {
  /** Title by page id, which labels the smart links to the page. */
  titles?: Record<string, string | null> | null;
}

/**
 * Answers for what the document only points to. In each list the first match answers. `excerpts` and
 * `extensions` insert their Markdown as it is, without sanitization.
 */
export interface Adf4jResolvers {
  files?: {
    /** Media nodes. Placeholders: `{id}`, `{collection}`, `{localId}`. */
    media?: Adf4jUrlLookup | null;
    /** Attachment macros. Placeholders: `{fileId}`, `{title}`. */
    attachments?: Adf4jUrlLookup | null;
  } | null;
  /** Links to other pages and folders. Placeholder: `{pageId}`. */
  pageLinks?: Adf4jPageLinks | null;
  /** The ids of pages that links name only by title, for `pageLinks`. Case makes no difference. */
  pageIds?: { spaceKey: string; title: string; pageId: string }[] | null;
  /**
   * The pages that a macro lists. `root` is as in `Adf4jPageTreeReference`. Leave it out for a macro
   * that names none.
   */
  pageTrees?:
    | {
        macro: 'PAGETREE' | 'CHILDREN';
        root?: string | null;
        entries: { depth?: number | null; title: string; pageId?: string | null }[];
      }[]
    | null;
  /** The content of `excerpt-include` macros. Leave `excerptName` out for the unnamed excerpt. */
  excerpts?: { page: string; excerptName?: string | null; markdown: string }[] | null;
  /** Markdown for extensions, where each `{name}` becomes the macro parameter of that name. */
  extensions?:
    | { extensionType?: string | null; extensionKey: string; template: string }[]
    | null;
}

/**
 * Portable configuration: unknown-node policy, Markdown options, resolvers, and document context.
 * `null` counts as an absent key.
 */
export interface Adf4jConfig {
  /** The URL or path of `conversion-options.schema.json`, for editors. */
  $schema?: string | null;
  unknownNodes?: 'PLACEHOLDER' | 'SKIP' | 'PRESERVE_RAW' | 'FAIL' | null;
  markdown?: {
    tableFallback?: 'GFM_EMPTY_HEADER' | 'GFM_PROMOTE_FIRST_ROW' | 'HTML' | null;
    imageSizeAttributes?: boolean | null;
    htmlVisualMarks?: boolean | null;
    collapseHardBreaks?: boolean | null;
    escapeParentheses?: boolean | null;
  } | null;
  resolvers?: Adf4jResolvers | null;
  context?: {
    title?: string | null;
    /** Absent means unknown; an empty array is an authoritative empty inventory. */
    attachments?: Adf4jAttachmentEntry[] | null;
  } | null;
}

/** One occurrence of an issue. Only a conversion reports what its output loses. */
export interface Adf4jDiagnostic {
  code: string;
  severity: 'INFO' | 'WARNING' | 'ERROR';
  /** What this occurrence did to the output. */
  impact: 'NONE' | 'STYLE_OMITTED' | 'STRUCTURE_CHANGED' | 'PLACEHOLDER' | 'CONTENT_DROPPED';
  /** JSON Pointer into the source document; empty for the whole input. */
  path: string;
  message: string;
  details: Record<string, string>;
}

/** A file that the document embeds or links, completed from the attachment inventory. */
export interface Adf4jAttachmentReference {
  fileId: string;
  title: string | null;
  mediaType: string | null;
  downloadUrl: string | null;
}

/** A page-tree macro (`pagetree` or `children`) found in the document. */
export interface Adf4jPageTreeReference {
  macro: 'PAGETREE' | 'CHILDREN';
  /**
   * The page whose descendants the macro lists: a title, `@self`, `@parent`, `@home`, or `@none` for
   * the pages without a parent.
   */
  root: string;
  /** How many levels the macro lists; `null` for all of them. */
  depth: number | null;
  parameters: Record<string, string>;
}

/** An `excerpt-include` macro. `page` is its unnamed parameter; `parameters` holds the named ones. */
export interface Adf4jExcerptIncludeReference {
  page: string;
  excerptName: string | null;
  parameters: Record<string, string>;
}

/** Source metadata extracted from the document. Custom renderer output is not analyzed. */
export interface Adf4jMetadata {
  /** Node ids of the Confluence pages and folders that links and cards point to. */
  pages: string[];
  /** URLs of the other links and cards, and of external media. */
  links: string[];
  mentions: { id: string | null; text: string | null }[];
  attachments: Adf4jAttachmentReference[];
  /** The file ids of `attachments`. */
  referencedFileIds: string[];
  /**
   * Names of the files that attachment macros give by name alone and that are not in
   * `context.attachments`.
   */
  unlistedAttachments: string[];
  pageTrees: Adf4jPageTreeReference[];
  excerptIncludes: Adf4jExcerptIncludeReference[];
  excerpts: { name: string | null }[];
  headings: { level: number; text: string; anchor: string }[];
}

/** A dependency missing from the output. `kind` says which value identifies it. */
export type Adf4jUnresolvedResource = {
  /** JSON Pointer to the node that needs the dependency. */
  path: string;
  reason: 'NO_ANSWER' | 'MISSING_INVENTORY' | 'CALLBACK_FAILED';
  /** What the output shows instead. */
  fallback: string;
} & (
  | {
      kind: 'MEDIA';
      media: { id: string | null; collection: string | null; localId: string | null };
    }
  | { kind: 'ATTACHMENT'; reference: Adf4jAttachmentReference }
  | { kind: 'UNLISTED_ATTACHMENT'; name: string | null }
  | { kind: 'ATTACHMENT_INVENTORY' }
  | { kind: 'PAGE'; pageId: string }
  | { kind: 'PAGE_TREE'; reference: Adf4jPageTreeReference }
  | { kind: 'EXCERPT'; reference: Adf4jExcerptIncludeReference }
);

interface Outcome {
  /** The URL of `operation-result.schema.json`. */
  $schema: string;
  hasWarnings: boolean;
  diagnostics: Adf4jDiagnostic[];
}

/** `error` is the first error with its code and place, and how many errors there are. */
type Status = { ok: true; error?: never } | { ok: false; error: string };

/** Conversion result. `ok: false` carries an `error` and an empty `body`. */
export type Adf4jResult = Outcome & {
  metadata: Adf4jMetadata;
  unresolved: Adf4jUnresolvedResource[];
} & ({ ok: true; body: string; error?: never } | { ok: false; body: ''; error: string });

/** Analysis result: metadata and parse diagnostics, without a Markdown body. */
export type Adf4jAnalysisResult = Outcome & Status & { metadata: Adf4jMetadata };

/** Lightweight conversion result carrying only status, body, and error (no metadata/diagnostics). */
export type Adf4jBodyResult = { ok: true; body: string; error?: never } | { ok: false; body: ''; error: string };

/** Reusable converter pre-configured with options and resolvers, avoiding repeated config parsing. */
export interface Adf4jConverter {
  convert(adf: string | object, context?: Adf4jConfig['context']): Adf4jResult;
  convertBody(adf: string | object, context?: Adf4jConfig['context']): Adf4jBodyResult;
}

export interface Adf4jWasmApi {
  /**
   * Converts ADF to Markdown. `adf` is its JSON text, or the object that `JSON.parse` makes of it,
   * as in a response of the Jira REST API. Malformed ADF returns `ok: false`, never a Markdown body.
   */
  convert(adf: string | object, config?: Adf4jConfig): Adf4jResult;
  /**
   * Converts ADF to Markdown like `convert`, omitting `metadata`, `diagnostics`, and `unresolved`
   * from the returned object to avoid serializing unused data across the WASM boundary.
   */
  convertBody(adf: string | object, config?: Adf4jConfig): Adf4jBodyResult;
  /**
   * Creates a reusable converter from `config` so batch conversions do not re-parse options and
   * resolver tables on every document.
   */
  createConverter(config?: Adf4jConfig): Adf4jConverter;
  /**
   * Analyzes ADF, given as in `convert`, without producing Markdown. Reads only
   * `context.attachments` of `config`.
   */
  analyze(adf: string | object, config?: Adf4jConfig): Adf4jAnalysisResult;
  /** The adf4j library version. */
  version(): string;
}

/** Options for loadAdf4j. `imageUrl`/`wasmUrl` override the bundled assets. */
export interface LoadAdf4jOptions {
  imageUrl?: string | URL;
  /** Defaults to `imageUrl` with `.wasm` after it. */
  wasmUrl?: string | URL;
}

/**
 * Loads the WebAssembly module once and resolves to the API. Later calls reuse the same load, unless
 * it failed.
 */
export function loadAdf4j(opts?: LoadAdf4jOptions): Promise<Adf4jWasmApi>;
