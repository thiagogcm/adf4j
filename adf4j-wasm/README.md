# adf4j-wasm

A GraalVM **Web Image** (WebAssembly) build of adf4j, callable directly from JavaScript/Node.

## Why a separate module

GraalVM's wasm backend has **no stdin and only an in-memory filesystem**, so the `adf4j-cli` stdin/file contract can't be driven from a JS host. This module instead exposes a `convert(json, config?)` function returning a result object via the `@JS` helper pattern (the supported stand-in while `@JS.Export` is unimplemented in GraalVM 25). See `src/main/java/.../WasmBridge.java`.

## Building

This module is **excluded from the default reactor** and only builds under the `-Pwasm` profile, which requires an **Oracle GraalVM JDK 25** (for the `svm-wasm` tool and the `org.graalvm.webimage.api` system module) and `wasm-as` from **Binaryen ≥ 119** on the `PATH`.

```bash
# JAVA_HOME must point at an Oracle GraalVM JDK 25
./mvnw -Pwasm -pl adf4j-wasm -am package -DskipTests
```

Outputs:

```bash
target/adf4j-wasm.js        # generated JS loader
target/adf4j-wasm.js.wasm   # the compiled module (~16 MB)
```

## Using it from JavaScript

The published package wraps this output in a loader with one entry point for Node.js, Bun, Deno, and the browser. Its [README](src/npm/README.md) covers the API, the configuration, bundlers, and self-hosted assets.

## Smoke test / example consumer

`src/test/js/` is a runnable Node consumer, used as the CI smoke test:

```bash
node adf4j-wasm/src/test/js/test.mjs              # assertions over the built wasm
node adf4j-wasm/src/test/js/run.mjs [doc.json]    # convert a file to Markdown
```

CI (`.github/workflows/build-and-test.yml`, job `build-wasm`) builds the module on every push to `main` and every pull request, runs `test.mjs` against `target/`, and checks the npm package and the Chrome extension built from it.
