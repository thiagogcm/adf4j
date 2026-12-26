(function installCopyAsMarkdownButton() {
  'use strict';

  const helpers = globalThis.Adf4jChromeExt;
  const BUTTON_ID = 'adf4j-copy-markdown-button';
  const RESET_DELAY_MS = 2200;
  const LABELS = {
    idle: 'Copy as markdown',
    copying: 'Copying...',
    copied: 'Copied',
    failed: 'Failed',
  };
  const DESCRIPTIONS = {
    idle: 'Copy this Confluence page as Markdown',
    copying: 'Fetching and converting this Confluence page',
    copied: 'Markdown copied to clipboard',
  };

  let scheduled = false;
  let activeController;
  let resetTimer;
  let lastHref;

  // Confluence navigates without loading a document. A content script cannot see its calls to
  // history.pushState, but each page changes the DOM.
  new MutationObserver(scheduleSync).observe(document.documentElement, {
    childList: true,
    subtree: true,
  });
  window.addEventListener('popstate', scheduleSync, { passive: true });
  scheduleSync();

  function scheduleSync() {
    if (scheduled) {
      return;
    }
    // Active DOM edits change nothing while the URL is the same and has its button. A page without
    // one still re-checks, because its meta tags can come late.
    if (location.href === lastHref && document.getElementById(BUTTON_ID)) {
      return;
    }
    scheduled = true;
    window.setTimeout(() => {
      scheduled = false;
      syncButton();
    }, 100);
  }

  // Makes the button match the page on screen, and cancels the copy of any other page.
  function syncButton() {
    const href = location.href;
    const existing = document.getElementById(BUTTON_ID);
    const pageId = helpers.currentPageId(document, href);
    lastHref = href;
    if (!pageId) {
      existing?.remove();
      cancelCopy();
      return;
    }
    const button = existing ?? createButton();
    if (button.dataset.pageId !== pageId) {
      cancelCopy();
      button.dataset.pageId = pageId;
      setButtonState(button, 'idle');
    }
  }

  function createButton() {
    const button = document.createElement('button');
    button.id = BUTTON_ID;
    button.type = 'button';
    button.setAttribute('aria-live', 'polite');
    button.setAttribute('aria-atomic', 'true');
    button.addEventListener('click', () => copyPage(button));
    document.documentElement.append(button);
    return button;
  }

  function cancelCopy() {
    activeController?.abort();
    activeController = undefined;
  }

  async function copyPage(button) {
    syncButton();
    const { pageId } = button.dataset;
    const controller = new AbortController();
    activeController = controller;
    const isCurrent = () => {
      syncButton();
      return activeController === controller;
    };
    setButtonState(button, 'copying');

    try {
      const [page, attachments] = await Promise.all([
        fetchJson(helpers.pageApiUrl(pageId, location.href), controller.signal),
        // Best-effort: without the inventory, links fall back to placeholders.
        fetchAttachments(pageId, controller.signal).catch(() => undefined),
      ]);
      if (!isCurrent()) return;
      const conversion = await chrome.runtime.sendMessage({
        type: helpers.CONVERT_MESSAGE,
        adfJson: helpers.extractAdfBody(page),
        context: { title: helpers.extractPageTitle(document, page), attachments },
      });
      if (!isCurrent()) return;
      if (!conversion?.ok) {
        throw new Error(conversion?.error || 'adf4j conversion failed.');
      }
      await navigator.clipboard.writeText(conversion.markdown);
      if (isCurrent()) finish(button, 'copied');
    } catch (error) {
      if (isCurrent()) finish(button, 'failed', `Copy failed: ${error?.message || 'unknown error'}`);
    }
  }

  function finish(button, state, description) {
    activeController = undefined;
    setButtonState(button, state, description);
    resetTimer = window.setTimeout(() => setButtonState(button, 'idle'), RESET_DELAY_MS);
  }

  async function fetchJson(url, signal) {
    const response = await fetch(url, {
      credentials: 'include',
      headers: { Accept: 'application/json' },
      signal,
    });
    if (!response.ok) {
      throw new Error(`Confluence returned ${response.status} ${response.statusText}`);
    }
    return response.json();
  }

  async function fetchAttachments(pageId, signal) {
    const baseUrl = location.href;
    const attachments = [];
    let url = helpers.attachmentsApiUrl(pageId, baseUrl);
    // Cap guards only against a runaway pagination loop.
    for (let fetched = 0; url && fetched < 20; fetched++) {
      const inventoryPage = await fetchJson(url, signal);
      attachments.push(...helpers.extractAttachments(inventoryPage, baseUrl));
      url = helpers.nextAttachmentsPageUrl(inventoryPage, baseUrl);
    }
    return attachments;
  }

  function setButtonState(button, state, description = DESCRIPTIONS[state]) {
    window.clearTimeout(resetTimer);
    button.dataset.state = state;
    button.disabled = state === 'copying';
    button.setAttribute('aria-busy', String(state === 'copying'));
    button.textContent = LABELS[state];
    button.title = description;
    button.setAttribute('aria-label', description);
  }
})();
