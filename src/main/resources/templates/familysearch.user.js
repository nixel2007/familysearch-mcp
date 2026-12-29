// ==UserScript==
// @name         FamilySearch → MCP
// @namespace    [(${publicUrl})]
// @description  Sends your FamilySearch session to your MCP server, so that Claude can work in your account
// @version      4
// @match        https://www.familysearch.org/*
// @noframes
// @grant        GM_xmlhttpRequest
// @grant        GM_getValue
// @grant        GM_setValue
// @connect      [(${host})]
// ==/UserScript==
(function () {
  const EVERY = 20 * 60 * 1000;
  const KEY = '[(${uploadKey})]'; // X-Upload-Key

  function send() {
    const match = document.cookie.match(/(?:^|;\s*)fssessionid=([^;]+)/);
    if (!match) return;
    const token = decodeURIComponent(match[1]);
    // A new key means a new version of the script: what the old one sent does not count
    if (GM_getValue('key') === KEY && GM_getValue('token') === token && Date.now() - GM_getValue('sentAt', 0) < EVERY) return;
    GM_xmlhttpRequest({
      method: 'POST',
      url: '[(${publicUrl})]/api/session',
      headers: { 'Content-Type': 'application/json', 'X-Upload-Key': KEY },
      data: JSON.stringify({ token }),
      onload: (response) => {
        if (response.status !== 200) console.warn('FamilySearch MCP:', response.status, response.responseText);
        // 422: this session has expired, so there is no hurry to send it again. Other failures may pass
        if (response.status !== 200 && response.status !== 422) return;
        GM_setValue('key', KEY);
        GM_setValue('token', token);
        GM_setValue('sentAt', Date.now());
      },
    });
  }

  send();
  setInterval(send, 60 * 1000);
})();
