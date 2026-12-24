package dev.nthings.adf4j.internal;

import dev.nthings.adf4j.ast.MacroParams;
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
    var classification = classify(mimeOrType);
    for (var fileName : fileNames) {
      if (classification != null) {
        break;
      }
      classification = classify(inferMediaType(fileName));
    }
    return classification != null && classification;
  }

  private static @Nullable Boolean classify(@Nullable String mimeOrType) {
    var normalized = mimeOrType == null ? null : mimeOrType.strip().toLowerCase(Locale.ROOT);
    if (normalized == null || normalized.isEmpty()) {
      return null;
    }
    if (normalized.equals("image") || normalized.startsWith("image/")) {
      return Boolean.TRUE;
    }
    return normalized.indexOf('/') >= 0 ? Boolean.FALSE : null;
  }

  /// Resolves by file id first (titles can collide), then by title, else from the macro itself.
  /// A title-less entry takes the macro's name.
  public static @Nullable AttachmentReference resolve(
      MacroParams macroParams, AttachmentInventory attachments) {
    var name = macroParams.value("name");
    var fileId =
        Strings.firstNonBlank(
            macroParams.value("fileId"),
            macroParams.value("id"),
            macroParams.value("attachmentId"));

    var entry = attachments.byFileId(fileId);
    if (entry == null) {
      entry = attachments.byTitle(name);
    }
    if (entry == null) {
      return fileId == null
          ? null
          : new AttachmentReferenceRecord(fileId, name, inferMediaType(name), null);
    }
    var title = entry.title();
    return title != null && !title.isBlank()
        ? AttachmentReferenceRecord.of(entry)
        : new AttachmentReferenceRecord(
            entry.fileId(),
            name,
            Strings.firstNonBlank(entry.mediaType(), inferMediaType(name)),
            entry.downloadUrl());
  }

  public static @Nullable String fileName(@Nullable String urlOrPath) {
    if (urlOrPath == null) {
      return null;
    }
    var name = lastPathSegment(urlOrPath.strip());
    return name.isEmpty() ? null : name;
  }

  public static @Nullable String inferMediaType(@Nullable String fileNameOrUrl) {
    if (fileNameOrUrl == null) {
      return null;
    }
    // Query and fragment must not supply or corrupt the extension.
    var name = lastPathSegment(fileNameOrUrl.strip());
    if (name.isEmpty()) {
      return null;
    }

    var dotIdx = name.lastIndexOf('.');
    if (dotIdx < 0) {
      return null;
    }
    var extension = name.substring(dotIdx + 1);
    if (extension.isBlank()) {
      return null;
    }
    return MEDIA_TYPES_BY_EXTENSION.get(extension.toLowerCase(Locale.ROOT));
  }

  private static String lastPathSegment(String value) {
    var end = value.length();
    var hash = value.indexOf('#');
    if (hash >= 0) {
      end = hash;
    }
    var query = value.indexOf('?');
    if (query >= 0 && query < end) {
      end = query;
    }
    var slash = value.lastIndexOf('/', end - 1);
    return value.substring(slash + 1, end);
  }
}
