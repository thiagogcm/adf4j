// Tests the npm package that `just wasm-npm` assembles in dist/npm/adf4j-wasm.

import assert from 'node:assert/strict';
import { existsSync } from 'node:fs';
import { createRequire } from 'node:module';
import test from 'node:test';

const packageRoot = new URL('../../../../dist/npm/adf4j-wasm/', import.meta.url);
const require = createRequire(new URL('package.json', packageRoot));
const pkg = require('./package.json');
// By name, the way a consumer finds it.
const { loadAdf4j } = require(pkg.name);

await test('a failed load rejects with its cause, and can be retried', async () => {
  const wasmUrl = new URL('missing.wasm', packageRoot);
  await assert.rejects(loadAdf4j({ wasmUrl }), /ENOENT.*missing\.wasm/);
});

// A browser exposes a page element with this id as a property of the window.
globalThis.adf4j = { id: 'adf4j' };
const adf4j = await loadAdf4j();

test('a page element with the id "adf4j" is not the module', () => {
  assert.equal(typeof adf4j.convert, 'function');
});

test('later calls reuse the module', async () => {
  assert.equal(await loadAdf4j(), adf4j);
});

test('the module has the version of the package', () => {
  assert.equal(adf4j.version(), pkg.version);
});

test('each export and each declared file is in the package', () => {
  for (const subpath of Object.keys(pkg.exports)) {
    require.resolve(pkg.name + subpath.slice(1));
  }
  for (const file of pkg.files) {
    assert.ok(existsSync(new URL(file, packageRoot)), file);
  }
});

test('the Vite plugin keeps the package out of pre-bundling', () => {
  const plugin = require(`${pkg.name}/vite`).default();
  assert.deepEqual(plugin.config().optimizeDeps.exclude, [pkg.name]);
});

const doc = (content) => JSON.stringify({ version: 1, type: 'doc', content });
const para = (text) => ({ type: 'paragraph', content: [{ type: 'text', text }] });

// Body of a conversion that must succeed; fails the check otherwise.
function markdown(adf, context) {
  const result = adf4j.convert(adf, context === undefined ? undefined : { context });
  assert.equal(result.ok, true, JSON.stringify(result));
  return result.body;
}

function assertFails(result, error) {
  assert.equal(result.ok, false);
  assert.match(result.error, error);
  assert.equal(result.body, '');
}

const mediaDoc = (id) => doc([
  { type: 'paragraph', content: [{ type: 'mediaInline', attrs: { id, collection: 'contentId-1' } }] },
]);

test('analysis plans attachment fetches without rendering', () => {
  const result = adf4j.analyze(mediaDoc('file-1'));
  assert.equal(result.ok, true);
  assert.deepEqual(result.metadata.referencedFileIds, ['file-1']);
});

test('heading renders as ATX', () => {
  const md = markdown(doc([
    { type: 'heading', attrs: { level: 2 }, content: [{ type: 'text', text: 'Title' }] },
  ]));
  assert.equal(md.trim(), '## Title');
});

test('strong + paragraph', () => {
  const md = markdown(doc([
    {
      type: 'paragraph', content: [
        { type: 'text', text: 'hello ' },
        { type: 'text', text: 'world', marks: [{ type: 'strong' }] },
      ]
    },
  ]));
  assert.equal(md.trim(), 'hello **world**');
});

test('bullet list', () => {
  const md = markdown(doc([
    {
      type: 'bulletList', content: [
        { type: 'listItem', content: [para('one')] },
        { type: 'listItem', content: [para('two')] },
      ]
    },
  ]));
  assert.match(md, /[-*] +one/);
  assert.match(md, /[-*] +two/);
});

// The HTML fallback needs CommonMark and jsoup in the image.
test('a table with a merged cell becomes HTML', () => {
  const strong = { type: 'text', text: 'Done', marks: [{ type: 'strong' }] };
  const cell = {
    type: 'tableCell', attrs: { colspan: 2 }, content: [{ type: 'paragraph', content: [strong] }],
  };
  const md = markdown(doc([{ type: 'table', content: [{ type: 'tableRow', content: [cell] }] }]));
  assert.match(md, /<table>[\s\S]*colspan="2"[\s\S]*<strong>Done<\/strong>/);
});

test('code block keeps language fence', () => {
  const md = markdown(doc([
    { type: 'codeBlock', attrs: { language: 'js' }, content: [{ type: 'text', text: 'a=1' }] },
  ]));
  assert.match(md, /```js[\s\S]*a=1[\s\S]*```/);
});

test('a clean document converts without warnings', () => {
  const r = adf4j.convert(doc([para('plain text')]));

  assert.equal(r.ok, true);
  assert.equal(r.hasWarnings, false);
  assert.deepEqual(r.diagnostics, []);
  assert.equal(r.body.trim(), 'plain text');
});

