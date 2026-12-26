import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import vm from 'node:vm';
import test from 'node:test';

const helpersSource = readFileSync(new URL('../src/confluence.js', import.meta.url), 'utf8');
const contentSource = readFileSync(new URL('../src/content.js', import.meta.url), 'utf8');
const tick = () => new Promise((resolve) => setImmediate(resolve));

test('a late conversion cannot overwrite the newly copied page', async () => {
  const page = browser();
  const first = page.click();
  await tick();
  page.navigate('456');
  const second = page.click();
  await tick();
  page.conversions[1].resolve({ ok: true, markdown: 'Body B' });
  await second;
  page.conversions[0].resolve({ ok: true, markdown: 'Body A' });
  await first;
  assert.deepEqual(page.clipboard, ['Body B']);
  assert.equal(page.button.dataset.state, 'copied');
});

test('stale errors and cleanup cannot change or detach the active operation', async () => {
  const page = browser();
  const first = page.click();
  await tick();
  page.navigate('456');
  const second = page.click();
  await tick();
  page.conversions[0].reject(new Error('old conversion failed'));
  await first;
  assert.equal(page.button.dataset.state, 'copying');
  page.navigate('789');
  assert.equal(page.signals.get('456').aborted, true);
  page.conversions[1].resolve({ ok: true, markdown: 'Body B' });
  await second;
  assert.deepEqual(page.clipboard, []);
  assert.equal(page.button.dataset.state, 'idle');
});

test('navigation invalidates a result before the debounced DOM update runs', async () => {
  const page = browser();
  const copy = page.click();
  await tick();
  page.navigate('456', false);
  page.conversions[0].resolve({ ok: true, markdown: 'Old page' });
  await copy;
  assert.deepEqual(page.clipboard, []);
});

test('a new address for the same page does not cancel its copy', async () => {
  const page = browser();
  const copy = page.click();
  await tick();
  page.navigate('123#Plan');
  page.conversions[0].resolve({ ok: true, markdown: 'Body' });
  await copy;
  assert.deepEqual(page.clipboard, ['Body']);
  assert.equal(page.button.dataset.state, 'copied');
});

test('leaving for a page without an id removes the button and cancels the copy', async () => {
  const page = browser();
  const copy = page.click();
  await tick();
  page.navigate('');
  assert.equal(page.button, undefined);
  assert.equal(page.signals.get('123').aborted, true);
  page.conversions[0].resolve({ ok: true, markdown: 'Body' });
  await copy;
  assert.deepEqual(page.clipboard, []);
});

test('a clipboard completion from an old operation cannot update the new button state', async () => {
  const written = Promise.withResolvers();
  const page = browser(() => written.promise);
  const first = page.click();
  await tick();
  page.conversions[0].resolve({ ok: true, markdown: 'Body A' });
  await tick();
  page.navigate('456');
  const second = page.click();
  await tick();
  written.resolve();
  await first;
  assert.equal(page.button.dataset.state, 'copying');
  page.conversions[1].resolve({ ok: true, markdown: 'Body B' });
  await second;
  assert.equal(page.button.dataset.state, 'copied');
});

test('an earlier reset timer cannot shorten the latest copied state', async () => {
  const page = browser();
  const first = page.click();
  await tick();
  page.conversions[0].resolve({ ok: true, markdown: 'First' });
  await first;
  const oldReset = page.timerIds(2200)[0];
  const second = page.click();
  await tick();
  page.conversions[1].resolve({ ok: true, markdown: 'Second' });
  await second;
  page.fire(oldReset);
  assert.equal(page.button.dataset.state, 'copied');
  page.fire(page.timerIds(2200)[0]);
  assert.equal(page.button.dataset.state, 'idle');
});

test('current conversion errors remain visible and allow a successful retry', async () => {
  const page = browser();
  const first = page.click();
  await tick();
  page.conversions[0].reject(new Error('conversion failed'));
  await first;
  assert.equal(page.button.dataset.state, 'failed');
  assert.match(page.button.title, /conversion failed/);
  const retry = page.click();
  await tick();
  page.conversions[1].resolve({ ok: true, markdown: 'Recovered' });
  await retry;
  assert.deepEqual(page.clipboard, ['Recovered']);
  assert.equal(page.button.dataset.state, 'copied');
});

