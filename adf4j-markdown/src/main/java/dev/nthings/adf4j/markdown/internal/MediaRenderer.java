package dev.nthings.adf4j.markdown.internal;

import dev.nthings.adf4j.ast.AdfBlock;
import dev.nthings.adf4j.ast.AdfMedia;
import dev.nthings.adf4j.ast.Caption;
import dev.nthings.adf4j.ast.Media;
import dev.nthings.adf4j.ast.MediaGroup;
import dev.nthings.adf4j.ast.MediaSingle;
import dev.nthings.adf4j.internal.AttachmentReferences;
import dev.nthings.adf4j.internal.Strings;
import dev.nthings.adf4j.internal.Unresolved;
import dev.nthings.adf4j.result.Diagnostic.Impact;
import java.util.ArrayList;
import java.util.List;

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
                () -> session.resources().mediaSource(media, attachment, context.path()),
                Impact.PLACEHOLDER,
                reason -> new Unresolved.Media(media, context.path(), reason, placeholder));
    var destination = resolvedSource != null ? resolvedSource : placeholder;
    var title = attachment == null ? null : attachment.title();

    // Non-images (PDF, video, archive, …) become links; an image embed breaks. A type missing from
    // the node (as in Confluence) falls back to the inventory or the extension.
    var isImage =
        AttachmentReferences.isImage(
            Strings.firstNonBlank(
                media.fileMimeType(),
                media.mediaType(),
                attachment == null ? null : attachment.mediaType()),
            media.fileName(),
            media.name(),
            media.alt(),
            title,
            media.url(),
            resolvedSource);
    if (!isImage) {
      // Inventory title before the destination: a downloadUrl's last segment may be "download".
      var label =
          Strings.firstNonBlank(
              media.name(),
              media.fileName(),
              media.alt(),
              title,
              AttachmentReferences.fileName(resolvedSource));
      return session.writer().link(label == null ? "file" : label, destination);
    }

    var alt = Strings.firstNonBlank(media.alt(), media.fileName(), media.name(), title);
    return "![%s](%s)%s"
        .formatted(
            session.writer().alt(alt == null ? "media" : alt),
            MarkdownText.escapeUrlDestination(destination),
            // Non-GFM: opt-in only.
            session.markdown().imageSizeAttributes() ? sizeAttributes(media) : "");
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

  // {width=… height=…}, with the sizes the node has.
  private static String sizeAttributes(AdfMedia media) {
    var sizes = new ArrayList<String>();
    for (var key : List.of("width", "height")) {
      var pixels = Math.round((float) media.attrs().number(key, 0));
      if (pixels > 0) {
        sizes.add(key + "=" + pixels);
      }
    }
    return sizes.isEmpty() ? "" : "{" + String.join(" ", sizes) + "}";
  }
}
