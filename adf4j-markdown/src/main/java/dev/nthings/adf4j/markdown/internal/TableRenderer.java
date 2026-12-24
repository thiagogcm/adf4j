package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.ast.AdfBlock;
import dev.nthings.adf4j.ast.Media;
import dev.nthings.adf4j.ast.MediaGroup;
import dev.nthings.adf4j.ast.MediaSingle;
import dev.nthings.adf4j.ast.Paragraph;
import dev.nthings.adf4j.ast.Table;
import dev.nthings.adf4j.ast.TableCell;
import dev.nthings.adf4j.ast.TableRow;
import dev.nthings.adf4j.markdown.TableFallback;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/// Renders ADF tables as GFM pipe tables, routing to {@link HtmlTableRenderer} when a table
/// can't be expressed as one.
final class TableRenderer {

  // Pads columns to line up, up to here: one long cell would pad every row to its length.
  private static final int MAX_PADDED_WIDTH = 80;

  private final BlockRenderer blockRenderer;
  private final HtmlTableRenderer htmlTableRenderer;

  TableRenderer(BlockRenderer blockRenderer) {
    this.blockRenderer = blockRenderer;
    this.htmlTableRenderer = new HtmlTableRenderer(blockRenderer);
  }

  String renderTable(Table node, RenderContext context) {
    var rows = node.rows().stream().filter(row -> !row.cells().isEmpty()).toList();
    // Without cells there is no table to restructure, only children to report as dropped.
    if (rows.isEmpty()) {
      return renderGfmTable(node, context, false);
    }
    if (!isGfmTable(node, rows)) {
      return htmlTableRenderer.renderHtmlTable(node, context);
    }
    if (isHeaderRow(rows.getFirst())) {
      return renderGfmTable(node, context, false);
    }
    // GFM has no header cell outside the first row. A headerless table follows the policy.
    var fallback =
        cells(rows).anyMatch(TableCell::header)
            ? TableFallback.HTML
            : context.session().markdown().tableFallback();
    var events = context.session().events();
    return switch (fallback) {
      case HTML -> htmlTableRenderer.renderHtmlTable(node, context);
      // The first row already sits above the separator.
      case GFM_PROMOTE_FIRST_ROW -> {
        events.tableRestructured(
            context.path(), "promoted", "First table row promoted to the header.");
        yield renderGfmTable(node, context, false);
      }
      case GFM_EMPTY_HEADER -> {
        events.tableRestructured(
            context.path(), "synthesized", "Empty header row added to the table.");
        yield renderGfmTable(node, context, true);
      }
    };
  }

  private String renderGfmTable(Table table, RenderContext context, boolean emptyHeader) {
    var rows = new ArrayList<List<String>>();
    for (var row : context.children(table, TableRow.class)) {
      var rowContext = context.at(row);
      var cells =
          rowContext.children(row.node(), TableCell.class).stream()
              .map(cell -> renderCell(cell.node(), rowContext.at(cell)))
              .toList();
      if (!cells.isEmpty()) {
        rows.add(cells);
      }
    }
    if (rows.isEmpty()) {
      return "";
    }
    if (emptyHeader) {
      rows.addFirst(List.of());
    }

    // The delimiter row needs at least three dashes per column.
    var widths = new int[rows.stream().mapToInt(List::size).max().orElseThrow()];
    Arrays.fill(widths, 3);
    for (var row : rows) {
      for (var column = 0; column < row.size(); column++) {
        var width = Math.min(row.get(column).length(), MAX_PADDED_WIDTH);
        widths[column] = Math.max(widths[column], width);
      }
    }
    rows.add(1, IntStream.of(widths).mapToObj("-"::repeat).toList());
    return String.join("\n", rows.stream().map(row -> pipeRow(row, widths)).toList());
  }

  // A short row ends in empty cells.
  private static String pipeRow(List<String> cells, int[] widths) {
    var row = new StringBuilder("|");
    for (var column = 0; column < widths.length; column++) {
      var cell = column < cells.size() ? cells.get(column) : "";
      row.append(' ').append(cell);
      row.repeat(' ', Math.max(0, widths[column] - cell.length())).append(" |");
    }
    return row.toString();
  }

  private String renderCell(TableCell cell, RenderContext context) {
    return blockRenderer
        .renderBlocks(cell, context.withSite(InlineSite.GFM_CELL))
        .strip()
        .replace("|", "\\|")
        .replace("\n", "<br>");
  }

  private static Stream<TableCell> cells(List<TableRow> rows) {
    return rows.stream().flatMap(row -> row.cells().stream());
  }

  private static boolean isGfmTable(Table table, List<TableRow> rows) {
    return !table.numberColumnEnabled()
        && cells(rows)
            .allMatch(
                cell ->
                    cell.colspan() <= 1
                        && cell.rowspan() <= 1
                        && cell.content().stream().allMatch(TableRenderer::isGfmCellSafe));
  }

  private static boolean isGfmCellSafe(AdfBlock block) {
    return block instanceof Paragraph
        || block instanceof MediaSingle
        || block instanceof MediaGroup
        || block instanceof Media;
  }

  /// Whether every cell of a row that has cells is a header cell.
  static boolean isHeaderRow(TableRow row) {
    return row.cells().stream().allMatch(TableCell::header);
  }
}
