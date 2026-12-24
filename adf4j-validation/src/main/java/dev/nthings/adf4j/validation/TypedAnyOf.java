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
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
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

  private static boolean requiresType(JsonNode schema) {
    return schema.path("required").valueStream().anyMatch(name -> "type".equals(name.asString()));
  }

  private record Branch(int index, Schema schema, @Nullable Set<String> types) {

    boolean allows(JsonNode type) {
      return types == null || (type.isString() && types.contains(type.asString()));
    }
  }

  private final class Validator extends BaseKeywordValidator {

    private final List<Branch> branches = new ArrayList<>();

    Validator(SchemaLocation location, JsonNode schemas, Schema parent, SchemaContext context) {
      super(TypedAnyOf.this, schemas, location, parent, context);
      for (var i = 0; i < schemas.size(); i++) {
        var schema = context.newSchema(location.append(i), schemas.get(i), parent);
        branches.add(new Branch(i, schema, types(schemas.get(i))));
      }
    }

    @Override
    public void validate(
        ExecutionContext execution, JsonNode node, JsonNode rootNode, NodePath location) {
      var type = node.path("type");
      var candidates =
          node.isObject()
              ? branches.stream().filter(branch -> branch.allows(type)).toList()
              : branches;
      if (candidates.isEmpty()) {
        execution.addError(
            type.isMissingNode()
                ? missingType(execution, node, location)
                : unexpectedType(execution, type, location.append("type")));
        return;
      }

      var failures = new ArrayList<List<Error>>();
      for (var branch : candidates) {
        var errors = errors(branch, execution, node, rootNode, location);
        if (errors.isEmpty()) {
          return;
        }
        failures.add(errors);
      }
      var closest = Collections.min(failures, CLOSEST_FIRST);
      failures.stream()
          .filter(errors -> CLOSEST_FIRST.compare(errors, closest) == 0)
          .flatMap(List::stream)
          .forEach(execution::addError);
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
      var allowed = new TreeSet<String>();
      for (var branch : branches) {
        allowed.addAll(Objects.requireNonNull(branch.types()));
      }
      return error()
          .keyword("enum")
          .instanceNode(type)
          .instanceLocation(location)
          .evaluationPath(execution.getEvaluationPath())
          .messageSupplier(
              () ->
                  "%s is not allowed here. Allowed: %s."
                      .formatted(type, String.join(", ", allowed)))
          .build();
    }
  }
}
