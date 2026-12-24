import assert from 'node:assert/strict';
import test from 'node:test';
import { createListener } from '../src/messaging.js';

const { CONVERT_MESSAGE } = globalThis.Adf4jChromeExt;
const PAGE = 'https://example.atlassian.net/wiki/spaces/ABC/pages/123/Page';
const REQUEST = { type: CONVERT_MESSAGE, adfJson: '{"type":"doc"}', context: { title: 'Page' } };

// Sends a message from a tab. Resolves to what the listener returned, the reply, and the arguments
// of `convert`.
async function send(convert, { message = REQUEST, url = PAGE } = {}) {
  const calls = [];
  const reply = Promise.withResolvers();
  const listener = createListener(async (...args) => {
    calls.push(args);
    return convert();
  });
  const keepsChannelOpen = listener(message, { tab: { url } }, reply.resolve);
  return { calls, keepsChannelOpen, reply: message.type ? await reply.promise : undefined };
}

test('a successful result forwards only the Markdown', async () => {
  const result = { ok: true, body: '# Page\n\nBody', hasWarnings: true, diagnostics: [{}] };
  const { calls, keepsChannelOpen, reply } = await send(() => result);

  assert.equal(keepsChannelOpen, true);
  assert.deepEqual(calls, [[REQUEST.adfJson, { context: REQUEST.context }]]);
  assert.deepEqual(reply, { ok: true, markdown: '# Page\n\nBody' });
});

test('a failed result forwards only the error', async () => {
  const result = { ok: false, body: '', error: 'Failed to parse ADF JSON payload.', diagnostics: [] };

  assert.deepEqual((await send(() => result)).reply, { ok: false, error: result.error });
});

test('a conversion that throws answers with the error', async () => {
  const { reply } = await send(() => {
    throw new Error('wasm not ready');
  });

  assert.deepEqual(reply, { ok: false, error: 'wasm not ready' });
});

test('a message cannot configure anything but the context', async () => {
  const message = { ...REQUEST, context: undefined, resolvers: { extensions: [] } };
  const { calls } = await send(() => ({ ok: true, body: '' }), { message });

  assert.deepEqual(calls[0][1], { context: undefined });
});

test('only a Confluence Cloud wiki page can ask for a conversion', async () => {
  for (const url of ['https://example.com/wiki/spaces/ABC/pages/123/Page', undefined]) {
    const { calls, keepsChannelOpen, reply } = await send(() => ({}), { url: url ?? '' });

    assert.equal(keepsChannelOpen, false);
    assert.deepEqual(calls, []);
    assert.equal(reply.ok, false);
    assert.match(reply.error, /Confluence Cloud wiki page/);
  }
});

test('other messages are left alone', async () => {
  const { calls, keepsChannelOpen } = await send(() => ({}), { message: {} });

  assert.equal(keepsChannelOpen, false);
  assert.deepEqual(calls, []);
});
