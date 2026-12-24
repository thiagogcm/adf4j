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
  /// plain text; neither -> `label`. A rewritten page destination keeps the original url as the
  /// visible label.
  private static String renderCard(AdfCard card, String label, RenderContext context) {
    var session = context.session();
    var url = card.url();
    var title = card.title();
    var hasTitle = title != null && !title.isBlank();

    if (url != null && !url.isBlank()) {
      var resolvedUrl = session.resources().pageHref(url, card.attrs(), context.path());
      if (hasTitle) {
        return session.writer().link(title, resolvedUrl);
      }
      // Autolink only an untouched url. A rewrite stays a labelled link, with the original url
      // visible.
      return resolvedUrl.equals(url)
              && url.equals(MarkdownText.escapeUrlDestination(url))
              && UrlSafety.isAbsoluteUri(url)
          ? "<%s>".formatted(url)
          : session.writer().link(url, resolvedUrl);
    }

    return hasTitle
        ? session.writer().text(title, context.atLineStart())
        : session.writer().label(label);
  }
}
