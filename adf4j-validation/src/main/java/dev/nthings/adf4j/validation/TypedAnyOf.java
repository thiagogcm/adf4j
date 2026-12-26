package dev.nthings.adf4j.validation;

import static java.util.stream.Collectors.toCollection;

import com.networknt.schema.Error;
import com.networknt.schema.ExecutionContext;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaContext;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.keyword.BaseKeywordValidator;
import com.networknt.schema.keyword.Keyword;
import com.networknt.schema.keyword.KeywordValidator;
import com.networknt.schema.path.NodePath;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/// An `anyOf` that reports why the intended branch failed, instead of why every branch did.
///
/// The ADF schema lists each node and mark that a place allows as one branch, told apart by the
/// `enum` of its `type`. A standard `anyOf` reports the errors of all of them, so one missing
/// property gives dozens. This one agrees with it on what is valid, and differs in the errors:
///
/// - No branch allows the `type`: one error, at the `type`.
/// - Every branch requires a `type` and the object has none: one error, at the object.
/// - Otherwise: the errors of the branch with that `type` that comes closest to a match. Several
///   branches can share a type, such as a paragraph with and without alignment. Tied ones all
///   report.
///
/// Only the branches that allow the `type` run. Running the others too would double the work at
/// each level of nesting.
final class TypedAnyOf implements Keyword {

  // The fewest errors, then the deepest ones: a branch that rejects a value inside a mark got
  // further than one that rejects all marks.
  private static final Comparator<List<Error>> CLOSEST_FIRST =
      Comparator.<List<Error>>comparingInt(List::size)
          .thenComparingInt(errors -> -errors.stream().mapToInt(TypedAnyOf::depth).sum());

  private final JsonNode root;

  /// `root` is the schema document that every `$ref` points into.
  TypedAnyOf(JsonNode root) {
    this.root = root;
  }

  @Override
  public String getValue() {
    return "anyOf";
  }

  @Override
  public KeywordValidator newValidator(
      SchemaLocation location, JsonNode branches, Schema parent, SchemaContext context) {
    return new Validator(location, branches, parent, context);
  }

  // Half a level is one unit. Rejecting a `type` rejects the node that has it, so it ranks half a
  // level above any error in that node.
  private static int depth(Error error) {
    var location = error.getInstanceLocation();
    var length = location.getNameCount();
    var rejectsType =
        error.getKeyword().equals("enum")
            && length > 0
            && "type".equals(location.getElement(length - 1));
    return rejectsType ? 2 * (length - 1) - 1 : 2 * length;
  }

  /// The `type` values that `schema` allows, or `null` when an object may match it without one.
  private @Nullable Set<String> types(JsonNode schema) {
    if (schema.has("$ref")) {
      return types(root.at(schema.get("$ref").asString().substring(1)));
    }
    var values = schema.at("/properties/type/enum");
    if (values.isArray() && requiresType(schema)) {
      return values.valueStream().map(JsonNode::asString).collect(toCollection(TreeSet::new));
    }
    if (schema.has("allOf")) {
      return schema
          .get("allOf")
          .valueStream()
          .map(this::types)
          .filter(Objects::nonNull)
          .findFirst()
          .orElse(null);
    }
    if (schema.has("anyOf")) {
      var union = new TreeSet<String>();
      for (var branch : schema.get("anyOf")) {
        var types = types(branch);
        if (types == null) {
          return null;
        }
        union.addAll(types);
      }
      return union;
    }
    return null;
  }

  /// The mark `type` values that `schema` allows in `properties.marks`, an empty set when
  /// `maxItems: 0` forbids marks, or `null` when `marks` is unconstrained. Used only to prioritize
  /// likely-matching branches first without changing validation semantics or error ordering.
  private @Nullable Set<String> allowedMarks(JsonNode schema) {
    if (schema.has("$ref")) {
      return allowedMarks(root.at(schema.get("$ref").asString().substring(1)));
    }
    var marks = schema.at("/properties/marks");
    if (marks.isObject()) {
      if (marks.has("maxItems") && marks.get("maxItems").asInt() == 0) {
        return Set.of();
      }
      var items = marks.get("items");
      if (items != null) {
        var markTypes = types(items);
        if (markTypes != null) {
          return Set.copyOf(markTypes);
        }
      }
    }
    if (schema.has("allOf")) {
      @Nullable Set<String> combined = null;
      for (var part : schema.get("allOf")) {
        var partMarks = allowedMarks(part);
        if (partMarks != null) {
          if (combined == null) {
            combined = new HashSet<>(partMarks);
          } else {
            combined.retainAll(partMarks);
          }
        }
      }
      return combined == null ? null : Set.copyOf(combined);
    }
    return null;
  }

  private static boolean requiresType(JsonNode schema) {
    return schema.path("required").valueStream().anyMatch(name -> "type".equals(name.asString()));
  }

  private record Branch(int index, Schema schema, @Nullable Set<String> allowedMarks) {

