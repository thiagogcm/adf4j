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
import dev.nthings.adf4j.metadata.AttachmentReference;
import dev.nthings.adf4j.metadata.ExcerptIncludeReference;
import dev.nthings.adf4j.metadata.OutlineHeading;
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

  private final MediaRenderer mediaRenderer;
  private final BlockRenderer blockRenderer;

  MacroRenderer(MediaRenderer mediaRenderer, BlockRenderer blockRenderer) {
    this.mediaRenderer = mediaRenderer;
    this.blockRenderer = blockRenderer;
  }

  // Custom output, else the built-in one. `atLineStart`: true for block output, whose fallback text
  // sits at column 0.
  String renderExtension(AdfExtension node, RenderContext context, boolean atLineStart) {
    var call = new ExtensionCall(node, context, blockRenderer);
    var custom = call.customOutput();
    if (custom != null) {
      return custom;
    }
    return switch (node) {
      case Extension _, InlineExtension _ -> expand(node, context, atLineStart);
      case BodiedExtension _, MultiBodiedExtension _ ->
          MarkdownBlocks.join(List.of(bodyHeader(node, context), call.renderBody()));
    };
  }

  private String expand(AdfExtension node, RenderContext context, boolean atLineStart) {
    return switch (ConfluenceMacro.of(node)) {
      // Media in disguise: same resolver and placeholder semantics.
      case InlineMediaImage(var media) -> mediaRenderer.renderMedia(media, context);
      // Data lives elsewhere in the document, so a caption loses nothing.
      case Chart(var title) -> chartCaption(title, context);
      case PageTree(var reference) -> renderPageTreeMacro(reference, context);
      case Toc(var range) -> renderTocMacro(range, context);
      case Anchor(var id) -> HtmlFragments.anchor(id);
      case Iframe(var src) -> renderIframeMacro(src, context);
      case ViewPdf(var fileId, var name) -> renderViewPdfMacro(fileId, name, context);
      case LegacyChart(var title) ->
          extensionFallback(node, chartLabel(title), context, atLineStart);
      case ExcerptInclude(var reference) ->
          renderExcerptInclude(reference, context, node instanceof InlineExtension, atLineStart);
      case Attachments _ -> renderAttachmentsMacro(node, context, atLineStart);
      case Excerpt _, Other _ ->
          extensionFallback(node, AdfText.extensionPlaceholder(node), context, atLineStart);
    };
  }

  // What precedes a body. A macro never expands over its body.
  private String bodyHeader(AdfExtension node, RenderContext context) {
    // The schema predates multiBodiedExtension, so no macro is known to use it.
    var macro = node instanceof MultiBodiedExtension ? new Other() : ConfluenceMacro.of(node);
    return switch (macro) {
      // Excerpt is transparent: only its body renders.
      case Excerpt _ -> "";
      // The body's data table stays a caption, not a placeholder.
      case Chart(var title) -> chartCaption(title, context);
      case LegacyChart(var title) -> chartCaption(title, context);
      default -> extensionFallback(node, AdfText.extensionPlaceholder(node), context, true);
    };
  }

  // The fallback text the document carries, else `label` as a placeholder for an unsupported macro.
  private String extensionFallback(
      AdfExtension node, String label, RenderContext context, boolean atLineStart) {
    var text = authoredText(node, context, atLineStart);
    if (text != null) {
      return text;
    }
    context.session().events().unsupportedExtension(node, context.path());
    return context.session().writer().label(label);
  }

  // The fallback text the document carries for this extension, or null.
  private @Nullable String authoredText(
      AdfExtension node, RenderContext context, boolean atLineStart) {
    var text = node.text();
    // Attribute text escapes like literal text.
    return text == null || text.isBlank()
        ? null
        : context.session().writer().text(text, atLineStart);
  }

  String renderSyncBlock(SyncBlock node, RenderContext context) {
    return syncBlockLabel(node.resourceId(), context);
  }

  String renderBodiedSyncBlock(BodiedSyncBlock node, RenderContext context) {
    var label = syncBlockLabel(node.resourceId(), context);
    return MarkdownBlocks.join(List.of(label, blockRenderer.renderBlocks(node, context)));
  }

  private String syncBlockLabel(@Nullable String resourceId, RenderContext context) {
    return context.session().writer().label(labelled("Sync block", resourceId));
  }

  private static String labelled(String kind, @Nullable String detail) {
    return detail == null || detail.isBlank() ? kind : kind + ": " + detail;
  }

  // The answer of `lookup`, else the placeholder `fallback`, recorded as the dependency that
  // `missing` builds.
  private static String resolveOr(
      String fallback,
      Supplier<@Nullable String> lookup,
      Function<Reason, UnresolvedResource> missing,
      RenderContext context) {
    var answer = context.session().events().resolve(lookup, Impact.PLACEHOLDER, missing);
    return answer != null ? answer : fallback;
  }

  // Resolver expansion, else the placeholder token (recorded as unresolved).
  private String renderPageTreeMacro(PageTreeReference reference, RenderContext context) {
    var fallback =
        switch (reference.macro()) {
          case CHILDREN -> {
            var depth = reference.depth();
            yield reference.all() || depth.isEmpty()
                ? "{{children}}"
                : "{{children:" + depth.getAsInt() + "}}";
          }
          case PAGETREE -> {
            var root = pageTreeRoot(reference.root());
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
  private @Nullable String expandPageTree(PageTreeReference reference, RenderContext context) {
    var entries = context.session().resources().pageTree(reference, context.path());
    if (entries == null) {
      return null;
    }

    // The shallowest entry starts at column 0, so a deeper root does not indent into a code block.
    var baseDepth = entries.stream().mapToInt(PageTreeEntry::depth).min().orElse(0);
    var lines = new ArrayList<String>();
    for (var entry : entries) {
      var label = pageTreeLabel(entry, context);
      if (label != null) {
        lines.add(MarkdownBlocks.LIST_INDENT.repeat(entry.depth() - baseDepth) + "- " + label);
      }
    }
    return String.join("\n", lines);
  }

  // Link when the page id resolves, else the escaped one-line title; null if nothing renders.
  private @Nullable String pageTreeLabel(PageTreeEntry entry, RenderContext context) {
    var label = Strings.collapseWhitespace(entry.title()).strip();
    var pageId = entry.pageId();
    var href =
        pageId == null || pageId.isBlank()
            ? null
            : context
                .session()
                .events()
                .resolve(
                    () -> context.session().resources().pageLink(pageId, null, context.path()),
                    // The title still names the page; an untitled entry disappears.
                    label.isEmpty() ? Impact.CONTENT_DROPPED : Impact.NONE,
                    reason -> new Unresolved.Page(pageId, context.path(), reason, label));
    if (href != null) {
      return context.session().writer().link(label.isEmpty() ? href : label, href);
    }
    return label.isEmpty() ? null : context.session().writer().text(label, false);
  }

  // Root for the {{pagetree:<root>}} token: whitespace collapsed, braces dropped.
  private @Nullable String pageTreeRoot(@Nullable String root) {
    if (root == null) {
      return null;
    }
    var flattened = Strings.collapseWhitespace(root).replace("{", "").replace("}", "").strip();
    return flattened.isEmpty() ? null : flattened;
  }

  // Resolver expansion, else the labelled placeholder (recorded as unresolved).
  private String renderExcerptInclude(
      ExcerptIncludeReference reference,
      RenderContext context,
      boolean inline,
      boolean atLineStart) {
    var name = reference.excerptName();
    var source = name == null ? reference.page() : reference.page() + " / " + name;
    var fallback = context.session().writer().label("Excerpt include: " + source);
    return resolveOr(
        fallback,
        () -> expandExcerpt(reference, context, inline, atLineStart),
        reason -> new Unresolved.Excerpt(reference, context.path(), reason, fallback),
        context);
  }

  private @Nullable String expandExcerpt(
      ExcerptIncludeReference reference,
      RenderContext context,
      boolean inline,
      boolean atLineStart) {
    var excerptContext = context.including();
    return context
        .session()
        .resources()
        .expandExcerpt(
            reference,
            context.path(),
            blocks ->
                inline && blocks.size() == 1 && blocks.getFirst() instanceof Paragraph paragraph
                    ? blockRenderer.renderBlock(
                        paragraph, excerptContext.withLineStart(atLineStart))
                    : blockRenderer.renderBlocks(new AdfDocument(1, blocks), excerptContext));
  }

  // A bullet list of links, "" when the inventory is authoritatively empty. Only a missing
  // inventory keeps the placeholder. An untitled entry is labelled by file id.
  private String renderAttachmentsMacro(
      AdfExtension node, RenderContext context, boolean atLineStart) {
    var session = context.session();
    var attachments = session.attachments();
    var writer = session.writer();
    if (!attachments.isKnown()) {
      var text = authoredText(node, context, atLineStart);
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

  private String renderTocMacro(TocLevelRange range, RenderContext context) {
    var filtered =
        context.session().headingOutline().headings().stream()
            .filter(heading -> range.includes(heading.level()))
            .toList();

    var baseLevel = filtered.stream().mapToInt(OutlineHeading::level).min().orElse(1);
    var lines = new ArrayList<String>();
    for (var heading : filtered) {
      lines.add(
          MarkdownBlocks.LIST_INDENT.repeat(heading.level() - baseLevel)
              + "- "
              + context.session().writer().link(heading.text(), "#" + heading.anchor()));
    }
    return String.join("\n", lines);
  }

  private String renderIframeMacro(@Nullable String src, RenderContext context) {
    var writer = context.session().writer();
    return src == null ? writer.label("Embedded content") : writer.link("Embedded content", src);
  }

  private String renderViewPdfMacro(
      @Nullable String fileId, @Nullable String name, RenderContext context) {
    var session = context.session();
    var writer = session.writer();
    var label = labelled("PDF", name);
    var reference = AttachmentReferences.resolve(fileId, name, session.attachments());
    if (reference != null) {
      return writer.link(label, resolveAttachment(reference, context));
    }
    var fallback = writer.label(label);
    var reason = session.attachments().isKnown() ? Reason.NO_ANSWER : Reason.MISSING_INVENTORY;
    session
        .events()
        .unresolved(
            new Unresolved.UnlistedAttachment(name, context.path(), reason, fallback),
            Impact.PLACEHOLDER);
    return fallback;
  }

  // File resolver, then the reference's downloadUrl; else the attachment:<fileId> placeholder.
  private String resolveAttachment(AttachmentReference reference, RenderContext context) {
    var fallback = "attachment:" + reference.fileId();
    return resolveOr(
        fallback,
        () -> context.session().resources().attachmentSource(reference, context.path()),
        reason -> new Unresolved.Attachment(reference, context.path(), reason, fallback),
        context);
  }

  private String chartCaption(@Nullable String title, RenderContext context) {
    return "*" + context.session().writer().text(chartLabel(title), false) + "*";
  }

  // One line, so a label token or caption emphasis survives any title.
  private static String chartLabel(@Nullable String title) {
    return labelled("Chart", title == null ? null : Strings.collapseLineBreaks(title));
  }
}
