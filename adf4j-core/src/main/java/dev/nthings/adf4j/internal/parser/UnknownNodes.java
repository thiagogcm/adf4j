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
    var block = PARSER.element(rawJson, AdfAstParser::block);
    return unknown(block, block.type(), UnknownBlock.class, "block");
  }

  public static UnknownInline inline(String rawJson) {
    var inline = PARSER.element(rawJson, AdfAstParser::inline);
    return unknown(inline, inline.type(), UnknownInline.class, "inline");
  }

  public static UnknownMark mark(String rawJson) {
    var mark = PARSER.element(rawJson, AdfAstParser::mark);
    return unknown(mark, mark.type(), UnknownMark.class, "mark");
  }

  // The parser decides what is unknown, so a node built here equals the one it reads back.
  private static <T extends AdfUnknown> T unknown(
      Object parsed, String type, Class<T> unknown, String kind) {
    if (!unknown.isInstance(parsed)) {
      throw new IllegalArgumentException("The type is a known " + kind + ": " + type);
    }
    if (type.isBlank()) {
      throw new IllegalArgumentException("An unknown " + kind + " needs a type");
    }
    return unknown.cast(parsed);
  }
}
