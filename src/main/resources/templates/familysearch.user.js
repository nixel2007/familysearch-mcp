// ==UserScript==
// @name         FamilySearch → MCP
// @namespace    [(${publicUrl})]
// @version      1
// @match        https://www.familysearch.org/*
// @noframes
// @grant        GM_xmlhttpRequest
// @grant        GM_getValue
// @grant        GM_setValue
// @connect      [(${host})]
// ==/UserScript==
(function () {
  const EVERY = 20 * 60 * 1000;

  function send() {
    const match = document.cookie.match(/(?:^|;\s*)fssessionid=([^;]+)/);
    if (!match) return;
    const token = decodeURIComponent(match[1]);
    if (GM_getValue('token') === token && Date.now() - GM_getValue('sentAt', 0) < EVERY) return;
    GM_xmlhttpRequest({
      method: 'POST',
      url: '[(${publicUrl})]/api/session',
      headers: { 'Content-Type': 'application/json', 'X-Upload-Key': '[(${uploadKey})]' },
      data: JSON.stringify({ token }),
      onload: (response) => {
        if (response.status !== 200) {
          console.warn('FamilySearch MCP:', response.status, response.responseText);
          return;
        }
        GM_setValue('token', token);
        GM_setValue('sentAt', Date.now());
      },
    });
  }

  send();
  setInterval(send, 60 * 1000);
})();
