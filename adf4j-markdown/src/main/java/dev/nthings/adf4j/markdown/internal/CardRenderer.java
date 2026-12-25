package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.ast.AdfCard;
import dev.nthings.adf4j.internal.AdfText;
import dev.nthings.adf4j.internal.Strings;
import dev.nthings.adf4j.internal.UrlSafety;

final class CardRenderer {

  private CardRenderer() {}

  static String renderBlockCard(AdfCard card, RenderContext context) {
    var identifier = Strings.firstNonBlank(card.datasourceId(), card.localId());
    return renderCard(card, identifier == null ? "Card" : "Card: " + identifier, context);
  }

  static String renderInlineCard(AdfCard card, RenderContext context) {
    return renderCard(card, AdfText.INLINE_CARD_LABEL, context);
  }

  static String renderEmbedCard(AdfCard card, RenderContext context) {
    return renderCard(card, "Embed card", context);
  }

  /// url+title -> `[title](url)`; url only -> `<url>` (or `[url](url)` if not clean); title only ->
  /// plain text; neither -> `label`. A rewritten page destination without a title keeps the
  /// original url as the visible label.
  private static String renderCard(AdfCard card, String label, RenderContext context) {
    var session = context.session();
    var url = Strings.firstNonBlank(card.url());
    var destination = session.resources().cardUrl(card, context.path());
    var title = session.resources().cardTitle(card, context.path());
    if (url == null || destination == null) {
      return title == null
          ? session.writer().label(label)
          : session.writer().text(title, context.atLineStart());
    }
    // Autolink only an untouched url. A rewrite stays a labelled link, with the original url
    // visible.
    var autolinks =
        title == null
            && destination.equals(url)
            && url.equals(MarkdownText.escapeUrlDestination(url))
            && UrlSafety.isAbsoluteUri(url);
    return autolinks
        ? "<%s>".formatted(url)
        : session.writer().link(title == null ? url : title, destination);
  }
}
