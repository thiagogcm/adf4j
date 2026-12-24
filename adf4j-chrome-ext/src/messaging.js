// Free of Chrome APIs, so tests can import it directly.
import './confluence.js';

const { CONVERT_MESSAGE, isConfluenceCloudUrl } = globalThis.Adf4jChromeExt;

// Returns the listener for chrome.runtime.onMessage. `convert` is async (json, config) and answers
// with an adf4j result. adf4j validates the document and the context. Only the context can be set,
// so a message cannot configure resolvers, whose Markdown is not sanitized.
export function createListener(convert) {
  return (message, sender, sendResponse) => {
    if (message?.type !== CONVERT_MESSAGE) {
      return false;
    }
    if (!isConfluenceCloudUrl(sender.tab?.url)) {
      sendResponse({
        ok: false,
        error: 'Conversion requests must originate from a Confluence Cloud wiki page.',
      });
      return false;
    }
    convert(message.adfJson, { context: message.context }).then(
      ({ ok, body, error }) => sendResponse(ok ? { ok, markdown: body } : { ok, error }),
      (error) => sendResponse({ ok: false, error: error?.message || String(error) }),
    );
    return true;
  };
}