test('the page title goes through the conversion context', async () => {
  const page = browser();
  const copy = page.click();
  await tick();
  assert.equal(page.conversions[0].message.context.title, 'Page 123');
  assert.equal(page.conversions[0].message.context.attachments.length, 0);
  page.conversions[0].resolve({ ok: true, markdown: '# Page 123\n\nBody' });
  await copy;
  assert.deepEqual(page.clipboard, ['# Page 123\n\nBody']);
});

test('a failed conversion shows the failure and leaves the clipboard alone', async () => {
  const page = browser();
  const copy = page.click();
  await tick();
  page.conversions[0].resolve({ ok: false, error: 'Failed to parse ADF JSON payload.' });
  await copy;
  assert.deepEqual(page.clipboard, []);
  assert.equal(page.button.dataset.state, 'failed');
  assert.equal(page.button.textContent, 'Failed');
  assert.match(page.button.title, /Failed to parse ADF JSON payload/);
});

test('steady-state DOM mutations on the same page do not schedule extra syncs', () => {
  const page = browser();
  assert.equal(page.timerIds(100).length, 0);
  page.mutate();
  assert.equal(page.timerIds(100).length, 0);
});

function browser(writeClipboard = async () => {}) {
  const timers = new Map();
  let timerId = 0;
  let button;
  let mutate;
  const conversions = [];
  const clipboard = [];
  const signals = new Map();
  const location = { href: 'https://example.atlassian.net/wiki/pages/123' };
  const document = {
    title: 'Confluence',
    querySelector: () => null,
    documentElement: {
      append(value) {
        button = value;
      },
    },
    getElementById: () => button,
    createElement: () => ({
      dataset: {},
      setAttribute() {},
      addEventListener(type, callback) {
        this[type] = callback;
      },
      remove() {
        button = undefined;
      },
    }),
  };
  const sandbox = {
    URL, AbortController, location, document,
    window: {
      setTimeout(callback, ms) {
        const id = ++timerId;
        timers.set(id, { callback, ms });
        return id;
      },
      clearTimeout(id) {
        timers.delete(id);
      },
      addEventListener() {},
    },
    MutationObserver: class {
      constructor(callback) { mutate = callback; }
      observe() {}
    },
    navigator: {
      clipboard: {
        async writeText(value) {
          clipboard.push(value);
          await writeClipboard(value);
        },
      },
    },
    chrome: {
      runtime: {
        sendMessage(message) {
          const conversion = Promise.withResolvers();
          conversions.push({ ...conversion, message });
          return conversion.promise;
        },
      },
    },
    async fetch(url, { signal }) {
      const id = new URL(url).pathname.match(/pages\/(\d+)/)[1];
      signals.set(id, signal);
      return {
        ok: true,
        json: async () => url.includes('/attachments') ? { results: [] } : {
          title: `Page ${id}`, body: { atlas_doc_format: { value: '{}' } },
        },
      };
    },
  };
  vm.createContext(sandbox);
  vm.runInContext(helpersSource, sandbox);
  vm.runInContext(contentSource, sandbox);
  const fire = (id) => {
    const timer = timers.get(id);
    timers.delete(id);
    timer?.callback();
  };
  const timerIds = (ms) => [...timers].filter(([, timer]) => timer.ms === ms).map(([id]) => id);
  const sync = () => fire(timerIds(100)[0]);
  sync();
  return {
    conversions, clipboard, signals, timerIds, fire,
    mutate: () => mutate(),
    get button() { return button; },
    click: () => button.click(),
    // Confluence changes the URL and then the DOM, without loading a document.
    navigate(id, synchronize = true) {
      location.href = `https://example.atlassian.net/wiki/pages/${id}`;
      mutate();
      if (synchronize) sync();
    },
  };
}
