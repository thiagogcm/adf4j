package dev.nthings.adf4j.internal.parser;

import dev.nthings.adf4j.ast.AdfBlock;
import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.ast.AdfInline;
import dev.nthings.adf4j.ast.AdfMark;
import dev.nthings.adf4j.ast.Alignment;
import dev.nthings.adf4j.ast.Annotation;
import dev.nthings.adf4j.ast.Attributes;
import dev.nthings.adf4j.ast.BackgroundColor;
import dev.nthings.adf4j.ast.BlockCard;
import dev.nthings.adf4j.ast.BlockTaskItem;
import dev.nthings.adf4j.ast.Blockquote;
import dev.nthings.adf4j.ast.BodiedExtension;
import dev.nthings.adf4j.ast.BodiedSyncBlock;
import dev.nthings.adf4j.ast.Border;
import dev.nthings.adf4j.ast.Breakout;
import dev.nthings.adf4j.ast.BulletList;
import dev.nthings.adf4j.ast.Caption;
import dev.nthings.adf4j.ast.Code;
import dev.nthings.adf4j.ast.CodeBlock;
import dev.nthings.adf4j.ast.DataConsumer;
import dev.nthings.adf4j.ast.Date;
import dev.nthings.adf4j.ast.DecisionItem;
import dev.nthings.adf4j.ast.DecisionList;
import dev.nthings.adf4j.ast.Em;
import dev.nthings.adf4j.ast.EmbedCard;
import dev.nthings.adf4j.ast.Emoji;
import dev.nthings.adf4j.ast.Expand;
import dev.nthings.adf4j.ast.Extension;
import dev.nthings.adf4j.ast.ExtensionFrame;
import dev.nthings.adf4j.ast.FontSize;
import dev.nthings.adf4j.ast.Fragment;
import dev.nthings.adf4j.ast.HardBreak;
import dev.nthings.adf4j.ast.Heading;
import dev.nthings.adf4j.ast.Indentation;
import dev.nthings.adf4j.ast.InlineCard;
import dev.nthings.adf4j.ast.InlineExtension;
import dev.nthings.adf4j.ast.LayoutColumn;
import dev.nthings.adf4j.ast.LayoutSection;
import dev.nthings.adf4j.ast.Link;
import dev.nthings.adf4j.ast.ListItem;
import dev.nthings.adf4j.ast.Media;
import dev.nthings.adf4j.ast.MediaGroup;
import dev.nthings.adf4j.ast.MediaInline;
import dev.nthings.adf4j.ast.MediaSingle;
import dev.nthings.adf4j.ast.Mention;
import dev.nthings.adf4j.ast.MultiBodiedExtension;
import dev.nthings.adf4j.ast.NestedExpand;
import dev.nthings.adf4j.ast.OrderedList;
import dev.nthings.adf4j.ast.Panel;
import dev.nthings.adf4j.ast.Paragraph;
import dev.nthings.adf4j.ast.Placeholder;
import dev.nthings.adf4j.ast.Rule;
import dev.nthings.adf4j.ast.Status;
import dev.nthings.adf4j.ast.Strike;
import dev.nthings.adf4j.ast.Strong;
import dev.nthings.adf4j.ast.SubSup;
import dev.nthings.adf4j.ast.SyncBlock;
import dev.nthings.adf4j.ast.Table;
import dev.nthings.adf4j.ast.TableCell;
import dev.nthings.adf4j.ast.TableRow;
import dev.nthings.adf4j.ast.TaskItem;
import dev.nthings.adf4j.ast.TaskList;
import dev.nthings.adf4j.ast.Text;
import dev.nthings.adf4j.ast.TextColor;
import dev.nthings.adf4j.ast.Underline;
import dev.nthings.adf4j.internal.DiagnosticRecord;
import dev.nthings.adf4j.internal.Strings;
import dev.nthings.adf4j.internal.json.JsonWriter;
import dev.nthings.adf4j.result.Diagnostic;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// Maps ADF JSON onto the AST without interpreting it. Records keep `attrs`, `content`, and
/// `marks`; an unknown `type` keeps its raw JSON. Anything the AST cannot hold (non-object
/// elements, unknown keys, non-array `content`, non-string `text`) is one `UNPRESERVED_JSON`
/// warning: writing it back drops it. Holds the report of one parse, so each parse takes its own.
final class AdfAstParser {

