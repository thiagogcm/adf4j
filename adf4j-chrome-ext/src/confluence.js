(function installConfluenceHelpers(global) {
  'use strict';

  const CONVERT_MESSAGE = 'adf4j.convert';
  const PAGE_PATH_PATTERN = /\/wiki\/(?:spaces\/[^/?#]+\/pages|pages)\/(\d+)(?:[/?#]|$)/;

  function isConfluenceCloudUrl(url) {
    const parsed = parseUrl(url);
    return Boolean(
      parsed
        && parsed.protocol === 'https:'
        && parsed.hostname.endsWith('.atlassian.net')
        && parsed.pathname.startsWith('/wiki/'),
    );
  }

  // The id of the page that the document shows, or '' when it is not a Confluence Cloud page.
  function currentPageId(document, url) {
    if (!isConfluenceCloudUrl(url)) {
      return '';
    }
    return (
      pageIdFromUrl(url)
      || pageIdFromUrl(readDomValue(document, 'href', 'link[rel="canonical"]'))
      || pageIdFromUrl(
        readDomValue(document, 'content', 'meta[property="og:url"]', 'meta[name="ajs-page-url"]'),
      )
      || numericId(
        readDomValue(
          document,
          'content',
          'meta[name="ajs-page-id"]',
          'meta[name="ajs-content-id"]',
          'meta[name="ajs-draft-id"]',
        ),
      )
    );
  }

  function pageIdFromUrl(url) {
    const parsed = parseUrl(url);
    if (!parsed?.pathname.startsWith('/wiki/')) {
      return '';
    }
    return (
      numericId(parsed.searchParams.get('pageId'))
      || (parsed.pathname.match(PAGE_PATH_PATTERN)?.[1] ?? '')
    );
  }

  function pageApiUrl(pageId, baseUrl) {
    return new URL(`/wiki/api/v2/pages/${pageId}?body-format=atlas_doc_format`, baseUrl).href;
  }

  function attachmentsApiUrl(pageId, baseUrl) {
    return new URL(`/wiki/api/v2/pages/${pageId}/attachments?limit=250`, baseUrl).href;
  }

  // The attachment inventory of the conversion context. Attachments without a file id cannot be
  // matched to media.
  function extractAttachments({ results = [] }, baseUrl) {
    return results
      .filter(({ fileId }) => fileId)
      .map(({ fileId, title, mediaType, downloadLink }) => ({
        fileId,
        title,
        mediaType,
        downloadUrl: downloadLink && absoluteDownloadUrl(downloadLink, baseUrl),
      }));
  }

  function nextAttachmentsPageUrl({ _links }, baseUrl) {
    return _links?.next ? new URL(_links.next, baseUrl).href : '';
  }

  // v2 downloadLink is relative to /wiki, unlike _links.next.
  function absoluteDownloadUrl(link, baseUrl) {
    const path = /^(?:https?:|\/wiki\/)/i.test(link) ? link : `/wiki/${link.replace(/^\//, '')}`;
    return new URL(path, baseUrl).href;
  }

  function extractAdfBody(page) {
    const adf = page.body?.atlas_doc_format?.value;
    if (!adf) {
      throw new Error('Confluence response did not include body.atlas_doc_format.value');
    }
    return adf;
  }

  function extractPageTitle(document, page) {
    const title =
      page.title?.trim()
      || readDomValue(
        document,
        'content',
        'meta[name="ajs-page-title"]',
        'meta[property="og:title"]',
      )
      || document.title.replace(/\s+-\s+Confluence\s*$/i, '');
    return title.replace(/\s+/g, ' ').trim();
  }

  // The attribute of the first element that has it.
  function readDomValue(document, attribute, ...selectors) {
    for (const selector of selectors) {
      const value = document.querySelector(selector)?.getAttribute(attribute)?.trim();
      if (value) {
        return value;
      }
    }
    return '';
  }

  function numericId(value) {
    const text = value?.trim() ?? '';
    return /^\d+$/.test(text) ? text : '';
  }

  function parseUrl(url) {
    try {
      return new URL(url);
    } catch {
      return undefined;
    }
  }

  global.Adf4jChromeExt = Object.freeze({
    CONVERT_MESSAGE,
    attachmentsApiUrl,
    currentPageId,
    extractAdfBody,
    extractAttachments,
    extractPageTitle,
    isConfluenceCloudUrl,
    nextAttachmentsPageUrl,
    pageApiUrl,
  });
})(globalThis);
