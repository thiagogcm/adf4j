// A service worker cannot load scripts later, so the image is imported here for the loader to start.
import './adf4j-wasm.js';
import { loadAdf4j } from './adf4j-wasm.mjs';
import { createListener } from './messaging.js';

// Start at once. A failure is reported when a page asks for a conversion, which loads again.
loadAdf4j().catch(() => {});

chrome.runtime.onMessage.addListener(
  createListener(async (json, config) => (await loadAdf4j()).convertBody(json, config)),
);
