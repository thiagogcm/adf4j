package dev.nthings.adf4j.markdown;

/// How a table without an all-`tableHeader` first row renders.
///
/// Tables that GFM cannot express are always HTML: number columns, colspan, rowspan, or non-GFM
/// cell content.
public enum TableFallback {
  /// Raw `<table>` HTML; no header is added or promoted.
  HTML,
  GFM_PROMOTE_FIRST_ROW,
  /// Default. Prepends an empty header. Every original row stays data.
  GFM_EMPTY_HEADER
}
