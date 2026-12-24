package dev.nthings.adf4j.internal;

import dev.nthings.adf4j.ast.AdfExtension;
import dev.nthings.adf4j.ast.AdfMark;
import dev.nthings.adf4j.ast.AdfMedia;
import dev.nthings.adf4j.ast.AdfUnknown;
import dev.nthings.adf4j.ast.Emoji;
import dev.nthings.adf4j.ast.Link;
import dev.nthings.adf4j.ast.Mention;
import dev.nthings.adf4j.ast.Status;
import dev.nthings.adf4j.ast.UnknownBlock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// Plain-text labels shared by analyze and render; the renderer adds escaping.
public final class AdfText {

  /// What an inline card with neither a title nor a URL renders as.
  public static final String INLINE_CARD_LABEL = "Inline card";

  private AdfText() {}

  public static String emojiLabel(Emoji emoji) {
    return Objects.requireNonNullElse(Strings.firstNonBlank(emoji.text(), emoji.shortName()), "");
  }

  public static String mentionLabel(Mention mention) {
    var text = mention.text();
    if (!text.isBlank()) {
      return text;
    }
    var id = Strings.firstNonBlank(mention.id(), mention.localId());
    return id != null ? "@" + id : "@unknown";
  }

  public static String statusLabel(Status status) {
    var text = status.text();
    return text == null || text.isBlank() ? "status" : text;
  }

  /// `type/key`, or the key alone, or `null` for an extension without a key.
  public static @Nullable String extensionName(AdfExtension extension) {
    var type = extension.extensionType();
    var key = extension.extensionKey();
    return type == null || key == null ? key : type + "/" + key;
  }

  public static String extensionPlaceholder(AdfExtension extension) {
    var name = extensionName(extension);
    return labelled("Extension", name);
  }

  /// `kind: detail`, or `kind` alone without a detail.
  public static String labelled(String kind, @Nullable String detail) {
    return detail == null || detail.isBlank() ? kind : kind + ": " + detail;
  }

  /// Inner text of the `[Unsupported: …]` placeholder. A blank type keeps the generic form.
  public static String unsupportedLabel(AdfUnknown node) {
    var kind = node instanceof UnknownBlock ? "Unsupported" : "Unsupported inline";
    return labelled(kind, node.type());
  }

  /// The last link mark, including one without an `href`, which leaves the node unlinked.
  /// Rendering and metadata share it.
  public static @Nullable Link effectiveLink(List<AdfMark> marks) {
    var index = effectiveLinkIndex(marks);
    return index < 0 ? null : (Link) marks.get(index);
  }

  /// Index of {@link #effectiveLink} in `marks`, or `-1`.
  public static int effectiveLinkIndex(List<AdfMark> marks) {
    for (var i = marks.size() - 1; i >= 0; i--) {
      if (marks.get(i) instanceof Link) {
        return i;
      }
    }
    return -1;
  }

  public static String mediaAlt(AdfMedia media) {
    var label = Strings.firstNonBlank(media.alt(), media.fileName(), media.name());
    return label == null ? "media" : label;
  }

  public static int clampHeadingLevel(int level) {
    return Math.clamp(level, 1, 6);
  }

  // Under 10^11 is epoch seconds, else epoch milliseconds. Non-numeric input is returned as-is.
  public static String dateFromTimestamp(@Nullable String timestamp) {
    if (timestamp == null || timestamp.isBlank()) {
      return "";
    }

    try {
      var value = Long.parseLong(timestamp);
      // Math.abs(Long.MIN_VALUE) stays negative, so it is excluded explicitly.
      var instant =
          value != Long.MIN_VALUE && Math.abs(value) < 100_000_000_000L
              ? Instant.ofEpochSecond(value)
              : Instant.ofEpochMilli(value);
      return instant.atZone(ZoneOffset.UTC).toLocalDate().toString();
    } catch (NumberFormatException | DateTimeException _) {
      return timestamp;
    }
  }
}
