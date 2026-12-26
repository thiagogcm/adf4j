package dev.nthings.adf4j.wasm;

import static java.util.Objects.requireNonNull;

import dev.nthings.adf4j.AdfAnalysis;
import dev.nthings.adf4j.internal.json.JsonWriter;
import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.ConversionOptions;
import dev.nthings.adf4j.markdown.MarkdownResult;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.result.AdfException;
import dev.nthings.adf4j.result.AnalysisResult;
import dev.nthings.adf4j.result.ResultJson;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Properties;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import org.graalvm.webimage.api.JS;
import org.graalvm.webimage.api.JSObject;
import org.graalvm.webimage.api.JSString;
import org.jspecify.annotations.Nullable;

/// Installs convert, convertBody, analyze, createConverter and version on globalThis.adf4j, where
/// the loader finds them. Invalid configuration yields the same result shape as the library and
/// CLI.
public final class WasmBridge {

  private static final Prepared DEFAULT_PREPARED =
      new Prepared(AdfToMarkdown.create(), DocumentContext.empty(), null);

  private static @Nullable String cachedConfigJson;
  private static @Nullable Prepared cachedPrepared;

  private record Prepared(
      @Nullable AdfToMarkdown converter,
      DocumentContext context,
      @Nullable AdfException configError) {}

  public static void main(String[] args) throws IOException {
    var version = version();
    installApi(
        (json, config) -> runConvert(json, config, ResultJson::write),
        (json, config) -> runConvert(json, config, WasmBridge::writeBody),
        WasmBridge::runAnalyze,
        WasmBridge::createConverter,
        () -> JSString.of(version));
  }

  private static JSString runConvert(
      JSString json, JSString config, Function<MarkdownResult, String> writer) {
    var result = convert(JsText.toJava(json), prepareCached(JsText.toJava(config)), "");
    return JsText.toJavaScript(writer.apply(result));
  }

  private static JSString runAnalyze(JSString json, JSString config) {
    var prepared = prepareCached(JsText.toJava(config));
    if (prepared.configError() != null) {
      return JsText.toJavaScript(ResultJson.write(AnalysisResult.failed(prepared.configError())));
    }
    return JsText.toJavaScript(
        ResultJson.write(AdfAnalysis.analyze(JsText.toJava(json), prepared.context())));
  }

  private static JSObject createConverter(JSString config) {
    var prepared = prepare(JsText.toJava(config));
    return makeConverter(
        converterFn(prepared, ResultJson::write), converterFn(prepared, WasmBridge::writeBody));
  }

  private static BiFunction<JSString, JSString, JSString> converterFn(
      Prepared prepared, Function<MarkdownResult, String> writer) {
    return (json, context) ->
        JsText.toJavaScript(
            writer.apply(convert(JsText.toJava(json), prepared, JsText.toJava(context))));
  }

  // A blank `contextJson` means the context of the configuration.
  private static MarkdownResult convert(String json, Prepared prepared, String contextJson) {
    if (prepared.configError() != null) {
      return MarkdownResult.failed(prepared.configError());
    }
    var context = prepared.context();
    if (!contextJson.isBlank()) {
      try {
        context = ConversionOptions.fromJson("{\"context\":" + contextJson + "}").context();
      } catch (AdfException invalid) {
        return MarkdownResult.failed(invalid);
      }
    }
    return requireNonNull(prepared.converter()).convert(json, context);
  }

  private static Prepared prepareCached(String config) {
    if (config.equals(cachedConfigJson) && cachedPrepared != null) {
      return cachedPrepared;
    }
    var prepared = prepare(config);
    cachedConfigJson = config;
    cachedPrepared = prepared;
    return prepared;
  }

  private static Prepared prepare(String config) {
    if (config.isBlank()) {
      return DEFAULT_PREPARED;
    }
    try {
      var options = ConversionOptions.fromJson(config);
      return new Prepared(options.toBuilder().build(), options.context(), null);
    } catch (AdfException invalid) {
      return new Prepared(null, DocumentContext.empty(), invalid);
    }
  }

  // Minimal `{ok, body, error?}` payload for callers (such as the Chrome extension) that do not
  // consume metadata, diagnostics, or unresolved lists.
  private static String writeBody(MarkdownResult result) {
    var output = new LinkedHashMap<String, @Nullable Object>();
    output.put("ok", result.isSuccess());
    output.put("body", result.body());
    if (!result.isSuccess()) {
      output.put("error", result.errorMessage());
    }
    return JsonWriter.write(output);
  }

  private static String version() throws IOException {
    try (var stream = WasmBridge.class.getResourceAsStream("adf4j-wasm.properties")) {
      var properties = new Properties();
      properties.load(requireNonNull(stream));
      return requireNonNull(properties.getProperty("version"));
    }
  }

  @JS(
      args = {"convertFn", "convertBodyFn"},
      value =
          """
      const text = (value) =>
        value == null ? '' : typeof value === 'string' ? value : String(JSON.stringify(value));
      return {
        convert: (adf, context) => JSON.parse(convertFn(text(adf), text(context))),
        convertBody: (adf, context) => JSON.parse(convertBodyFn(text(adf), text(context)))
      };
      """)
  private static native JSObject makeConverter(
      BiFunction<JSString, JSString, JSString> convertFn,
      BiFunction<JSString, JSString, JSString> convertBodyFn);

  @JS(
      args = {"convertFn", "convertBodyFn", "analyzeFn", "createConverterFn", "versionFn"},
      value =
          """
      const text = (value) =>
        value == null ? '' : typeof value === 'string' ? value : String(JSON.stringify(value));
      globalThis.adf4j = {
        convert: (adf, config) => JSON.parse(convertFn(text(adf), text(config))),
        convertBody: (adf, config) => JSON.parse(convertBodyFn(text(adf), text(config))),
        analyze: (adf, config) => JSON.parse(analyzeFn(text(adf), text(config))),
        createConverter: (config) => createConverterFn(text(config)),
        version: () => versionFn()
      };
      """)
  private static native void installApi(
      BiFunction<JSString, JSString, JSString> convertFn,
      BiFunction<JSString, JSString, JSString> convertBodyFn,
      BiFunction<JSString, JSString, JSString> analyzeFn,
      Function<JSString, JSObject> createConverterFn,
      Supplier<JSString> versionFn);

  private WasmBridge() {}
}
