package dev.nthings.adf4j.result;

import dev.nthings.adf4j.internal.DiagnosticRecord;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// One occurrence of a machine-readable issue. A cause met in three places yields three
/// diagnostics. Only the library creates them.
public sealed interface Diagnostic permits DiagnosticRecord {

  /// `ERROR` fails the operation. `WARNING` means the result lost or could not resolve something.
  /// `INFO` is context, including cosmetic loss.
  enum Severity {
    INFO,
    WARNING,
    ERROR
  }

  /// What one occurrence did to the rendered output. The same code can have a different impact in
  /// a different place. Parsing and validation render nothing, so their diagnostics have `NONE`.
  enum Impact {
    /// The output shows everything this occurrence stands for, or nothing was rendered.
    NONE,
    /// The content is there without its visual style.
    STYLE_OMITTED,
    /// The content is there in a different structure.
    STRUCTURE_CHANGED,
    /// A label, token or synthetic reference stands in for the content.
    PLACEHOLDER,
    /// The output has no trace of the content.
    CONTENT_DROPPED
  }

  /// Causes, each with one fixed {@link Severity}.
  enum Code {
    /// The payload is not valid JSON, is nested too deeply, or holds a number too large to read.
    INVALID_JSON(Severity.ERROR),
    EMPTY_INPUT(Severity.ERROR),
    INVALID_OPTIONS(Severity.ERROR),
    SCHEMA_VIOLATION(Severity.ERROR),
    UNKNOWN_NODE_REJECTED(Severity.ERROR),
    /// A caller's resolver or renderer threw. The library continued with its next source.
    CALLBACK_FAILED(Severity.WARNING),
    /// The root is not a JSON object.
    INVALID_ROOT_TYPE(Severity.ERROR),
    /// The root `type` is not `doc`.
    INVALID_ROOT_NODE(Severity.ERROR),
    /// The root has no integer `version`.
    INVALID_VERSION(Severity.ERROR),
    /// The root `content` is not an array.
    INVALID_CONTENT(Severity.ERROR),
    /// The root `version` is not `1`; parsing continues best effort.
    UNSUPPORTED_VERSION(Severity.WARNING),
    /// Malformed JSON that the AST cannot hold is lost on write.
    UNPRESERVED_JSON(Severity.WARNING),
    UNKNOWN_NODE_PLACEHOLDER(Severity.WARNING),
    UNKNOWN_NODE_SKIPPED(Severity.WARNING),
    UNKNOWN_NODE_PRESERVED(Severity.INFO),
    /// A known node sits in a parent that cannot hold it, such as a paragraph directly in a list.
    MISPLACED_NODE_DROPPED(Severity.WARNING),
    UNKNOWN_MARK_DROPPED(Severity.WARNING),
    UNSUPPORTED_MACRO(Severity.WARNING),
    /// A media node has no destination.
    MEDIA_UNRESOLVED(Severity.WARNING),
    /// An attachment is not in the inventory, or has no destination.
    ATTACHMENT_UNRESOLVED(Severity.WARNING),
    /// A page listed by a page tree has no destination.
    PAGE_UNRESOLVED(Severity.WARNING),
    PAGE_TREE_UNRESOLVED(Severity.WARNING),
    EXCERPT_UNRESOLVED(Severity.WARNING),
    /// An `attachments` macro lists files, and the caller supplied no inventory.
    ATTACHMENT_INVENTORY_MISSING(Severity.WARNING),
    /// A known mark, such as `textColor`, has no form in the output.
    VISUAL_MARK_OMITTED(Severity.INFO),
    /// A table gained or promoted a header row that the source does not have.
    TABLE_RESTRUCTURED(Severity.INFO),
    /// Layout columns became sequential blocks.
    LAYOUT_FLATTENED(Severity.INFO);

    private final Severity severity;

    Code(Severity severity) {
      this.severity = severity;
    }

    public Severity severity() {
      return severity;
    }
  }

  Code code();

  /// Fixed by {@link #code}.
  default Severity severity() {
    return code().severity();
  }

  Impact impact();

  /// JSON Pointer to the occurrence in the source. The empty pointer is the whole input. Content
  /// that an `excerpt-include` macro brings from another page has the pointer of that macro.
  String path();

  /// English text for people. Match on {@link #code} and {@link #details} instead.
  String message();

  /// Facts about this occurrence, such as the `type` of an unknown node, in a stable order.
  Map<String, String> details();

  /// The exception behind the issue. Java-only: portable JSON omits it.
  @Nullable Throwable cause();

  /// One line for a log, such as `[WARNING] MEDIA_UNRESOLVED at /content/0: Media 'a1' not
  /// resolved.`
  @Override
  String toString();
}
