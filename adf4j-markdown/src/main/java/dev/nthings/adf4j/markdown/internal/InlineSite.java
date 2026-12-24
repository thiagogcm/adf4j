package dev.nthings.adf4j.markdown.internal;

/// Where inline nodes render. BODY is a block of a Markdown document, a cell of an HTML table
/// included. GFM_CELL and HEADING are one line that has already begun: nothing in them starts a
/// line, and a hard break becomes `"\n"` for the cell to turn into `<br>`, or a space.
enum InlineSite {
  BODY,
  GFM_CELL,
  HEADING
}
