# adf4j-wasm

A GraalVM **Web Image** (WebAssembly) build of adf4j, callable directly from JavaScript/Node.

## Why a separate module

GraalVM's wasm backend has **no stdin and only an in-memory filesystem**, so the `adf4j-cli` stdin/file contract can't be driven from a JS host. This module instead exposes functions such as `convert(json, config?)`, which return a result object, via the `@JS` helper pattern (the supported stand-in while `@JS.Export` is unimplemented in GraalVM 25). See `src/main/java/.../WasmBridge.java`.

## Building

This module is **excluded from the default reactor** and only builds under the `-Pwasm` profile, which requires the **latest Oracle GraalVM 25** innovation release (for the `svm-wasm` tool and the `org.graalvm.webimage.api` system module) and `wasm-as` from **Binaryen ≥ 119** on the `PATH`. CI uses the same release. An image built with a 25.0 update compiles, but every conversion in it fails.

```bash
# JAVA_HOME must point at the latest Oracle GraalVM 25, such as 25.6
./mvnw -Pwasm -pl adf4j-wasm -am package -DskipTests
```

Outputs:

```bash
target/adf4j-wasm.js        # generated JS runtime
target/adf4j-wasm.js.wasm   # the compiled module (~9 MB)
```

## Using it from JavaScript

The published package wraps this output in a loader with one entry point for Node.js, Bun, Deno, and the browser. Its [README](src/npm/README.md) covers the API, the configuration, bundlers, and self-hosted assets.

The image is built with `-H:-AutoRunVM`. Evaluating `adf4j-wasm.js` only defines `globalThis.AdfVM`, and the loader runs it with the URL of the `.wasm`. That is why it can report a failed load, and why the Chrome extension can use the same loader in a service worker, which has to import the script itself.

## Smoke test

`src/test/js/test.mjs` loads the assembled npm package by its name and checks its exports, its version, and its conversions:

```bash
just wasm          # build the image
just wasm-smoke    # assemble dist/npm/adf4j-wasm and test it
```

CI (`.github/workflows/build-and-test.yml`, job `build-wasm`) runs both on every push to `main` and every pull request, and then builds the Chrome extension from the package.