  private static final Set<String> NODE_FIELDS = Set.of("attrs", "content", "marks");
  private static final Set<String> ROOT_KEYS = Set.of("type", "version", "content");
  private static final Set<String> LEAF_KEYS = Set.of("type", "attrs", "marks");
  private static final Set<String> CONTAINER_KEYS = Set.of("type", "attrs", "content", "marks");
  private static final Set<String> TEXT_KEYS = Set.of("type", "attrs", "text", "marks");
  private static final Set<String> MARK_KEYS = Set.of("type", "attrs");

  // The JSON Pointer of the node or mark being read.
  private final StringBuilder path = new StringBuilder();
  private final List<Diagnostic> issues = new ArrayList<>();

  List<Diagnostic> issues() {
    return List.copyOf(issues);
  }

  /// `root` has passed {@link RootValidator}.
  AdfDocument document(Map<String, @Nullable Object> root) {
    checkKeys(root, "doc", ROOT_KEYS);
    var version = root.get("version");
    if (!(version instanceof Number)) {
      unpreserved("/version", "doc", "version", "is not an integer");
    }
    return new AdfDocument(
        Objects.requireNonNull(RootValidator.versionOf(version)), blocks(root, "doc"));
  }

  // `field` of the `type` object at `path` holds JSON the AST cannot, at `location` below it.
  // `problem` completes "type.field ...".
  private void unpreserved(String location, String type, String field, String problem) {
    issues.add(
        DiagnosticRecord.of(
                Diagnostic.Code.UNPRESERVED_JSON,
                path + location,
                "Malformed JSON is lost on write: " + type + "." + field + " " + problem + ".")
            .withDetail("type", type)
            .withDetail("field", field));
  }

  private List<AdfBlock> blocks(Map<String, @Nullable Object> parent, String parentType) {
    return children(parent, parentType, "content", this::block);
  }

  private List<AdfMark> marks(Map<String, @Nullable Object> parent, String parentType) {
    return children(parent, parentType, "marks", this::mark);
  }

  // Maps the field's object elements through fn. The only array traversal.
  private <T> List<T> children(
      Map<String, @Nullable Object> parent,
      String parentType,
      String field,
      Function<Map<String, @Nullable Object>, T> fn) {
    var value = parent.get(field);
    if (isAbsent(value)) {
      return List.of();
    }
    if (!(value instanceof List<?> elements)) {
      unpreserved("/" + field, parentType, field, "is not an array");
      return List.of();
    }
    var result = new ArrayList<T>(elements.size());
    var parentLength = path.length();
    for (var i = 0; i < elements.size(); i++) {
      if (elements.get(i) instanceof Map<?, ?> child) {
        path.append('/').append(field).append('/').append(i);
        result.add(fn.apply(members(child)));
        path.setLength(parentLength);
      } else {
        unpreserved("/" + field + "/" + i, parentType, field, "has a non-object element");
      }
    }
    return result;
  }

  private AdfBlock withBlocks(
      Map<String, @Nullable Object> node, String type, ContainerFactory<AdfBlock> factory) {
    return factory.create(attrs(node, type, CONTAINER_KEYS), blocks(node, type), marks(node, type));
  }

  private AdfBlock withInlines(
      Map<String, @Nullable Object> node, String type, ContainerFactory<AdfInline> factory) {
    return factory.create(
        attrs(node, type, CONTAINER_KEYS),
        children(node, type, "content", this::inline),
        marks(node, type));
  }

  private <N> N leaf(
      Map<String, @Nullable Object> node,
      String type,
      BiFunction<Attributes, List<AdfMark>, N> factory) {
    return factory.apply(attrs(node, type, LEAF_KEYS), marks(node, type));
  }

  private AdfMark markOf(
      Map<String, @Nullable Object> node, String type, Function<Attributes, AdfMark> factory) {
    return factory.apply(attrs(node, type, MARK_KEYS));
  }

