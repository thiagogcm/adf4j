package dev.nthings.adf4j.markdown.oracle;

import java.util.List;
import org.commonmark.Extension;
import org.commonmark.ext.gfm.alerts.AlertsExtension;
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.ext.task.list.items.TaskListItemsExtension;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

/// Reads Markdown the way GitHub does. Declared apart from the dialect that production converts
/// table cells with, so that neither one hides a mistake in the other.
final class CommonMarkTestSupport {

  private static final List<Extension> EXTENSIONS =
      List.of(
          TablesExtension.create(),
          StrikethroughExtension.create(),
          TaskListItemsExtension.create(),
          AlertsExtension.builder().allowNestedAlerts(true).build());
  private static final Parser PARSER = Parser.builder().extensions(EXTENSIONS).build();
  private static final HtmlRenderer HTML_RENDERER =
      HtmlRenderer.builder().extensions(EXTENSIONS).build();

  private CommonMarkTestSupport() {}

  static String toHtml(String markdown) {
    return HTML_RENDERER.render(PARSER.parse(markdown));
  }

  static Document parsed(String markdown) {
    return Jsoup.parse(toHtml(markdown));
  }
}
