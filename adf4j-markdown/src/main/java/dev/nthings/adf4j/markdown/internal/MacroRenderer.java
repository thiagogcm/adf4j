package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.ast.AdfExtension;
import dev.nthings.adf4j.ast.BodiedExtension;
import dev.nthings.adf4j.ast.BodiedSyncBlock;
import dev.nthings.adf4j.ast.Extension;
import dev.nthings.adf4j.ast.InlineExtension;
import dev.nthings.adf4j.ast.MultiBodiedExtension;
import dev.nthings.adf4j.ast.Paragraph;
import dev.nthings.adf4j.ast.SyncBlock;
import dev.nthings.adf4j.internal.AdfText;
import dev.nthings.adf4j.internal.AttachmentReferenceRecord;
import dev.nthings.adf4j.internal.AttachmentReferences;
import dev.nthings.adf4j.internal.LinkedPage;
import dev.nthings.adf4j.internal.Strings;
import dev.nthings.adf4j.internal.Unresolved;
import dev.nthings.adf4j.internal.analyze.ConfluenceMacro;
import dev.nthings.adf4j.internal.analyze.ConfluenceMacro.Anchor;
import dev.nthings.adf4j.internal.analyze.ConfluenceMacro.Attachments;
import dev.nthings.adf4j.internal.analyze.ConfluenceMacro.Chart;
import dev.nthings.adf4j.internal.analyze.ConfluenceMacro.Excerpt;
import dev.nthings.adf4j.internal.analyze.ConfluenceMacro.ExcerptInclude;
import dev.nthings.adf4j.internal.analyze.ConfluenceMacro.Iframe;
import dev.nthings.adf4j.internal.analyze.ConfluenceMacro.InlineMediaImage;
import dev.nthings.adf4j.internal.analyze.ConfluenceMacro.LegacyChart;
import dev.nthings.adf4j.internal.analyze.ConfluenceMacro.Other;
import dev.nthings.adf4j.internal.analyze.ConfluenceMacro.PageTree;
import dev.nthings.adf4j.internal.analyze.ConfluenceMacro.Toc;
import dev.nthings.adf4j.internal.analyze.ConfluenceMacro.ViewPdf;
import dev.nthings.adf4j.internal.analyze.TocLevelRange;
import dev.nthings.adf4j.markdown.internal.MarkdownBlocks.NestedItem;
import dev.nthings.adf4j.metadata.AttachmentReference;
import dev.nthings.adf4j.metadata.ExcerptIncludeReference;
import dev.nthings.adf4j.metadata.PageTreeReference;
import dev.nthings.adf4j.options.PageTreeEntry;
import dev.nthings.adf4j.result.Diagnostic.Impact;
import dev.nthings.adf4j.result.UnresolvedResource;
import dev.nthings.adf4j.result.UnresolvedResource.Reason;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

final class MacroRenderer {

  private MacroRenderer() {}

  // Custom output, else the built-in one.
  static String renderExtension(AdfExtension node, RenderContext context) {
    var call = new ExtensionCall(node, context);
    var custom = call.customOutput();
    if (custom != null) {
      return custom;
    }
    return switch (node) {
      case Extension _, InlineExtension _ -> expand(node, ConfluenceMacro.of(node), context);
      case BodiedExtension _, MultiBodiedExtension _ ->
          MarkdownBlocks.join(List.of(bodyHeader(node, context), call.renderBody()));
    };
  }

  static InlineFragment renderInlineExtension(InlineExtension node, RenderContext context) {
    var custom = new ExtensionCall(node, context).customOutput();
    if (custom != null) {
      return InlineFragment.of(custom);
    }
    var macro = ConfluenceMacro.of(node);
    if (macro instanceof ExcerptInclude include) {
      return renderExcerptInclude(include, context, true);
    }
    return InlineFragment.of(expand(node, macro, context));
  }

  private static String expand(AdfExtension node, ConfluenceMacro macro, RenderContext context) {
    return switch (macro) {
      // Media in disguise: same resolver and placeholder semantics.
      case InlineMediaImage(var media) -> MediaRenderer.renderMedia(media, context);
      // Data lives elsewhere in the document, so a caption loses nothing.
      case Chart chart -> caption(chart.label(), context);
      case PageTree(var reference) -> renderPageTreeMacro(reference, context);
      case Toc(var range) -> renderTocMacro(range, context);
      case Anchor(var id, _) -> HtmlFragments.anchor(id);
      case Iframe iframe -> renderIframeMacro(iframe, context);
      case ViewPdf pdf -> renderViewPdfMacro(pdf, context);
      case LegacyChart chart -> extensionFallback(node, chart.label(), context);
      case ExcerptInclude include -> renderExcerptInclude(include, context, false).before();
      case Attachments _ -> renderAttachmentsMacro(node, context);
      case Excerpt _, Other _ ->
          extensionFallback(node, AdfText.extensionPlaceholder(node), context);
    };
  }

