package dev.nthings.adf4j.wasm;

import dev.nthings.adf4j.AdfAnalysis;
import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.internal.Results;
import dev.nthings.adf4j.markdown.ConversionOptions;
import dev.nthings.adf4j.markdown.internal.MarkdownOutput;
import dev.nthings.adf4j.result.AdfException;
import java.io.IOException;
import java.util.Properties;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import org.graalvm.webimage.api.JS;
import org.graalvm.webimage.api.JSString;

/// Installs convert, analyze and version on globalThis.adf4j, then signals readiness.
/// Invalid configuration yields the same result shape as the library and CLI.
public final class WasmBridge {

  private static final String UNKNOWN_VERSION = "unknown";
  private static final String VERSION_RESOURCE = "/dev/nthings/adf4j/wasm/adf4j-wasm.properties";
  private static final String VERSION_KEY = "version";
  private static final String VERSION = loadVersion();

  public static void main(String[] args) {
    installApi(
        (json, config) -> JSString.of(run(json.asString(), config.asString(), false)),
        (json, config) -> JSString.of(run(json.asString(), config.asString(), true)),
        () -> JSString.of(VERSION));
  }

  private static String run(String json, String config, boolean analyze) {
    ConversionOptions options;
    try {
      options = ConversionOptions.fromJson(config);
    } catch (AdfException invalid) {
      var diagnostics = invalid.diagnostics();
      return AdfJson.writeResult(
          analyze ? Results.Analyzed.failed(diagnostics) : MarkdownOutput.failed(diagnostics));
    }
    var context = options.context();
    return AdfJson.writeResult(
        analyze
            ? AdfAnalysis.analyze(json, context)
            : options.toBuilder().build().convert(json, context));
  }

  private static String loadVersion() {
    var stream = WasmBridge.class.getResourceAsStream(VERSION_RESOURCE);
    if (stream == null) {
      return UNKNOWN_VERSION;
    }
    try (stream) {
      var properties = new Properties();
      properties.load(stream);
      return properties.getProperty(VERSION_KEY, UNKNOWN_VERSION);
    } catch (IOException failure) {
      return UNKNOWN_VERSION;
    }
  }

  @JS(
      args = {"convertFn", "analyzeFn", "versionFn"},
      value =
          """
      const str = (value) => typeof value === 'string' ? value : value.asString();
      const ctx = (value) =>
        value == null ? '' : typeof value === 'string' ? value : String(JSON.stringify(value));
      const api = (globalThis.adf4j ??= {});
      Object.assign(api, {
        convert: (json, config) => JSON.parse(str(convertFn(String(json ?? ''), ctx(config)))),
        analyze: (json, config) => JSON.parse(str(analyzeFn(String(json ?? ''), ctx(config)))),
        version: () => str(versionFn()),
        ready: true
      });
      if (typeof globalThis.__adf4jOnReady === 'function') {
        globalThis.__adf4jOnReady();
      }
      """)
  private static native void installApi(
      BiFunction<JSString, JSString, JSString> convertFn,
      BiFunction<JSString, JSString, JSString> analyzeFn,
      Supplier<JSString> versionFn);

  private WasmBridge() {}
}
