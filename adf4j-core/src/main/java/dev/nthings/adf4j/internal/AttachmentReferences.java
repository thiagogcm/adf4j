package dev.nthings.adf4j.internal;

import dev.nthings.adf4j.metadata.AttachmentReference;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public final class AttachmentReferences {

  private static final Map<String, String> MEDIA_TYPES_BY_EXTENSION =
      Map.ofEntries(
          Map.entry("7z", "application/x-7z-compressed"),
          Map.entry("aac", "audio/aac"),
          Map.entry("avi", "video/x-msvideo"),
          Map.entry("bmp", "image/bmp"),
          Map.entry("css", "text/css"),
          Map.entry("csv", "text/csv"),
          Map.entry("doc", "application/msword"),
          Map.entry(
              "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
          Map.entry("flac", "audio/flac"),
          Map.entry("gif", "image/gif"),
          Map.entry("gz", "application/gzip"),
          Map.entry("htm", "text/html"),
          Map.entry("html", "text/html"),
          Map.entry("jfif", "image/jpeg"),
          Map.entry("jpe", "image/jpeg"),
          Map.entry("jpeg", "image/jpeg"),
          Map.entry("jpg", "image/jpeg"),
          Map.entry("js", "text/javascript"),
          Map.entry("json", "application/json"),
          Map.entry("m4a", "audio/mp4"),
          Map.entry("m4v", "video/mp4"),
          Map.entry("md", "text/markdown"),
          Map.entry("mov", "video/quicktime"),
          Map.entry("mp3", "audio/mpeg"),
          Map.entry("mp4", "video/mp4"),
          Map.entry("mpeg", "video/mpeg"),
          Map.entry("mpg", "video/mpeg"),
          Map.entry("odp", "application/vnd.oasis.opendocument.presentation"),
          Map.entry("ods", "application/vnd.oasis.opendocument.spreadsheet"),
          Map.entry("odt", "application/vnd.oasis.opendocument.text"),
          Map.entry("ogg", "audio/ogg"),
          Map.entry("pdf", "application/pdf"),
          Map.entry("png", "image/png"),
          Map.entry("ppt", "application/vnd.ms-powerpoint"),
          Map.entry(
              "pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
          Map.entry("rar", "application/vnd.rar"),
          Map.entry("rtf", "application/rtf"),
          Map.entry("svg", "image/svg+xml"),
          Map.entry("svgz", "image/svg+xml"),
          Map.entry("tar", "application/x-tar"),
          Map.entry("tif", "image/tiff"),
          Map.entry("tiff", "image/tiff"),
          Map.entry("txt", "text/plain"),
          Map.entry("wav", "audio/x-wav"),
          Map.entry("webm", "video/webm"),
          Map.entry("webp", "image/webp"),
          Map.entry("xls", "application/vnd.ms-excel"),
          Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
          Map.entry("xml", "application/xml"),
          Map.entry("zip", "application/zip"));

  private AttachmentReferences() {}

  /// Classifies by MIME or type, then by each name's extension. Unknown counts as non-image.
  public static boolean isImage(@Nullable String mimeOrType, @Nullable String... fileNames) {
    var stated = mimeOrType == null ? "" : mimeOrType.strip().toLowerCase(Locale.ROOT);
    if (stated.equals("image") || stated.startsWith("image/")) {
      return true;
    }
    // Any other bare kind, such as `file`, leaves the format open.
    if (stated.indexOf('/') >= 0) {
      return false;
    }
    for (var fileName : fileNames) {
      var inferred = inferMediaType(fileName);
      if (inferred != null) {
        return inferred.startsWith("image/");
      }
    }
    return false;
  }

  /// The file a macro names. Resolves by file id first (titles can collide), then by title, else
  /// from the macro itself. A title-less entry takes the macro's name.
  public static @Nullable AttachmentReference resolve(
      @Nullable String fileId, @Nullable String name, AttachmentInventory attachments) {
    var entry = attachments.byFileId(fileId);
    if (entry == null) {
      entry = attachments.byTitle(name);
    }
    if (entry != null) {
      return AttachmentReferenceRecord.of(entry, name);
    }
    return fileId == null
        ? null
        : new AttachmentReferenceRecord(fileId, name, inferMediaType(name), null);
  }

  /// The last path segment, without query and fragment; `null` when there is none.
  public static @Nullable String fileName(@Nullable String urlOrPath) {
    if (urlOrPath == null) {
      return null;
    }
    var path = urlOrPath.strip().split("[?#]", 2)[0];
    var name = path.substring(path.lastIndexOf('/') + 1);
    return name.isEmpty() ? null : name;
  }

  public static @Nullable String inferMediaType(@Nullable String fileNameOrUrl) {
    var name = fileName(fileNameOrUrl);
    if (name == null) {
      return null;
    }
    var dot = name.lastIndexOf('.');
    return dot < 0
        ? null
        : MEDIA_TYPES_BY_EXTENSION.get(name.substring(dot + 1).toLowerCase(Locale.ROOT));
  }
}
