package dev.nthings.adf4j.internal.parser;

import dev.nthings.adf4j.ast.AdfUnknown;
import dev.nthings.adf4j.ast.Attributes;
import dev.nthings.adf4j.ast.UnknownBlock;
import dev.nthings.adf4j.ast.UnknownInline;
import dev.nthings.adf4j.ast.UnknownMark;

/// The only implementations of {@link AdfUnknown}, and the readers behind their public factories.
public final class UnknownNodes {

  private static final AdfParsingService PARSER = AdfParsingService.createDefault();

  private UnknownNodes() {}

  public record Block(String type, Attributes attrs, String rawJson) implements UnknownBlock {}

  public record Inline(String type, Attributes attrs, String rawJson) implements UnknownInline {}

  public record Mark(String type, Attributes attrs, String rawJson) implements UnknownMark {}

  public static UnknownBlock block(String rawJson) {
    return unknown(PARSER.element(rawJson, AdfAstParser::block), UnknownBlock.class, "block");
  }

  public static UnknownInline inline(String rawJson) {
    return unknown(PARSER.element(rawJson, AdfAstParser::inline), UnknownInline.class, "inline");
  }

  public static UnknownMark mark(String rawJson) {
    return unknown(PARSER.element(rawJson, AdfAstParser::mark), UnknownMark.class, "mark");
  }

  // The parser decides what is unknown, so a node built here equals the one it reads back.
  private static <T extends AdfUnknown> T unknown(Object parsed, Class<T> type, String kind) {
    if (!type.isInstance(parsed)) {
      throw new IllegalArgumentException(
          "The type is a known " + kind + ": " + parsed.getClass().getSimpleName());
    }
    var unknown = type.cast(parsed);
    if (unknown.type().isBlank()) {
      throw new IllegalArgumentException("An unknown " + kind + " needs a type");
    }
    return unknown;
  }
}
