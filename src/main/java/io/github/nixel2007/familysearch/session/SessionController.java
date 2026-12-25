package io.github.nixel2007.familysearch.session;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

import io.github.nixel2007.familysearch.client.FamilySearchException;
import io.github.nixel2007.familysearch.config.AppProperties;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;

/**
 * Передача токена FamilySearch: вручную на странице владельца или автоматически из
 * userscript.
 */
@RestController
class SessionController {

	private static final MediaType HTML = new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8);

	private final FamilySearchSession session;

	private final AppProperties properties;

	SessionController(FamilySearchSession session, AppProperties properties) {
		this.session = session;
		this.properties = properties;
	}

	record TokenRequest(String token) {
	}

	@PostMapping("/api/session")
	ResponseEntity<Map<String, String>> upload(@RequestHeader(name = "X-Upload-Key", required = false) String key,
			@RequestBody TokenRequest request) {
		if (!keyMatches(key)) {
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Неверный ключ загрузки"));
		}
		try {
			return ResponseEntity.ok(Map.of("user", this.session.replace(request.token())));
		}
		catch (IllegalArgumentException | FamilySearchException ex) {
			return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
		}
	}

	@GetMapping("/session")
	ResponseEntity<String> page(CsrfToken csrf) {
		return html(csrf, "");
	}

	@PostMapping("/session")
	ResponseEntity<String> submit(CsrfToken csrf, @RequestParam String token) {
		try {
			return html(csrf, "Готово, сессия принадлежит пользователю " + this.session.replace(token) + ".");
		}
		catch (IllegalArgumentException | FamilySearchException ex) {
			return html(csrf, "Токен не принят. " + ex.getMessage());
		}
	}

	private boolean keyMatches(String key) {
		return key != null && MessageDigest.isEqual(key.getBytes(StandardCharsets.UTF_8),
				this.properties.uploadKey().getBytes(StandardCharsets.UTF_8));
	}

	private ResponseEntity<String> html(CsrfToken csrf, String message) {
		String page = PAGE.replace("{{message}}", HtmlUtils.htmlEscape(message))
			.replace("{{csrfName}}", HtmlUtils.htmlEscape(csrf.getParameterName()))
			.replace("{{csrfToken}}", HtmlUtils.htmlEscape(csrf.getToken()))
			.replace("{{script}}", HtmlUtils.htmlEscape(userscript()));
		return ResponseEntity.ok().contentType(HTML).header("Referrer-Policy", "no-referrer").body(page);
	}

	private String userscript() {
		String url = this.properties.publicUrl();
		return USERSCRIPT.replace("{{url}}", url)
			.replace("{{host}}", java.net.URI.create(url).getHost())
			.replace("{{key}}", this.properties.uploadKey());
	}

	private static final String PAGE = """
			<!doctype html>
			<html lang="ru">
			<head>
			<meta charset="utf-8">
			<meta name="viewport" content="width=device-width, initial-scale=1">
			<title>Сессия FamilySearch</title>
			<style>
			body { font: 16px/1.5 system-ui, sans-serif; max-width: 44rem; margin: 2rem auto; padding: 0 1rem; }
			input, textarea, button { font: inherit; width: 100%; box-sizing: border-box; padding: .6rem; }
			button { margin-top: .6rem; }
			textarea { height: 16rem; font: 13px/1.4 ui-monospace, monospace; }
			</style>
			</head>
			<body>
			<h1>Сессия FamilySearch</h1>
			<p role="status"><strong>{{message}}</strong></p>
			<h2>Автоматически</h2>
			<p>Установите этот скрипт в Tampermonkey. Он передаёт серверу свежий токен, когда вы открываете
			FamilySearch. В скрипте есть ключ, поэтому никому его не показывайте.</p>
			<textarea readonly aria-label="Userscript">{{script}}</textarea>
			<h2>Вручную</h2>
			<p>Значение cookie <code>fssessionid</code> с сайта familysearch.org:</p>
			<form method="post" action="/session">
			<input type="hidden" name="{{csrfName}}" value="{{csrfToken}}">
			<input type="password" name="token" autocomplete="off" required aria-label="fssessionid">
			<button>Проверить и сохранить</button>
			</form>
			</body>
			</html>
			""";

	private static final String USERSCRIPT = """
			// ==UserScript==
			// @name         FamilySearch → MCP
			// @namespace    {{url}}
			// @version      1
			// @match        https://www.familysearch.org/*
			// @noframes
			// @grant        GM_xmlhttpRequest
			// @grant        GM_getValue
			// @grant        GM_setValue
			// @connect      {{host}}
			// ==/UserScript==
			(function () {
			  const EVERY = 20 * 60 * 1000;
			  function send() {
			    const match = document.cookie.match(/(?:^|;\\s*)fssessionid=([^;]+)/);
			    if (!match) return;
			    const token = decodeURIComponent(match[1]);
			    if (GM_getValue('token') === token && Date.now() - GM_getValue('sentAt', 0) < EVERY) return;
			    GM_xmlhttpRequest({
			      method: 'POST',
			      url: '{{url}}/api/session',
			      headers: { 'Content-Type': 'application/json', 'X-Upload-Key': '{{key}}' },
			      data: JSON.stringify({ token }),
			      onload: (response) => {
			        if (response.status !== 200) return console.warn('FamilySearch MCP:', response.status);
			        GM_setValue('token', token);
			        GM_setValue('sentAt', Date.now());
			      },
			    });
			  }
			  send();
			  setInterval(send, 60 * 1000);
			})();
			""";

}
