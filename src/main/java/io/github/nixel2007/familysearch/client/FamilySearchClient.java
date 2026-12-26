package io.github.nixel2007.familysearch.client;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.nixel2007.familysearch.client.FamilySearchException.Reason;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * Документированный API FamilySearch ({@code /platform}). Токен передаётся в каждый
 * вызов и в сообщения об ошибках не попадает.
 */
public class FamilySearchClient {

	private static final String FS_JSON = "application/x-fs-v1+json";

	private static final Pattern PERSON_ID = Pattern.compile("[A-Z0-9]{4}-[A-Z0-9]{3,4}");

	private static final Pattern PERSON_IN_URL = Pattern.compile("/persons/([A-Z0-9]{4}-[A-Z0-9]{3,4})(?![A-Z0-9])");

	private final RestClient restClient;

	private final JsonMapper jsonMapper = JsonMapper.builder().build();

	public FamilySearchClient(RestClient restClient) {
		this.restClient = restClient;
	}

	public String currentUser(String token) {
		JsonNode user = get(token, "/platform/users/current", "текущий пользователь").path("users").path(0);
		return user.path("displayName").asString(user.path("id").asString("неизвестно"));
	}

	public PersonView person(String token, String personId) {
		if (personId == null || !PERSON_ID.matcher(personId).matches()) {
			throw new FamilySearchException(Reason.NOT_FOUND,
					"Идентификатор человека должен быть вида KWCB-XXX, как в адресе его страницы.");
		}
		JsonNode person = get(token, "/platform/tree/persons/" + personId, "человек " + personId).path("persons")
			.path(0);
		if (person.isMissingNode()) {
			throw new FamilySearchException(Reason.NOT_FOUND, "FamilySearch не нашёл: человек " + personId + ".");
		}
		return toView(personId, person);
	}

	public RelativesView relatives(String token, String personId) {
		return null;
	}

	public AttachmentsView.Sources sources(String token, String personId) {
		return null;
	}

	public AttachmentsView.Notes notes(String token, String personId) {
		return null;
	}

	public AttachmentsView.Memories memories(String token, String personId) {
		return null;
	}

	public SearchView.People searchTree(String token, SearchView.Query query) {
		return null;
	}

	public SearchView.Places searchPlaces(String token, String name, Integer limit) {
		return null;
	}

	public SearchView.Records searchRecords(String token, SearchView.Query query) {
		return null;
	}

	public SearchView.RecordView record(String token, String recordId) {
		return null;
	}

	private JsonNode get(String token, String path, String subject) {
		try {
			return this.restClient.get()
				.uri(path)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
				.header(HttpHeaders.ACCEPT, FS_JSON)
				.exchange((request, response) -> {
					check(response.getStatusCode(), response.getHeaders(), subject);
					return this.jsonMapper.readTree(response.getBody().readAllBytes());
				});
		}
		catch (ResourceAccessException ex) {
			throw new FamilySearchException(Reason.UPSTREAM, "FamilySearch не отвечает. Попробуйте позже.");
		}
		catch (JacksonException ex) {
			throw new FamilySearchException(Reason.UPSTREAM, "FamilySearch вернул не JSON: " + subject + ".");
		}
	}

	private static void check(HttpStatusCode status, HttpHeaders headers, String subject) {
		switch (status.value()) {
			case 200 -> {
			}
			case 301 -> throw new FamilySearchException(Reason.MERGED,
					"Этого человека объединили с другим, теперь это " + survivor(headers.getLocation()) + ".");
			case 204, 400, 404 ->
				throw new FamilySearchException(Reason.NOT_FOUND, "FamilySearch не нашёл: " + subject + ".");
			case 401 -> throw new FamilySearchException(Reason.SESSION_EXPIRED,
					"Сессия FamilySearch истекла. Откройте FamilySearch в браузере или передайте новый токен "
							+ "на странице /session этого сервера.");
			case 403 -> throw new FamilySearchException(Reason.FORBIDDEN,
					"FamilySearch отказал в доступе (403): " + subject + ".");
			case 410 -> throw new FamilySearchException(Reason.DELETED, "Удалено из дерева: " + subject + ".");
			case 429 -> throw new FamilySearchException(Reason.THROTTLED,
					"FamilySearch просит снизить частоту запросов (429). Подождите несколько минут.");
			default -> throw new FamilySearchException(Reason.UPSTREAM,
					"FamilySearch ответил HTTP " + status.value() + ": " + subject + ".");
		}
	}

	private static String survivor(URI location) {
		Matcher matcher = PERSON_IN_URL.matcher(String.valueOf(location));
		return matcher.find() ? matcher.group(1) : "другая карточка, FamilySearch не назвал какая";
	}

	private static PersonView toView(String personId, JsonNode person) {
		JsonNode display = person.path("display");
		List<String> otherNames = new ArrayList<>();
		for (JsonNode name : person.path("names")) {
			String fullText = text(name.path("nameForms").path(0).path("fullText"));
			if (fullText != null && !name.path("preferred").asBoolean(false)) {
				otherNames.add(fullText);
			}
		}
		List<PersonView.FactView> facts = new ArrayList<>();
		for (JsonNode fact : person.path("facts")) {
			facts.add(new PersonView.FactView(text(fact.path("id")), shortType(text(fact.path("type"))),
					text(fact.path("value")), text(fact.path("date").path("original")),
					text(fact.path("place").path("original"))));
		}
		String id = person.path("id").asString(personId);
		return new PersonView(id, text(display.path("name")), text(display.path("gender")),
				person.path("living").asBoolean(false), text(display.path("lifespan")), otherNames, facts,
				"https://www.familysearch.org/tree/person/details/" + id);
	}

	private static String text(JsonNode node) {
		return node.isMissingNode() || node.isNull() ? null : node.asString();
	}

	private static String shortType(String type) {
		if (type == null) {
			return null;
		}
		return type.startsWith("data:,") ? decode(type.substring("data:,".length()))
				: type.substring(type.lastIndexOf('/') + 1);
	}

	/**
	 * Свои названия фактов FamilySearch отдаёт в URL-кодировке, но изредка и как есть.
	 */
	private static String decode(String value) {
		try {
			return URLDecoder.decode(value, StandardCharsets.UTF_8);
		}
		catch (IllegalArgumentException ex) {
			return value;
		}
	}

}