  // What precedes a body. A macro never expands over its body.
  private static String bodyHeader(AdfExtension node, RenderContext context) {
    // The schema predates multiBodiedExtension, so no macro is known to use it.
    var macro = node instanceof MultiBodiedExtension ? new Other() : ConfluenceMacro.of(node);
    return switch (macro) {
      // Excerpt is transparent: only its body renders.
      case Excerpt _ -> "";
      // The body's data table stays a caption, not a placeholder.
      case Chart chart -> caption(chart.label(), context);
      case LegacyChart chart -> caption(chart.label(), context);
      default -> extensionFallback(node, AdfText.extensionPlaceholder(node), context);
    };
  }

  // The fallback text the document carries, else `label` as a placeholder for an unsupported macro.
  private static String extensionFallback(AdfExtension node, String label, RenderContext context) {
    var text = authoredText(node, context);
    if (text != null) {
      return text;
    }
    context.session().events().unsupportedExtension(node, context.path());
    return context.session().writer().label(label);
  }

  // The fallback text the document carries for this extension, or null.
  private static @Nullable String authoredText(AdfExtension node, RenderContext context) {
    var text = node.text();
    // Attribute text escapes like literal text.
    return text == null || text.isBlank()
        ? null
        : context.session().writer().text(text, context.atLineStart());
  }

  static String renderSyncBlock(SyncBlock node, RenderContext context) {
    return syncBlockLabel(node.resourceId(), context);
  }

  static String renderBodiedSyncBlock(BodiedSyncBlock node, RenderContext context) {
    var label = syncBlockLabel(node.resourceId(), context);
    return MarkdownBlocks.join(List.of(label, BlockRenderer.renderBlocks(node, context)));
  }

  private static String syncBlockLabel(@Nullable String resourceId, RenderContext context) {
    return context.session().writer().label(AdfText.labelled("Sync block", resourceId));
  }

  // The answer of `lookup`, else the placeholder `fallback`, recorded as the dependency that
  // `missing` builds.
  private static <T> T resolveOr(
      T fallback,
      Supplier<@Nullable T> lookup,
      Function<Reason, UnresolvedResource> missing,
      RenderContext context) {
    var answer = context.session().events().resolve(lookup, Impact.PLACEHOLDER, missing);
    return answer != null ? answer : fallback;
  }

  // Resolver expansion, else the placeholder token (recorded as unresolved).
  private static String renderPageTreeMacro(PageTreeReference reference, RenderContext context) {
    var fallback =
        switch (reference.macro()) {
          case CHILDREN -> {
            var depth = reference.depth().orElse(1);
            yield depth == 1 ? "{{children}}" : "{{children:" + depth + "}}";
          }
          case PAGETREE -> {
            var root = pageTreeRoot(reference.root(), context);
            yield root == null ? "{{pagetree}}" : "{{pagetree:" + root + "}}";
          }
        };
    return resolveOr(
        fallback,
        () -> expandPageTree(reference, context),
        reason -> new Unresolved.PageTree(reference, context.path(), reason, fallback),
        context);
  }

  // An indented bullet list of entries, empty when the answer is empty. Null (no resolver, a
  // null return, or a throw) falls back to the token.
  private static @Nullable String expandPageTree(
      PageTreeReference reference, RenderContext context) {
    var entries = context.session().resources().pageTree(reference, context.path());
    if (entries == null) {
      return null;
    }

    var items = new ArrayList<NestedItem>();
    for (var entry : entries) {
      var label = pageTreeLabel(entry, context);
      if (label != null) {
        items.add(new NestedItem(entry.depth(), label));
      }
    }
    return MarkdownBlocks.nestedList(items);
  }

  // Link when the page id resolves, else the escaped one-line title; null if nothing renders.
  private static @Nullable String pageTreeLabel(PageTreeEntry entry, RenderContext context) {
    var label = Strings.collapseWhitespace(entry.title()).strip();
    var pageId = entry.pageId();
    var href =
        pageId == null || pageId.isBlank()
            ? null
            : context
                .session()
                .events()
                .resolve(
                    () ->
                        context
                            .session()
                            .resources()
                            .pageUrl(new LinkedPage.ById(pageId), null, context.path()),
                    // The title still names the page; an untitled entry disappears.
                    label.isEmpty() ? Impact.CONTENT_DROPPED : Impact.NONE,
                    reason -> new Unresolved.Page(pageId, context.path(), reason, label));
    if (href != null) {
      return context.session().writer().link(label.isEmpty() ? href : label, href);
    }
    return label.isEmpty() ? null : context.session().writer().text(label, true);
  }