test('quoted text survives in the body', () => {
  assert.equal(markdown(doc([para('say "hi"')])).trim(), 'say "hi"');
});

// The bridge copies text in pieces, so one of these characters is on a boundary.
test('text of any length and script crosses the bridge unchanged', () => {
  const unit = 'aé漢\u2028😀\ud800';
  for (const length of [0, 1, 8191, 8192, 8193, 100_000]) {
    const text = unit.repeat(Math.ceil(length / unit.length)).slice(0, length);
    assert.equal(markdown(doc([{ type: 'codeBlock', content: [{ type: 'text', text }] }])),
      `\`\`\`\n${text}\n\`\`\``);
  }
});

test('unknown content produces a warning and a usable placeholder', () => {
  const r = adf4j.convert(doc([{ type: 'bogusBlock' }]));
  assert.equal(r.ok, true);
  assert.equal(r.hasWarnings, true);
  assert.equal(r.diagnostics[0].code, 'UNKNOWN_NODE_PLACEHOLDER');
  assert.equal(r.diagnostics[0].severity, 'WARNING');
  assert.equal(r.diagnostics[0].impact, 'PLACEHOLDER');
  assert.equal(r.diagnostics[0].path, '/content/0');
});

test('attachment context turns media file nodes into real links', () => {
  const adf = mediaDoc('file-uuid-1');
  const context = {
    attachments: [{
      fileId: 'file-uuid-1',
      title: 'report.xlsx',
      mediaType: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
      downloadUrl: 'https://example.atlassian.net/wiki/rest/api/content/1/child/attachment/att9/download',
    }],
  };
  const md = markdown(adf, context);
  assert.equal(
    md.trim(),
    '[report.xlsx](https://example.atlassian.net/wiki/rest/api/content/1/child/attachment/att9/download)',
  );

  assert.equal(markdown(adf).trim(), '[file](media:contentId-1/file-uuid-1)');
});

test('an attachment entry needs only a fileId', () => {
  assert.equal(
    markdown(mediaDoc('file-uuid-2'), { attachments: [{ fileId: 'file-uuid-2' }] }).trim(),
    '[file](media:contentId-1/file-uuid-2)',
  );
});

test('an empty attachments array is an authoritative inventory', () => {
  assert.equal(markdown(doc([para('x')]), { attachments: [] }).trim(), 'x');
});

test('context title is a level-1 heading, escaped by the library', () => {
  assert.equal(markdown(doc([para('body')]), { title: 'My *Page*' }), '# My \\*Page\\*\n\nbody');
  assert.equal(markdown(doc([para('body')]), { title: '  ' }).trim(), 'body');
  assert.equal(markdown(doc([para('body')]), { title: null }).trim(), 'body');
});

test('invalid JSON fails without throwing', () => {
  const r = adf4j.convert('{not valid json');
  assertFails(r, /Failed to parse/);
  assert.equal(r.hasWarnings, false);
  assert.equal(r.diagnostics[0].code, 'INVALID_JSON');
  assert.equal(r.diagnostics[0].severity, 'ERROR');
});

test('an invalid root fails', () => {
  const r = adf4j.convert(JSON.stringify({ version: 1, type: 'paragraph' }));
  assertFails(r, /doc/);
  assert.equal(r.diagnostics[0].code, 'INVALID_ROOT_NODE');
});

test('blank input reports its cause', () => {
  const r = adf4j.convert('  ');
  assertFails(r, /blank/);
  assert.equal(r.diagnostics[0].code, 'EMPTY_INPUT');
});

test('missing input fails without throwing', () => {
  assertFails(adf4j.convert(undefined), /blank/);
  const analysis = adf4j.analyze(null);
  assert.equal(analysis.ok, false);
  assert.match(analysis.error, /blank/);
});

test('ADF as an object gives the same result as its JSON text', () => {
  const adf = { version: 1, type: 'doc', content: [para('body')] };
  assert.deepEqual(adf4j.convert(adf), adf4j.convert(JSON.stringify(adf)));
  assert.deepEqual(adf4j.analyze(adf), adf4j.analyze(JSON.stringify(adf)));
  assertFails(adf4j.convert({ type: 'doc' }), /^INVALID_VERSION at \/version: .* \(first of 2 errors\)$/);
});

test('a failed title-only conversion is still a failure', () => {
  assertFails(adf4j.convert('{not valid json', { context: { title: 'Page' } }), /Failed to parse/);
});

test('an absent configuration means the defaults', () => {
  for (const config of [undefined, null, '']) {
    assert.equal(adf4j.convert(doc([para('body')]), config).body, 'body');
  }
});

