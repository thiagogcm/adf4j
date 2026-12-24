import assert from 'node:assert/strict';
import test from 'node:test';
import '../src/confluence.js';

const helpers = globalThis.Adf4jChromeExt;
const SITE = 'https://example.atlassian.net';

test('detects Confluence Cloud wiki URLs only', () => {
  assert.equal(
    helpers.isConfluenceCloudUrl('https://example.atlassian.net/wiki/spaces/ABC/pages/123/Page'),
    true,
  );
  assert.equal(helpers.isConfluenceCloudUrl('https://example.atlassian.net/jira/software'), false);
  assert.equal(helpers.isConfluenceCloudUrl('https://confluence.example.com/wiki/pages/123'), false);
});

test('extracts page ids from modern and legacy URLs', () => {
  const pageId = (path) => helpers.currentPageId(fakeDocument({}), `${SITE}${path}`);
  assert.equal(pageId('/wiki/spaces/ABC/pages/123/Page'), '123');
  assert.equal(pageId('/wiki/pages/viewpage.action?pageId=456'), '456');
  assert.equal(pageId('/wiki/spaces/ABC/overview'), '');
});

test('extracts page ids from canonical links and metadata', () => {
  const pageId = (selector, attributes, url = `${SITE}/wiki/spaces/X/overview`) =>
    helpers.currentPageId(fakeDocument({ [selector]: element(attributes) }), url);
  const canonical = { href: `${SITE}/wiki/spaces/X/pages/789/Title` };
  assert.equal(pageId('link[rel="canonical"]', canonical), '789');
  assert.equal(pageId('meta[name="ajs-page-url"]', { content: canonical.href }), '789');
  assert.equal(pageId('meta[name="ajs-page-id"]', { content: '987' }), '987');
  assert.equal(pageId('meta[name="ajs-page-id"]', { content: 'new' }), '');
  assert.equal(pageId('link[rel="canonical"]', canonical, 'https://example.com/wiki/home'), '');
});

test('builds the Confluence REST v2 ADF URL', () => {
  assert.equal(
    helpers.pageApiUrl('123', 'https://example.atlassian.net/wiki/spaces/ABC/pages/123/Page'),
    'https://example.atlassian.net/wiki/api/v2/pages/123?body-format=atlas_doc_format',
  );
});

test('builds the Confluence REST v2 attachments URL', () => {
  assert.equal(
    helpers.attachmentsApiUrl('123', 'https://example.atlassian.net/wiki/spaces/ABC/pages/123/Page'),
    'https://example.atlassian.net/wiki/api/v2/pages/123/attachments?limit=250',
  );
});

test('extracts attachments with absolute download URLs', () => {
  const baseUrl = 'https://example.atlassian.net/wiki/spaces/ABC/pages/123/Page';
  assert.deepEqual(
    helpers.extractAttachments(
      {
        results: [
          {
            fileId: 'uuid-1',
            title: 'report.xlsx',
            mediaType: 'application/vnd.ms-excel',
            downloadLink: '/rest/api/content/123/child/attachment/att9/download',
          },
          {
            fileId: 'uuid-2',
            title: 'prefixed.pdf',
            mediaType: 'application/pdf',
            downloadLink: '/wiki/download/attachments/123/prefixed.pdf',
          },
          {
            fileId: 'uuid-3',
            title: 'absolute.png',
            mediaType: 'image/png',
            downloadLink: 'https://cdn.example.com/absolute.png',
          },
          { fileId: 'uuid-4' },
          { title: 'no file id, skipped', downloadLink: '/rest/whatever' },
        ],
      },
      baseUrl,
    ),
    [
      {
        fileId: 'uuid-1',
        title: 'report.xlsx',
        mediaType: 'application/vnd.ms-excel',
        downloadUrl:
          'https://example.atlassian.net/wiki/rest/api/content/123/child/attachment/att9/download',
      },
      {
        fileId: 'uuid-2',
        title: 'prefixed.pdf',
        mediaType: 'application/pdf',
        downloadUrl: 'https://example.atlassian.net/wiki/download/attachments/123/prefixed.pdf',
      },
      {
        fileId: 'uuid-3',
        title: 'absolute.png',
        mediaType: 'image/png',
        downloadUrl: 'https://cdn.example.com/absolute.png',
      },
      { fileId: 'uuid-4', title: undefined, mediaType: undefined, downloadUrl: undefined },
    ],
  );
  assert.deepEqual(helpers.extractAttachments({}, baseUrl), []);
});

test('resolves the next attachments page URL against the site origin', () => {
  const baseUrl = 'https://example.atlassian.net/wiki/spaces/ABC/pages/123/Page';
  assert.equal(
    helpers.nextAttachmentsPageUrl(
      { _links: { next: '/wiki/api/v2/pages/123/attachments?limit=250&cursor=abc' } },
      baseUrl,
    ),
    'https://example.atlassian.net/wiki/api/v2/pages/123/attachments?limit=250&cursor=abc',
  );
  assert.equal(helpers.nextAttachmentsPageUrl({ _links: {} }, baseUrl), '');
  assert.equal(helpers.nextAttachmentsPageUrl({}, baseUrl), '');
});

test('extracts ADF JSON body from Confluence responses', () => {
  assert.equal(
    helpers.extractAdfBody({ body: { atlas_doc_format: { value: '{"type":"doc"}' } } }),
    '{"type":"doc"}',
  );
  assert.throws(() => helpers.extractAdfBody({ body: {} }), /atlas_doc_format/);
});

test('extracts title from response, metadata, or document title', () => {
  assert.equal(helpers.extractPageTitle(fakeDocument({}, 'Ignored'), { title: 'API Title' }), 'API Title');
  assert.equal(
    helpers.extractPageTitle(
      fakeDocument({ 'meta[name="ajs-page-title"]': element({ content: 'Meta Title' }) }),
      {},
    ),
    'Meta Title',
  );
  assert.equal(helpers.extractPageTitle(fakeDocument({}, 'Doc Title - Confluence'), {}), 'Doc Title');
});

function fakeDocument(selectors, title = '') {
  return {
    title,
    querySelector(selector) {
      return selectors[selector] ?? null;
    },
  };
}

function element(attributes) {
  return { getAttribute: (name) => attributes[name] ?? null };
}
