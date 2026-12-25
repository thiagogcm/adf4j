package dev.nthings.adf4j.metadata;

import dev.nthings.adf4j.internal.ContentMetadataRecord;
import java.util.List;

/// What a document contains and refers to, in source order. Only the library creates it.
///
/// Custom renderer output is not analyzed, so a replaced macro still lists its source references.
/// The JSON output uses these accessor names as keys.
public sealed interface ContentMetadata permits ContentMetadataRecord {

  /// Metadata of a document without content.
  static ContentMetadata empty() {
    return ContentMetadataRecord.EMPTY;
  }

  /// Distinct node ids of the Confluence pages and folders that links and cards point to.
  List<String> pages();

  /// Distinct URLs of the other links and cards, and of external media.
  List<String> links();

  /// Distinct user mentions.
  List<MentionReference> mentions();

  /// Distinct files that the document embeds or links, completed from the attachment inventory.
  List<AttachmentReference> attachments();

  /// The file ids of {@link #attachments}. The document embeds no other file, except those in
  /// {@link #unlistedAttachments}.
  default List<String> referencedFileIds() {
    return attachments().stream().map(AttachmentReference::fileId).toList();
  }

  /// Distinct names of the files that attachment macros give by name alone and that are not in the
  /// attachment inventory. Their file ids are unknown, so {@link #attachments} does not have them.
  List<String> unlistedAttachments();

  /// Every `pagetree` and `children` macro.
  List<PageTreeReference> pageTrees();

  /// Every `excerpt-include` macro.
  List<ExcerptIncludeReference> excerptIncludes();

  /// The excerpts that the document defines, with their source content.
  List<ExcerptDefinition> excerpts();

  /// The heading outline.
  List<OutlineHeading> headings();
}
