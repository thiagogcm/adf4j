import assert from 'node:assert/strict';
import { existsSync, readFileSync } from 'node:fs';
import test from 'node:test';

const project = new URL('../', import.meta.url);
const manifest = JSON.parse(readFileSync(new URL('manifest.json', project), 'utf8'));

// Widening any of these needs a new review of the store listing and the privacy policy.
test('the extension asks for nothing beyond Confluence Cloud and the clipboard', () => {
  const pages = ['https://*.atlassian.net/wiki/*'];
  assert.deepEqual(manifest.permissions, ['clipboardWrite']);
  assert.deepEqual(manifest.host_permissions, pages);
  assert.deepEqual(manifest.content_scripts.map(({ matches }) => matches), [pages]);
  assert.deepEqual(
    Object.keys(manifest).filter((key) => /^optional_|^externally_|^web_accessible_/.test(key)),
    [],
  );
});

test('the extension runs only packaged scripts', () => {
  assert.deepEqual(manifest.content_security_policy, {
    extension_pages: "script-src 'self' 'wasm-unsafe-eval'; object-src 'self';",
  });
});

test('the manifest names files that exist', () => {
  const [{ js, css }] = manifest.content_scripts;
  for (const file of [manifest.background.service_worker, ...js, ...css]) {
    assert.ok(existsSync(new URL(`src/${file}`, project)), file);
  }
});

test('the store accepts the description', () => {
  assert.ok(manifest.description.length <= 132);
});

test('each icon is a PNG of its size', () => {
  for (const [size, file] of Object.entries(manifest.icons)) {
    const png = readFileSync(new URL(`assets/${file}`, project));
    assert.equal(png.toString('latin1', 1, 4), 'PNG', file);
    assert.deepEqual([png.readUInt32BE(16), png.readUInt32BE(20)], [+size, +size], file);
  }
});
