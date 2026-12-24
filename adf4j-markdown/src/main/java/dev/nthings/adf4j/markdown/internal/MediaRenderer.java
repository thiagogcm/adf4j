package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.ast.AdfBlock;
import dev.nthings.adf4j.ast.AdfMedia;
import dev.nthings.adf4j.ast.Caption;
import dev.nthings.adf4j.ast.Media;
import dev.nthings.adf4j.ast.MediaGroup;
import dev.nthings.adf4j.ast.MediaSingle;
import dev.nthings.adf4j.internal.AdfText;
import dev.nthings.adf4j.internal.AttachmentReferences;
import dev.nthings.adf4j.internal.Strings;
import dev.nthings.adf4j.internal.Unresolved;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.result.Diagnostic.Impact;
import java.util.ArrayList;
import org.jspecify.annotations.Nullable;

final class MediaRenderer {

  private final TextMarkRenderer markRenderer;
  private final BlockRenderer blockRenderer;

  MediaRenderer(TextMarkRenderer markRenderer, BlockRenderer blockRenderer) {
    this.markRenderer = markRenderer;
    this.blockRenderer = blockRenderer;
  }

  String renderMediaSingle(MediaSingle node, RenderContext context) {
    // A link can't span the blank line between images, so each wrapper covers one image.
    var blocks = new ArrayList<String>();
    var captions = new ArrayList<String>();
    for (var child : context.children(node, AdfBlock.class)) {
      switch (child.node()) {
        case Media media -> {
          var image = blockRenderer.renderBlock(media, context.at(child));
          blocks.add(markRenderer.applyMarks(image, node.marks(), context));
        }
        case Caption caption ->
            captions.add(blockRenderer.renderCaption(caption, context.at(child)));
        default -> context.reportDropped(child, node);
      }
    }
    captions.stream().filter(caption -> !caption.isBlank()).forEach(blocks::add);
    return String.join("\n\n", blocks);
  }

  String renderMediaGroup(MediaGroup node, RenderContext context) {
    // Single newline: one visual cluster.
    return String.join(
        "\n",
        context.children(node, Media.class).stream()
            .map(media -> blockRenderer.renderBlock(media.node(), context.at(media)))
            .toList());
  }

  String renderMedia(AdfMedia node, RenderContext context) {
    var rendered = renderEmbedOrLink(node, context);
    return markRenderer.applyMarks(rendered, node.marks(), context);
  }

  private String renderEmbedOrLink(AdfMedia media, RenderContext context) {
    var session = context.session();
    var attachment = session.attachments().byFileId(media.id());
    var placeholder = placeholder(media);
    var resolvedSource =
        session
            .events()
            .resolve(
                () -> session.resources().mediaSource(media, context.path()),
                Impact.PLACEHOLDER,
                reason -> new Unresolved.Media(media, context.path(), reason, placeholder));
    var destination = resolvedSource != null ? resolvedSource : placeholder;

    // Non-images (PDF, video, archive, …) become links; an image embed breaks.
    if (!isImage(media, attachment, resolvedSource)) {
      // Inventory title first: a downloadUrl's last segment may be "download".
      var destinationFileName =
          attachment != null && notBlank(attachment.title())
              ? attachment.title()
              : AttachmentReferences.fileName(resolvedSource);
      return session.writer().link(fileLabel(media, destinationFileName), destination);
    }

    // {width= height=} is non-GFM: opt-in only.
    var source = MarkdownText.escapeUrlDestination(destination);
    var attributeSuffix =
        session.markdown().imageSizeAttributes()
            ? renderImageAttributeSuffix(
                positiveInteger(media.width()), positiveInteger(media.height()))
            : "";
    return "![%s](%s)%s"
        .formatted(session.writer().alt(imageAlt(media, attachment)), source, attributeSuffix);
  }

  // Name, file name, alt, then destination file name; else "file".
  private String fileLabel(AdfMedia media, @Nullable String destinationFileName) {
    var label =
        Strings.firstNonBlank(media.name(), media.fileName(), media.alt(), destinationFileName);
    return label == null ? "file" : label;
  }

  private String imageAlt(AdfMedia media, @Nullable AttachmentEntry attachment) {
    var alt = AdfText.mediaAlt(media);
    if (!"media".equals(alt) || attachment == null) {
      return alt;
    }
    var title = attachment.title();
    return title == null || title.isBlank() ? alt : title;
  }

  // A type missing from the node (as in Confluence) falls back to the inventory or the extension.
  private boolean isImage(
      AdfMedia media, @Nullable AttachmentEntry attachment, @Nullable String resolvedSource) {
    var mimeOrType = Strings.firstNonBlank(media.fileMimeType(), media.mediaType());
    if (mimeOrType == null && attachment != null) {
      mimeOrType = attachment.mediaType();
    }
    var attachmentTitle = attachment == null ? null : attachment.title();
    return AttachmentReferences.isImage(
        mimeOrType,
        media.fileName(),
        media.name(),
        media.alt(),
        attachmentTitle,
        media.url(),
        resolvedSource);
  }

  private static boolean notBlank(@Nullable String value) {
    return value != null && !value.isBlank();
  }

  // Synthetic media:collection/id reference; "media" when the id is absent.
  private String placeholder(AdfMedia media) {
    var id = media.id();
    if (id == null || id.isBlank()) {
      return "media";
    }

    var collection = media.collection();
    if (collection == null || collection.isBlank()) {
      return "media:%s".formatted(id);
    }
    return "media:%s/%s".formatted(collection, id);
  }

  private String renderImageAttributeSuffix(@Nullable Integer width, @Nullable Integer height) {
    var attributes = new ArrayList<String>();
    if (width != null) {
      attributes.add("width=%d".formatted(width));
    }
    if (height != null) {
      attributes.add("height=%d".formatted(height));
    }
    if (attributes.isEmpty()) {
      return "";
    }
    return "{%s}".formatted(String.join(" ", attributes));
  }

  private @Nullable Integer positiveInteger(@Nullable String rawValue) {
    if (rawValue == null || rawValue.isBlank()) {
      return null;
    }
    try {
      var parsed = Math.round(Float.parseFloat(rawValue));
      return parsed > 0 ? parsed : null;
    } catch (NumberFormatException _) {
      return null;
    }
  }
}