for (const [config, message] of [
  [{ context: { attachment: [] } }, /unknown key context\.attachment$/],
  [{ context: { attachments: [{ title: 'guide.pdf' }] } }, /context\.attachments\[0\]\.fileId is required/],
  [{ markdown: { htmlVisualMarks: 'yes' } }, /must be a boolean/],
]) {
  test(`invalid configuration: ${JSON.stringify(config)}`, () => {
    const result = adf4j.convert(doc([para('body')]), config);
    assertFails(result, message);
    assert.equal(result.diagnostics[0].code, 'INVALID_OPTIONS');
    assert.equal(adf4j.analyze(doc([para('body')]), config).error, result.error);
  });
}

test('configured resolvers answer for page links', () => {
  const href = 'https://x.atlassian.net/wiki/spaces/S/pages/123/T#Plan';
  const link = { type: 'text', text: 'plan', marks: [{ type: 'link', attrs: { href } }] };
  const card = { type: 'inlineCard', attrs: { url: 'https://x.atlassian.net/wiki/x/OTA' } };
  const paragraph = { type: 'paragraph', content: [link, { type: 'text', text: ' ' }, card] };
  const result = adf4j.convert(doc([paragraph]), {
    resolvers: { pageLinks: { template: 'pages/{pageId}.md', titles: { 12345: 'Runbook' } } },
  });
  assert.equal(result.body, '[plan](pages/123.md#Plan) [Runbook](pages/12345.md)');
  assert.deepEqual(result.unresolved, []);
});

test('configured page ids answer for links that name a title', () => {
  const url = 'https://x.atlassian.net/wiki/display/S/The+plan';
  const result = adf4j.convert(doc([{ type: 'blockCard', attrs: { url } }]), {
    resolvers: {
      pageLinks: { template: 'pages/{pageId}.md', titles: { 7: 'The plan' } },
      pageIds: [{ spaceKey: 's', title: 'the plan', pageId: '7' }],
    },
  });
  assert.equal(result.body, '[The plan](pages/7.md)');
});

test('a result states the schema that describes it', () => {
  const { $schema } = adf4j.convert(doc([para('body')]));
  assert.match($schema, /\/v2\/operation-result\.schema\.json$/);
  assert.equal(adf4j.analyze(doc([para('body')])).$schema, $schema);
});

test('portable rendering policy is honored', () => {
  const result = adf4j.convert(doc([para('(text)')]), {
    unknownNodes: 'SKIP', markdown: { escapeParentheses: true }, context: { title: 'Report' },
  });
  assert.equal(result.ok, true);
  assert.equal(result.body, '# Report\n\n\\(text\\)');
});

test('unresolved media carries its source location', () => {
  const result = adf4j.convert(mediaDoc('file-1'));
  assert.equal(result.ok, true);
  assert.equal(result.unresolved[0].media.id, 'file-1');
  assert.equal(result.unresolved[0].path, '/content/0/content/0');
});

test('convertBody returns only ok, body, and error on failure', () => {
  const ok = adf4j.convertBody(doc([para('body')]), { context: { title: 'Doc' } });
  assert.deepEqual(ok, { ok: true, body: '# Doc\n\nbody' });

  const bad = adf4j.convertBody('{not json');
  assert.equal(bad.ok, false);
  assert.equal(bad.body, '');
  assert.match(bad.error, /Failed to parse/);
  assert.equal('metadata' in bad, false);
  assert.equal('diagnostics' in bad, false);
});

test('createConverter reuses parsed options and accepts per-call context', () => {
  const converter = adf4j.createConverter({
    resolvers: {
      pageLinks: { template: 'pages/{pageId}.md' },
      pageIds: [{ spaceKey: 'ENG', title: 'Spec', pageId: '42' }],
    },
  });
  const adf = doc([{
    type: 'paragraph',
    content: [{
      type: 'text',
      text: 'spec',
      marks: [{ type: 'link', attrs: { href: 'https://x.atlassian.net/wiki/display/ENG/Spec' } }],
    }],
  }]);
  const full = converter.convert(adf, { title: 'Page A' });
  assert.equal(full.ok, true);
  assert.equal(full.body, '# Page A\n\n[spec](pages/42.md)');

  const bodyOnly = converter.convertBody(adf, { title: 'Page B' });
  assert.deepEqual(bodyOnly, { ok: true, body: '# Page B\n\n[spec](pages/42.md)' });

  const invalid = adf4j.createConverter({ markdown: { htmlVisualMarks: 'yes' } });
  assertFails(invalid.convert(doc([para('x')])), /must be a boolean/);
  const invalidBody = invalid.convertBody(doc([para('x')]));
  assert.equal(invalidBody.ok, false);
  assert.match(invalidBody.error, /must be a boolean/);
});