  // Root for the {{pagetree:<root>}} token: escaped, whitespace collapsed, braces dropped. Null for
  // a keyword, which names no page.
  private static @Nullable String pageTreeRoot(String root, RenderContext context) {
    if (root.startsWith("@")) {
      return null;
    }
    var flattened = Strings.collapseWhitespace(root).replace("{", "").replace("}", "").strip();
    return flattened.isEmpty() ? null : context.session().writer().text(flattened, false);
  }

  // Configured Markdown, else resolver expansion, else the labelled placeholder (recorded as
  // unresolved).
  private static InlineFragment renderExcerptInclude(
      ExcerptInclude include, RenderContext context, boolean inline) {
    var reference = include.reference();
    var configured = context.session().extensions().excerpt(reference);
    if (configured != null) {
      return InlineFragment.of(configured);
    }
    var fallback = context.session().writer().label(include.label());
    return resolveOr(
        InlineFragment.of(fallback),
        () -> expandExcerpt(reference, context, inline),
        reason -> new Unresolved.Excerpt(reference, context.path(), reason, fallback),
        context);
  }

  // One paragraph joins the text around an inline macro. Anything else is whole blocks.
  private static @Nullable InlineFragment expandExcerpt(
      ExcerptIncludeReference reference, RenderContext context, boolean inline) {
    var excerptContext = context.including();
    return context
        .session()
        .resources()
        .expandExcerpt(
            reference,
            context.path(),
            blocks ->
                inline && blocks.size() == 1 && blocks.getFirst() instanceof Paragraph paragraph
                    ? BlockRenderer.renderInlineParagraph(paragraph, excerptContext)
                    : InlineFragment.blocks(
                        BlockRenderer.renderBlocks(
                            new AdfDocument(1, blocks), excerptContext.outsideHeading())));
  }

  // A bullet list of links, "" when the inventory is authoritatively empty. Only a missing
  // inventory keeps the placeholder. An untitled entry is labelled by file id.
  private static String renderAttachmentsMacro(AdfExtension node, RenderContext context) {
    var session = context.session();
    var attachments = session.attachments();
    var writer = session.writer();
    if (!attachments.isKnown()) {
      var text = authoredText(node, context);
      var fallback = text != null ? text : writer.label(AdfText.extensionPlaceholder(node));
      session
          .events()
          .unresolved(
              new Unresolved.AttachmentInventory(
                  context.path(), Reason.MISSING_INVENTORY, fallback),
              text != null ? Impact.NONE : Impact.PLACEHOLDER);
      return fallback;
    }
    var lines = new ArrayList<String>();
    for (var entry : attachments.entries()) {
      var title = entry.title();
      var label = title == null || title.isBlank() ? entry.fileId() : title;
      var destination = resolveAttachment(AttachmentReferenceRecord.of(entry), context);
      lines.add("- " + writer.link(label, destination));
    }
    return String.join("\n", lines);
  }

  private static String renderTocMacro(TocLevelRange range, RenderContext context) {
    var writer = context.session().writer();
    return MarkdownBlocks.nestedList(
        context.session().headingOutline().headings().stream()
            .filter(heading -> range.includes(heading.level()))
            .map(
                heading ->
                    new NestedItem(
                        heading.level(), writer.link(heading.text(), "#" + heading.anchor())))
            .toList());
  }

  private static String renderIframeMacro(Iframe iframe, RenderContext context) {
    var writer = context.session().writer();
    var src = iframe.src();
    return src == null ? writer.label(Iframe.LABEL) : writer.link(Iframe.LABEL, src);
  }

  private static String renderViewPdfMacro(ViewPdf pdf, RenderContext context) {
    var session = context.session();
    var writer = session.writer();
    var label = pdf.label();
    var reference = AttachmentReferences.resolve(pdf.fileId(), pdf.name(), session.attachments());
    if (reference != null) {
      return writer.link(label, resolveAttachment(reference, context));
    }
    var fallback = writer.label(label);
    var reason = session.attachments().isKnown() ? Reason.NO_ANSWER : Reason.MISSING_INVENTORY;
    session
        .events()
        .unresolved(
            new Unresolved.UnlistedAttachment(pdf.name(), context.path(), reason, fallback),
            Impact.PLACEHOLDER);
    return fallback;
  }

  // File resolver, then the reference's downloadUrl; else the attachment:<fileId> placeholder.
  private static String resolveAttachment(AttachmentReference reference, RenderContext context) {
    var fallback = "attachment:" + reference.fileId();
    return resolveOr(
        fallback,
        () -> context.session().resources().attachmentSource(reference, context.path()),
        reason -> new Unresolved.Attachment(reference, context.path(), reason, fallback),
        context);
  }

  private static String caption(String label, RenderContext context) {
    // One line, so the emphasis survives any title.
    var text = Strings.collapseLineBreaks(label);
    return "*" + context.session().writer().text(text, false) + "*";
  }
}
