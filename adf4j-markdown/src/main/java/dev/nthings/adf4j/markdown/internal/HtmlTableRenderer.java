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
  private static final Parser CORE_PARSER = Parser.builder().build();

  // Destinations are sanitized when written, except those of a custom extension renderer.
  private static final DefaultUrlSanitizer URL_SANITIZER =
      new DefaultUrlSanitizer(MarkdownText.URL_SCHEMES);

  private static final HtmlRenderer HTML = htmlRenderer(EXTENSIONS);
  private static final HtmlRenderer CORE_HTML = htmlRenderer(List.of());

  private static final Pattern LINE_BREAK_BEFORE_BLANK_LINE = Pattern.compile("\n(?=[ \t]*\n)");

  private HtmlTableRenderer() {}

  private static HtmlRenderer htmlRenderer(List<Extension> extensions) {
    return HtmlRenderer.builder()
        .extensions(extensions)
        .omitSingleParagraphP(true)
        .softbreak("<br>")
        .sanitizeUrls(true)
        .urlSanitizer(URL_SANITIZER)
        .build();
  }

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
    return html.indexOf("\n") < 0
        ? html.toString()
        : LINE_BREAK_BEFORE_BLANK_LINE.matcher(html).replaceAll("&#10;");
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
  // each call. Cells without extension triggers also skip the five GFM extensions.
  private static String toHtml(String markdown) {
    if (isPlainText(markdown)) {
      return markdown.strip();
    }
    var html =
        needsExtensions(markdown)
            ? HTML.render(PARSER.parse(markdown))
            : CORE_HTML.render(CORE_PARSER.parse(markdown));
    return html.strip();
  }

  /// Whether `markdown` is one line that neither Markdown nor HTML reads as more than its text.
  private static boolean isPlainText(String markdown) {
    var length = markdown.length();
    if (length == 0) {
      return true;
    }
    if (!isSafeFirst(markdown.charAt(0)) || startsWithOrderedMarker(markdown)) {
      return false;
    }
    for (var i = 1; i < length; i++) {
      if (!isSafePlainChar(markdown.charAt(i))) {
        return false;
      }
    }
    return true;
  }

  // 1-9 digits, then `.` or `)`, then a space, a tab or the end.
  private static boolean startsWithOrderedMarker(String markdown) {
    var length = markdown.length();
    var digits = 0;
    while (digits < length && isAsciiDigit(markdown.charAt(digits))) {
      digits++;
    }
    if (digits == 0 || digits > 9 || digits == length) {
      return false;
    }
    var delimiter = markdown.charAt(digits);
    if (delimiter != '.' && delimiter != ')') {
      return false;
    }
    var next = digits + 1;
    return next == length || markdown.charAt(next) == ' ' || markdown.charAt(next) == '\t';
  }

  private static boolean isAsciiDigit(char c) {
    return c >= '0' && c <= '9';
  }

  // Non-ASCII characters pass through verbatim: typographic quotes, dashes, ellipsis, NBSP, emoji,
  // and other scripts. Only the line and paragraph separators do not.
  private static boolean isWordChar(char c) {
    return (c >= 'a' && c <= 'z')
        || (c >= 'A' && c <= 'Z')
        || isAsciiDigit(c)
        || (c >= 0xA0 && c != '\u2028' && c != '\u2029');
  }

  private static boolean isSafeFirst(char c) {
    return isWordChar(c) || c == '(' || c == '$' || c == '@';
  }

  // Characters that are neither Markdown syntax nor HTML-escaped by CommonMark.
  private static boolean isSafePlainChar(char c) {
    if (isWordChar(c)) {
      return true;
    }
    return switch (c) {
      case ' ', ',', ';', ':', '/', '%', '-', '.', '(', ')', '?', '\'', '+', '=', '@', '$', '^' ->
          true;
      default -> false;
    };
  }

  // Whether any of EXTENSIONS could match `markdown`. A new extension needs its trigger here.
  private static boolean needsExtensions(String markdown) {
    var hasBracket = false;
    var multiline = false;
    for (var i = 0; i < markdown.length(); i++) {
      switch (markdown.charAt(i)) {
        case '~', '|', '{', '>' -> {
          return true;
        }
        case '[' -> hasBracket = true;
        case '\n', '\r' -> multiline = true;
        default -> {}
      }
    }
    if (!hasBracket) {
      return false;
    }
    if (multiline) {
      return true;
    }
    var first = markdown.charAt(0);
    return first == '-'
        || first == '*'
        || first == '+'
        || first == ' '
        || first == '\t'
        || isAsciiDigit(first);
  }
}