  AdfBlock block(Map<String, @Nullable Object> node) {
    var type = scalar(node, "type");
    return switch (type) {
      case "paragraph" -> withInlines(node, type, Paragraph::new);
      case "heading" -> withInlines(node, type, Heading::new);
      case "blockquote" -> withBlocks(node, type, Blockquote::new);
      case "codeBlock" -> withInlines(node, type, CodeBlock::new);
      case "panel" -> withBlocks(node, type, Panel::new);
      case "rule" -> leaf(node, type, Rule::new);
      case "bulletList" -> withBlocks(node, type, BulletList::new);
      case "orderedList" -> withBlocks(node, type, OrderedList::new);
      case "listItem" -> withBlocks(node, type, ListItem::new);
      case "taskList" -> withBlocks(node, type, TaskList::new);
      case "taskItem" -> withInlines(node, type, TaskItem::new);
      case "blockTaskItem" -> withBlocks(node, type, BlockTaskItem::new);
      case "decisionList" -> withBlocks(node, type, DecisionList::new);
      case "decisionItem" -> withInlines(node, type, DecisionItem::new);
      case "table" -> withBlocks(node, type, Table::new);
      case "tableRow" -> withBlocks(node, type, TableRow::new);
      case "tableCell" ->
          withBlocks(
              node, type, (attrs, content, marks) -> new TableCell(false, attrs, content, marks));
      case "tableHeader" ->
          withBlocks(
              node, type, (attrs, content, marks) -> new TableCell(true, attrs, content, marks));
      case "mediaSingle" -> withBlocks(node, type, MediaSingle::new);
      case "mediaGroup" -> withBlocks(node, type, MediaGroup::new);
      case "media" -> leaf(node, type, Media::new);
      case "caption" -> withInlines(node, type, Caption::new);
      case "expand" -> withBlocks(node, type, Expand::new);
      case "nestedExpand" -> withBlocks(node, type, NestedExpand::new);
      case "layoutSection" -> withBlocks(node, type, LayoutSection::new);
      case "layoutColumn" -> withBlocks(node, type, LayoutColumn::new);
      case "extension" -> leaf(node, type, Extension::new);
      case "bodiedExtension" -> withBlocks(node, type, BodiedExtension::new);
      case "multiBodiedExtension" -> withBlocks(node, type, MultiBodiedExtension::new);
      case "extensionFrame" -> withBlocks(node, type, ExtensionFrame::new);
      case "syncBlock" -> leaf(node, type, SyncBlock::new);
      case "bodiedSyncBlock" -> withBlocks(node, type, BodiedSyncBlock::new);
      case "blockCard" -> leaf(node, type, BlockCard::new);
      case "embedCard" -> leaf(node, type, EmbedCard::new);
      default -> new UnknownNodes.Block(type, rawAttributes(node), JsonWriter.write(node));
    };
  }

  AdfInline inline(Map<String, @Nullable Object> node) {
    var type = scalar(node, "type");
    return switch (type) {
      case "text" -> text(node);
      case "hardBreak" -> leaf(node, type, HardBreak::new);
      case "inlineCard" -> leaf(node, type, InlineCard::new);
      case "embedCard" -> leaf(node, type, EmbedCard::new);
      case "blockCard" -> leaf(node, type, BlockCard::new);
      case "mediaInline" -> leaf(node, type, MediaInline::new);
      case "date" -> leaf(node, type, Date::new);
      case "emoji" -> leaf(node, type, Emoji::new);
      case "mention" -> leaf(node, type, Mention::new);
      case "placeholder" -> leaf(node, type, Placeholder::new);
      case "status" -> leaf(node, type, Status::new);
      case "inlineExtension" -> leaf(node, type, InlineExtension::new);
      default -> new UnknownNodes.Inline(type, rawAttributes(node), JsonWriter.write(node));
    };
  }

  private Text text(Map<String, @Nullable Object> node) {
    checkKeys(node, "text", TEXT_KEYS);
    if (!(node.get("text") instanceof String)) {
      unpreserved("/text", "text", "text", "is not a string");
    }
    return new Text(scalar(node, "text"), attributes(node, "text"), marks(node, "text"));
  }

  AdfMark mark(Map<String, @Nullable Object> node) {
    var type = scalar(node, "type");
    return switch (type) {
      case "strong" -> markOf(node, type, Strong::new);
      case "em" -> markOf(node, type, Em::new);
      case "code" -> markOf(node, type, Code::new);
      case "strike" -> markOf(node, type, Strike::new);
      case "underline" -> markOf(node, type, Underline::new);
      case "subsup" -> markOf(node, type, SubSup::new);
      case "link" -> markOf(node, type, Link::new);
      case "textColor" -> markOf(node, type, TextColor::new);
      case "backgroundColor" -> markOf(node, type, BackgroundColor::new);
      case "alignment" -> markOf(node, type, Alignment::new);
      case "indentation" -> markOf(node, type, Indentation::new);
      case "fontSize" -> markOf(node, type, FontSize::new);
      case "border" -> markOf(node, type, Border::new);
      case "annotation" -> markOf(node, type, Annotation::new);
      case "breakout" -> markOf(node, type, Breakout::new);
      case "fragment" -> markOf(node, type, Fragment::new);
      case "dataConsumer" -> markOf(node, type, DataConsumer::new);
      default -> new UnknownNodes.Mark(type, rawAttributes(node), JsonWriter.write(node));
    };
  }