    boolean marksCompatible(@Nullable JsonNode marks) {
      if (allowedMarks == null || marks == null) {
        return true;
      }
      if (!marks.isArray()) {
        return false;
      }
      for (var mark : marks) {
        var markType = mark.get("type");
        if (markType == null
            || !markType.isString()
            || !allowedMarks.contains(markType.asString())) {
          return false;
        }
      }
      return true;
    }
  }

  private final class Validator extends BaseKeywordValidator {

    private final List<Branch> branches;
    private final Map<String, List<Branch>> byType;
    private final List<Branch> untyped;
    private final @Nullable String allowedTypesList;

    Validator(SchemaLocation location, JsonNode schemas, Schema parent, SchemaContext context) {
      super(TypedAnyOf.this, schemas, location, parent, context);
      var all = new ArrayList<Branch>(schemas.size());
      var untypedList = new ArrayList<Branch>();
      var byTypeLists = new HashMap<String, List<Branch>>();
      var allowed = new TreeSet<String>();
      for (var i = 0; i < schemas.size(); i++) {
        var branchSchema = schemas.get(i);
        var schema = context.newSchema(location.append(i), branchSchema, parent);
        var types = types(branchSchema);
        var branch = new Branch(i, schema, allowedMarks(branchSchema));
        all.add(branch);
        if (types == null) {
          untypedList.add(branch);
        } else {
          allowed.addAll(types);
          for (var type : types) {
            byTypeLists.computeIfAbsent(type, _ -> new ArrayList<>()).add(branch);
          }
        }
      }
      if (!untypedList.isEmpty()) {
        for (var list : byTypeLists.values()) {
          list.addAll(untypedList);
          list.sort(Comparator.comparingInt(Branch::index));
        }
      }
      this.branches = List.copyOf(all);
      this.untyped = List.copyOf(untypedList);
      byTypeLists.replaceAll((_, list) -> List.copyOf(list));
      this.byType = Map.copyOf(byTypeLists);
      this.allowedTypesList = untypedList.isEmpty() ? String.join(", ", allowed) : null;
    }

    @Override
    public void validate(
        ExecutionContext execution, JsonNode node, JsonNode rootNode, NodePath location) {
      var type = node.path("type");
      List<Branch> candidates;
      if (!node.isObject()) {
        candidates = branches;
      } else if (type.isString()) {
        candidates = byType.getOrDefault(type.asString(), untyped);
      } else {
        candidates = untyped;
      }
      if (candidates.isEmpty()) {
        execution.addError(
            type.isMissingNode()
                ? missingType(execution, node, location)
                : unexpectedType(execution, type, location.append("type")));
        return;
      }

      // Try branches compatible with the node's marks first so valid nodes (e.g. `code` text,
      // indented paragraphs, breakout expands) avoid re-validating the subtree on wrong branches.
      var marks = node.isObject() ? node.get("marks") : null;
      var size = candidates.size();
      @SuppressWarnings("unchecked")
      List<Error>[] failures = new List[size];
      for (var compatible : new boolean[] {true, false}) {
        for (var i = 0; i < size; i++) {
          var branch = candidates.get(i);
          if (branch.marksCompatible(marks) != compatible) {
            continue;
          }
          var errors = errors(branch, execution, node, rootNode, location);
          if (errors.isEmpty()) {
            return;
          }
          failures[i] = errors;
        }
      }

      var closest = Collections.min(Arrays.asList(failures), CLOSEST_FIRST);
      for (var errors : failures) {
        if (CLOSEST_FIRST.compare(errors, closest) == 0) {
          errors.forEach(execution::addError);
        }
      }
    }

    private List<Error> errors(
        Branch branch,
        ExecutionContext execution,
        JsonNode node,
        JsonNode rootNode,
        NodePath location) {
      var outer = execution.getErrors();
      var errors = new ArrayList<Error>();
      execution.setErrors(errors);
      execution.evaluationPathAddLast(branch.index());
      try {
        branch.schema().validate(execution, node, rootNode, location);
      } finally {
        execution.evaluationPathRemoveLast();
        execution.setErrors(outer);
      }
      return errors;
    }

    private Error missingType(ExecutionContext execution, JsonNode node, NodePath location) {
      return error()
          .keyword("required")
          .instanceNode(node)
          .instanceLocation(location)
          .evaluationPath(execution.getEvaluationPath())
          .messageSupplier(() -> "required property 'type' not found")
          .build();
    }

    private Error unexpectedType(ExecutionContext execution, JsonNode type, NodePath location) {
      var allowed = Objects.requireNonNull(allowedTypesList);
      return error()
          .keyword("enum")
          .instanceNode(type)
          .instanceLocation(location)
          .evaluationPath(execution.getEvaluationPath())
          .messageSupplier(() -> "%s is not allowed here. Allowed: %s.".formatted(type, allowed))
          .build();
    }
  }
}
