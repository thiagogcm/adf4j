package dev.nthings.adf4j;

import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.internal.parser.AdfParsingService;
import dev.nthings.adf4j.internal.writer.AdfJsonWriter;
import dev.nthings.adf4j.result.ParseResult;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// Reads and writes ADF JSON. `ResultJson` writes the results of an operation. Thread-safe.
///
/// A parsed document writes back to the same JSON. Write ignores key order, null-valued keys,
/// empty `attrs`, `content`, or `marks`, and number formatting. JSON that the AST cannot hold,
/// such as a non-object element in `content`, is an `UNPRESERVED_JSON` warning from
/// {@link #parse(String)} and is dropped on write.
///
/// Duplicate keys keep the last value, with no diagnostic.
public final class AdfJson {

  private AdfJson() {}

  /// Parses ADF JSON with diagnostics. Bad input never throws. Blank or invalid JSON yields no
  /// document.
  public static ParseResult parse(@Nullable String adfJson) {
    return AdfParsingService.parse(adfJson);
  }

  /// Writes ADF JSON on one line.
  public static String write(AdfDocument document) {
    return write(document, false);
  }

  /// Writes ADF JSON. `pretty` indents by two spaces and uses `\n` on every platform.
  public static String write(AdfDocument document, boolean pretty) {
    return AdfJsonWriter.write(Objects.requireNonNull(document, "document"), pretty);
  }
}
