package dev.nthings.adf4j.internal;

import dev.nthings.adf4j.metadata.AttachmentReference;
import dev.nthings.adf4j.metadata.ContentMetadata;
import dev.nthings.adf4j.metadata.ExcerptDefinition;
import dev.nthings.adf4j.metadata.ExcerptIncludeReference;
import dev.nthings.adf4j.metadata.MentionReference;
import dev.nthings.adf4j.metadata.OutlineHeading;
import dev.nthings.adf4j.metadata.PageTreeReference;
import java.util.List;

/// The only {@link ContentMetadata}.
public record ContentMetadataRecord(
    List<String> pages,
    List<String> links,
    List<MentionReference> mentions,
    List<AttachmentReference> attachments,
    List<String> unlistedAttachments,
    List<PageTreeReference> pageTrees,
    List<ExcerptIncludeReference> excerptIncludes,
    List<ExcerptDefinition> excerpts,
    List<OutlineHeading> headings)
    implements ContentMetadata {

  public static final ContentMetadata EMPTY =
      new ContentMetadataRecord(
          List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
          List.of());

  public ContentMetadataRecord {
    pages = List.copyOf(pages);
    links = List.copyOf(links);
    mentions = List.copyOf(mentions);
    attachments = List.copyOf(attachments);
    unlistedAttachments = List.copyOf(unlistedAttachments);
    pageTrees = List.copyOf(pageTrees);
    excerptIncludes = List.copyOf(excerptIncludes);
    excerpts = List.copyOf(excerpts);
    headings = List.copyOf(headings);
  }
}
