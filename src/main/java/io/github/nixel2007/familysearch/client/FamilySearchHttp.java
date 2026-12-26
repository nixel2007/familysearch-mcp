package io.github.nixel2007.familysearch.client;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import io.github.nixel2007.familysearch.client.FamilySearchException.Reason;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * Запросы к FamilySearch и перевод отказов в понятные ошибки. Токен в сообщения об
 * ошибках не попадает.
 */
class FamilySearchHttp {

	static final String FS_JSON = "application/x-fs-v1+json";

	private static final Pattern ID = Pattern.compile("[A-Z0-9]{4}-[A-Z0-9]{3,4}");

	private static final Pattern INNER_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_-]*");

	private static final Pattern PERSON_IN_URL = Pattern.compile("/persons/([A-Z0-9]{4}-[A-Z0-9]{3,4})(?![A-Z0-9])");

	private final RestClient restClient;

	private final JsonMapper jsonMapper = JsonMapper.builder().build();

	FamilySearchHttp(RestClient restClient) {
		this.restClient = restClient;
	}

	/**
	 * Что FamilySearch сообщил о созданном: id в заголовке или в конце адреса.
	 */
	record Written(String entityId, URI location) {

		String id() {
			if (this.entityId != null) {
				return this.entityId;
			}
			if (this.location == null) {
				return null;
			}
			String path = this.location.getPath();
			return path.substring(path.lastIndexOf('/') + 1);
		}

		/**
		 * Адрес без служебных параметров.
		 */
		String address() {
			return (this.location != null) ? this.location.toString().replaceAll("\\?.*", "") : null;
		}
	}

	JsonNode get(String token, String path, String subject) {
		return get(token, path, Map.of(), FS_JSON, subject);
	}

	JsonNode get(String token, String path, Map<String, Object> parameters, String accept, String subject) {
		// Значения подставляются как переменные шаблона, поэтому кодируются целиком
		String query = parameters.keySet()
			.stream()
			.map((name) -> name + "={" + name + "}")
			.collect(Collectors.joining("&"));
		try {
			return this.restClient.get()
				.uri(query.isEmpty() ? path : path + "?" + query, parameters)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
				.header(HttpHeaders.ACCEPT, accept)
				.exchange((request, response) -> {
					check(response.getStatusCode(), response.getHeaders(), subject, false);
					return this.jsonMapper.readTree(response.getBody().readAllBytes());
				});
		}
		catch (ResourceAccessException ex) {
			throw noAnswer();
		}
		catch (JacksonException ex) {
			throw new FamilySearchException(Reason.UPSTREAM, "FamilySearch вернул не JSON: " + subject + ".");
		}
	}

	Written post(String token, String path, Map<String, Object> body, String subject) {
		return send(this.restClient.post()
			.uri(path)
			.header(HttpHeaders.CONTENT_TYPE, FS_JSON)
			.body(this.jsonMapper.writeValueAsBytes(body)), token, subject);
	}

	/**
	 * У удаления нет тела, поэтому причина уходит в заголовке. Кириллица в заголовках не
	 * передаётся, и там она записывается латиницей.
	 */
	void delete(String token, String path, String reason, String subject) {
		send(this.restClient.method(HttpMethod.DELETE)
			.uri(path)
			.contentType(MediaType.parseMediaType(FS_JSON))
			.header("X-Reason", Transliteration.toAscii(reason)), token, subject);
	}

	private Written send(RestClient.RequestHeadersSpec<?> request, String token, String subject) {
		try {
			return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
				.header(HttpHeaders.ACCEPT, FS_JSON)
				.exchange((sent, response) -> {
					check(response.getStatusCode(), response.getHeaders(), subject, true);
					return new Written(response.getHeaders().getFirst("X-Entity-Id"),
							response.getHeaders().getLocation());
				});
		}
		catch (ResourceAccessException ex) {
			throw new FamilySearchException(Reason.UPSTREAM, "FamilySearch не ответил: " + subject
					+ ". Правка могла примениться, поэтому перед повтором перечитайте карточку.");
		}
	}

	static String requireId(String id) {
		if (id == null || !ID.matcher(id).matches()) {
			throw new FamilySearchException(Reason.NOT_FOUND,
					"Идентификатор должен быть вида KWCB-XXX, как в адресе страницы.");
		}
		return id;
	}

	/**
	 * Id факта, имени, заметки или привязки источника.
	 */
	static String requireInnerId(String id) {
		if (id == null || !INNER_ID.matcher(id).matches()) {
			throw new FamilySearchException(Reason.NOT_FOUND, "Такого id в карточке быть не может: " + id + ".");
		}
		return id;
	}

	static FamilySearchException notFound(String subject) {
		return new FamilySearchException(Reason.NOT_FOUND, "FamilySearch не нашёл: " + subject + ".");
	}

	private static FamilySearchException noAnswer() {
		return new FamilySearchException(Reason.UPSTREAM, "FamilySearch не отвечает. Попробуйте позже.");
	}

	private static void check(HttpStatusCode status, HttpHeaders headers, String subject, boolean writing) {
		String details = warnings(headers);
		switch (status.value()) {
			case 200, 201, 204 -> {
				// 204 — пустой ответ: ничего не прикреплено, не найдено или правка принята
			}
			case 301 -> throw new FamilySearchException(Reason.MERGED,
					"Этого человека объединили с другим, теперь это " + survivor(headers.getLocation()) + ".");
			case 401 -> throw new FamilySearchException(Reason.SESSION_EXPIRED,
					"Сессия FamilySearch истекла. Откройте FamilySearch в браузере или передайте новый токен "
							+ "на странице /session этого сервера.");
			case 403 -> throw new FamilySearchException(Reason.FORBIDDEN,
					"FamilySearch отказал в доступе (403): " + subject + "." + details);
			case 404 -> throw notFound(subject);
			case 410 -> throw new FamilySearchException(Reason.DELETED, "Удалено из дерева: " + subject + ".");
			case 429 -> throw new FamilySearchException(Reason.THROTTLED,
					"FamilySearch просит снизить частоту запросов (429). Подождите несколько минут.");
			default -> {
				if (writing && status.is4xxClientError()) {
					throw new FamilySearchException(Reason.REJECTED,
							"FamilySearch не принял правку (" + status.value() + "): " + subject + "." + details);
				}
				if (status.value() == 400) {
					throw notFound(subject);
				}
				throw new FamilySearchException(Reason.UPSTREAM,
						"FamilySearch ответил HTTP " + status.value() + ": " + subject + "." + details);
			}
		}
	}

	private static String warnings(HttpHeaders headers) {
		List<String> warnings = headers.getOrEmpty("Warning");
		return warnings.isEmpty() ? "" : " Причина: " + String.join("; ", warnings);
	}

	private static String survivor(URI location) {
		Matcher matcher = PERSON_IN_URL.matcher(String.valueOf(location));
		return matcher.find() ? matcher.group(1) : "другая карточка, FamilySearch не назвал какая";
	}

}
