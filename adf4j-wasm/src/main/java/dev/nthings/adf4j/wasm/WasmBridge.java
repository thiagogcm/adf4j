package dev.nthings.adf4j.wasm;

import static java.util.Objects.requireNonNull;

import dev.nthings.adf4j.AdfAnalysis;
import dev.nthings.adf4j.markdown.ConversionOptions;
import dev.nthings.adf4j.markdown.MarkdownResult;
import dev.nthings.adf4j.result.AdfException;
import dev.nthings.adf4j.result.AnalysisResult;
import dev.nthings.adf4j.result.ResultJson;
import java.io.IOException;
import java.util.Properties;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import org.graalvm.webimage.api.JS;
import org.graalvm.webimage.api.JSString;

/// Installs convert, analyze and version on globalThis.adf4j, where the loader finds them.
/// Invalid configuration yields the same result shape as the library and CLI.
public final class WasmBridge {

  public static void main(String[] args) throws IOException {
    var version = version();
    installApi(
        (json, config) -> run(json, config, false),
        (json, config) -> run(json, config, true),
        () -> JSString.of(version));
  }

  private static JSString run(JSString json, JSString config, boolean analyze) {
    return JsText.toJavaScript(run(JsText.toJava(json), JsText.toJava(config), analyze));
  }

  private static String run(String json, String config, boolean analyze) {
    ConversionOptions options;
    try {
      options = ConversionOptions.fromJson(config);
    } catch (AdfException invalid) {
      return ResultJson.write(
          analyze ? AnalysisResult.failed(invalid) : MarkdownResult.failed(invalid));
    }
    var context = options.context();
    return ResultJson.write(
        analyze
            ? AdfAnalysis.analyze(json, context)
            : options.toBuilder().build().convert(json, context));
  }

  private static String version() throws IOException {
    try (var stream = WasmBridge.class.getResourceAsStream("adf4j-wasm.properties")) {
      var properties = new Properties();
      properties.load(requireNonNull(stream));
      return requireNonNull(properties.getProperty("version"));
    }
  }

  @JS(
      args = {"convertFn", "analyzeFn", "versionFn"},
      value =
          """
      const text = (value) =>
        value == null ? '' : typeof value === 'string' ? value : String(JSON.stringify(value));
      globalThis.adf4j = {
        convert: (adf, config) => JSON.parse(convertFn(text(adf), text(config))),
        analyze: (adf, config) => JSON.parse(analyzeFn(text(adf), text(config))),
        version: () => versionFn()
      };
      """)
  private static native void installApi(
      BiFunction<JSString, JSString, JSString> convertFn,
      BiFunction<JSString, JSString, JSString> analyzeFn,
      Supplier<JSString> versionFn);

  private WasmBridge() {}
}
