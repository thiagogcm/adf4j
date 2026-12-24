package dev.nthings.adf4j.result;

import dev.nthings.adf4j.ast.AdfMedia;
import dev.nthings.adf4j.internal.Unresolved;
import dev.nthings.adf4j.metadata.AttachmentReference;
import dev.nthings.adf4j.metadata.ExcerptIncludeReference;
import dev.nthings.adf4j.metadata.PageTreeReference;
import org.jspecify.annotations.Nullable;

/// A dependency missing from the output. Each kind carries the value that its resolver's request
/// holds, so a caller can look the missing ones up and convert again. Only the library creates
/// them.
///
/// The hierarchy grows with the resolvers, so a consumer `switch` keeps a `default`.
public sealed interface UnresolvedResource {

  /// Why the dependency is missing.
  enum Reason {
    /// No resolver is set, or every source declined.
    NO_ANSWER,
    /// The caller supplied no attachment inventory to look in.
    MISSING_INVENTORY,
    /// A resolver threw, and no other source answered.
    CALLBACK_FAILED
  }

  /// JSON Pointer to the node that needs the dependency.
  String path();

  Reason reason();

  /// What the output shows instead.
  String fallback();

  /// A media node without a destination, as in `FileRequest.media()`.
  sealed interface Media extends UnresolvedResource permits Unresolved.Media {
    AdfMedia media();
  }

  /// An attachment without a destination, as in `FileRequest.attachment()`.
  sealed interface Attachment extends UnresolvedResource permits Unresolved.Attachment {
    AttachmentReference reference();
  }

  /// An attachment macro without a file id, whose file name is not in the inventory.
  sealed interface UnlistedAttachment extends UnresolvedResource
      permits Unresolved.UnlistedAttachment {
    /// The file name, or `null` when the macro has none.
    @Nullable String name();
  }

  /// An `attachments` macro that has no inventory to list.
  sealed interface AttachmentInventory extends UnresolvedResource
      permits Unresolved.AttachmentInventory {}

  /// A page-tree entry without a destination.
  sealed interface Page extends UnresolvedResource permits Unresolved.Page {
    /// The page node id, as in `PageLinkRequest.pageId()`.
    String pageId();
  }

  /// A `pagetree` or `children` macro without entries, as in `PageTreeRequest.reference()`.
  sealed interface PageTree extends UnresolvedResource permits Unresolved.PageTree {
    PageTreeReference reference();
  }

  /// An `excerpt-include` macro without content, as an excerpt resolver receives it.
  sealed interface Excerpt extends UnresolvedResource permits Unresolved.Excerpt {
    ExcerptIncludeReference reference();
  }
}