  private Attributes attrs(
      Map<String, @Nullable Object> node, String type, Set<String> allowedKeys) {
    checkKeys(node, type, allowedKeys);
    return attributes(node, type);
  }

  private void checkKeys(Map<String, @Nullable Object> node, String type, Set<String> allowed) {
    for (var property : node.entrySet()) {
      var key = property.getKey();
      var value = property.getValue();
      var keptOrEquivalent =
          allowed.contains(key)
              || value == null
              || (key.equals("attrs") && hasOnlyNulls(value))
              || (NODE_FIELDS.contains(key) && isAbsent(value));
      if (!keptOrEquivalent) {
        unpreserved("/" + Strings.pointerToken(key), type, key, "is not an expected key");
      }
    }
  }

  private Attributes attributes(Map<String, @Nullable Object> owner, String type) {
    var value = owner.get("attrs");
    if (isAbsent(value)) {
      return Attributes.empty();
    }
    if (!(value instanceof Map<?, ?> attrs)) {
      unpreserved("/attrs", type, "attrs", "is not an object");
      return Attributes.empty();
    }
    return new Attributes(withoutNulls(attrs));
  }

  @FunctionalInterface
  private interface ContainerFactory<C> {
    AdfBlock create(Attributes attrs, List<C> content, List<AdfMark> marks);
  }

  // Null and empty mean the same as absent.
  private static boolean isAbsent(@Nullable Object value) {
    return switch (value) {
      case Map<?, ?> members -> members.isEmpty();
      case List<?> elements -> elements.isEmpty();
      case null -> true;
      default -> false;
    };
  }

  // Attributes drops nulls: these write back with no attrs.
  private static boolean hasOnlyNulls(Object attrs) {
    return attrs instanceof Map<?, ?> members
        && members.values().stream().allMatch(Objects::isNull);
  }

  // Nulls drop out of objects and stay in arrays, preserving indices. Attributes
  // without any, which is most of them, are not copied.
  @SuppressWarnings("unchecked")
  private static Map<String, Object> withoutNulls(Map<?, ?> object) {
    return (Map<String, Object>) (hasMapNulls(object) ? copyWithoutNulls(object) : object);
  }

  private static boolean hasMapNulls(@Nullable Object value) {
    return switch (value) {
      case Map<?, ?> object -> {
        for (var member : object.values()) {
          if (member == null || hasMapNulls(member)) {
            yield true;
          }
        }
        yield false;
      }
      case List<?> array -> {
        for (var item : array) {
          if (hasMapNulls(item)) {
            yield true;
          }
        }
        yield false;
      }
      case null, default -> false;
    };
  }

  private static Map<String, Object> copyWithoutNulls(Map<?, ?> object) {
    var map = LinkedHashMap.<String, Object>newLinkedHashMap(object.size());
    for (var entry : object.entrySet()) {
      var value = copyWithoutNulls(entry.getValue());
      if (value != null) {
        map.put((String) entry.getKey(), value);
      }
    }
    return map;
  }

  private static @Nullable Object copyWithoutNulls(@Nullable Object value) {
    return switch (value) {
      case Map<?, ?> object -> copyWithoutNulls(object);
      case List<?> array -> {
        var items = new ArrayList<@Nullable Object>(array.size());
        for (var item : array) {
          items.add(copyWithoutNulls(item));
        }
        yield items;
      }
      case null, default -> value;
    };
  }

  // Nothing to report: `rawJson` keeps what `attrs` cannot hold.
  private static Attributes rawAttributes(Map<String, @Nullable Object> node) {
    return node.get("attrs") instanceof Map<?, ?> attrs
        ? new Attributes(withoutNulls(attrs))
        : Attributes.empty();
  }

  // "" for absent, null or a container.
  static String scalar(Map<String, @Nullable Object> node, String field) {
    return switch (node.get(field)) {
      case String text -> text;
      case Number number -> number.toString();
      case Boolean flag -> flag.toString();
      case null, default -> "";
    };
  }

  @SuppressWarnings("unchecked") // The reader gives objects no other keys.
  static Map<String, @Nullable Object> members(Map<?, ?> object) {
    return (Map<String, @Nullable Object>) object;
  }
}
