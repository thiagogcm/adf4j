// Loads the GraalVM Web Image. Evaluating the image script defines globalThis.AdfVM, and running
// that installs globalThis.adf4j.

// Kept as literal new URL(...) so bundlers can emit and rewrite them.
const bundledImage = new URL('./adf4j-wasm.js', import.meta.url);
const bundledWasm = new URL('./adf4j-wasm.js.wasm', import.meta.url);

let loading;

/** @type {typeof import('./adf4j-wasm.d.ts').loadAdf4j} */
export function loadAdf4j(options = {}) {
  loading ??= load(options).catch((error) => {
    loading = undefined;
    throw error;
  });
  return loading;
}

async function load({ imageUrl, wasmUrl }) {
  // Another copy of this module may have loaded it already.
  if (isLoaded()) {
    return globalThis.adf4j;
  }
  // A service worker cannot load scripts later, so it imports the image itself.
  if (!globalThis.AdfVM) {
    await loadImage(String(imageUrl ?? bundledImage));
  }
  const config = new globalThis.AdfVM.Config();
  // Without a path, the image looks for the module beside itself.
  config.wasm_path = wasmPath(wasmUrl ?? (imageUrl ? undefined : bundledWasm));
  await globalThis.AdfVM.run([], config);
  if (!isLoaded()) {
    throw new Error('the adf4j wasm image did not start');
  }
  return globalThis.adf4j;
}

// In a page, globalThis.adf4j can also be the element with that id.
function isLoaded() {
  return typeof globalThis.adf4j?.convert === 'function';
}

// Node reads the module with fs, which takes a file: URL as an object but not as a string.
function wasmPath(location) {
  return String(location ?? '').startsWith('file:') ? new URL(location) : location;
}

function loadImage(url) {
  if (typeof document === 'undefined') {
    return import(url);
  }
  return new Promise((resolve, reject) => {
    const script = document.createElement('script');
    script.src = url;
    script.onload = resolve;
    script.onerror = () => {
      script.remove();
      reject(new Error(`could not load browser script ${script.src}`));
    };
    document.head.append(script);
  });
}
