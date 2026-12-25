package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.ast.Table;
import dev.nthings.adf4j.ast.TableCell;
import dev.nthings.adf4j.ast.TableRow;
import java.util.List;
import java.util.regex.Pattern;
import org.commonmark.Extension;
import org.commonmark.ext.gfm.alerts.AlertsExtension;
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.ext.image.attributes.ImageAttributesExtension;
import org.commonmark.ext.task.list.items.TaskListItemsExtension;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.DefaultUrlSanitizer;
import org.commonmark.renderer.html.HtmlRenderer;

/// HTML table fallback, for ADF tables that GFM pipe syntax can't express (colspan, rowspan, number
/// column, non-paragraph cell content, non-canonical header placement). A cell renders as a
/// Markdown document of its own, which CommonMark then converts to HTML.
final class HtmlTableRenderer {

  // The dialect this library writes.
  private static final List<Extension> EXTENSIONS =
      List.of(
          TablesExtension.create(),
          StrikethroughExtension.create(),
          TaskListItemsExtension.create(),
          ImageAttributesExtension.create(),
          AlertsExtension.builder().allowNestedAlerts(true).build());

  private static final Parser PARSER = Parser.builder().extensions(EXTENSIONS).build();

  // Destinations are sanitized when written, except those of a custom extension renderer.
  private static final HtmlRenderer HTML =
      HtmlRenderer.builder()
          .extensions(EXTENSIONS)
          .omitSingleParagraphP(true)
          .softbreak("<br>")
          .sanitizeUrls(true)
          .urlSanitizer(new DefaultUrlSanitizer(MarkdownText.URL_SCHEMES))
          .build();

  private static final Pattern LINE_BREAK_BEFORE_BLANK_LINE = Pattern.compile("\n(?=[ \t]*\n)");

  private HtmlTableRenderer() {}

  static String renderHtmlTable(Table node, RenderContext context) {
    var html = new StringBuilder("<table>");
    var number = 0;
    for (var row : context.children(node, TableRow.class)) {
      var rowContext = context.at(row);
      var cells = rowContext.children(row.node(), TableCell.class);
      if (cells.isEmpty()) {
        continue;
      }
      html.append("<tr>");
      if (node.numberColumnEnabled()) {
        html.append(
            TableRenderer.isHeaderRow(row.node()) ? "<th></th>" : "<td>" + ++number + "</td>");
      }
      for (var cell : cells) {
        appendCell(html, cell.node(), rowContext.at(cell));
      }
      html.append("</tr>");
    }
    html.append("</table>");
    // A blank line, as in a code block, would end the table and leave the rest to be read as
    // Markdown.
    return LINE_BREAK_BEFORE_BLANK_LINE.matcher(html).replaceAll("&#10;");
  }

  private static void appendCell(StringBuilder html, TableCell cell, RenderContext context) {
    var tag = cell.header() ? "th" : "td";
    html.append('<').append(tag);
    if (cell.colspan() > 1) {
      html.append(" colspan=\"").append(cell.colspan()).append('"');
    }
    if (cell.rowspan() > 1) {
      html.append(" rowspan=\"").append(cell.rowspan()).append('"');
    }
    var markdown = BlockRenderer.renderBlocks(cell, context.withSite(InlineSite.BODY));
    html.append('>').append(toHtml(markdown)).append("</").append(tag).append('>');
  }

  // Half of the cells are a few plain words, and CommonMark sets up a parser and a renderer for
  // each call.
  private static String toHtml(String markdown) {
    var html = isPlainText(markdown) ? markdown : HTML.render(PARSER.parse(markdown));
    return html.strip();
  }

  /// Whether `markdown` is one line that neither Markdown nor HTML reads as more than its text.
  private static boolean isPlainText(String markdown) {
    if (markdown.isEmpty()) {
      return true;
    }
    // Any other start can be a block marker, and so can a number before `.` or `)`.
    var first = markdown.charAt(0);
    if (!Character.isLetterOrDigit(first)) {
      return false;
    }
    var safe = Character.isDigit(first) ? " ,;:/%-" : " ,;:/%-.()?'";
    for (var i = 1; i < markdown.length(); i++) {
      var c = markdown.charAt(i);
      if (!Character.isLetterOrDigit(c) && safe.indexOf(c) < 0) {
        return false;
      }
    }
    return true;
  }
}
