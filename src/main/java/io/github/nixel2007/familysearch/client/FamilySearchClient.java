package io.github.nixel2007.familysearch.client;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import io.github.nixel2007.familysearch.client.FamilySearchException.Reason;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * API FamilySearch. Почти всё берётся из документированного {@code /platform}, и только
 * поиск записей живёт на сайте. Токен передаётся в каждый вызов и в сообщения об ошибках
 * не попадает.
 */
public class FamilySearchClient {

	private static final String FS_JSON = "application/x-fs-v1+json";

	private static final String ATOM_JSON = "application/x-gedcomx-atom+json";

	private static final String RECORD_SEARCH = "https://www.familysearch.org/service/search/hr/v2/personas";

	private static final int DEFAULT_LIMIT = 10;

	private static final int MAX_LIMIT = 50;

	private static final int BIRTH_SPREAD = 2;

	private static final Pattern ID = Pattern.compile("[A-Z0-9]{4}-[A-Z0-9]{3,4}");

	private static final Pattern PERSON_IN_URL = Pattern.compile("/persons/([A-Z0-9]{4}-[A-Z0-9]{3,4})(?![A-Z0-9])");

	private final RestClient restClient;

	private final JsonMapper jsonMapper = JsonMapper.builder().build();

	public FamilySearchClient(RestClient restClient) {
		this.restClient = restClient;
	}

	public String currentUser(String token) {
		JsonNode user = get(token, "/platform/users/current", "текущий пользователь").path("users").path(0);
		if (user.isMissingNode()) {
			throw new FamilySearchException(Reason.UPSTREAM, "FamilySearch не назвал владельца сессии.");
		}
		return user.path("displayName").asString(user.path("id").asString("неизвестно"));
	}

	public PersonView person(String token, String personId) {
		String subject = "человек " + personId;
		JsonNode person = get(token, personPath(personId, ""), subject).path("persons").path(0);
		if (person.isMissingNode()) {
			throw notFound(subject);
		}
		return Gedcomx.person(personId, person);
	}

	public RelativesView relatives(String token, String personId) {
		return Gedcomx.relatives(personId, get(token, personPath(personId, "/families"), "семья " + personId));
	}

	public AttachmentsView.Sources sources(String token, String personId) {
		return new AttachmentsView.Sources(personId,
				Gedcomx.sources(get(token, personPath(personId, "/sources"), "источники " + personId)));
	}

	public AttachmentsView.Notes notes(String token, String personId) {
		return new AttachmentsView.Notes(personId,
				Gedcomx.notes(get(token, personPath(personId, "/notes"), "заметки " + personId)));
	}

	public AttachmentsView.Memories memories(String token, String personId) {
		return new AttachmentsView.Memories(personId,
				Gedcomx.memories(get(token, personPath(personId, "/memories"), "воспоминания " + personId)));
	}

	public SearchView.People searchTree(String token, SearchView.Query query) {
		Map<String, Object> parameters = commonParameters(query);
		put(parameters, "q.birthLikeDate", query.birthYear());
		put(parameters, "q.deathLikeDate", query.deathYear());
		requireConditions(parameters);
		parameters.put("count", limit(query.limit()));
		JsonNode feed = get(token, "/platform/tree/search", parameters, ATOM_JSON, "поиск по дереву");
		return new SearchView.People(feed.path("results").asLong(0), Gedcomx.people(feed));
	}

	public SearchView.Places searchPlaces(String token, String name, Integer limit) {
		String plainName = (name != null) ? name.replace("\"", "").strip() : "";
		if (plainName.isEmpty()) {
			throw new IllegalArgumentException("Укажите название места.");
		}
		Map<String, Object> parameters = new LinkedHashMap<>();
		parameters.put("q", "name:\"" + plainName + "\"");
		parameters.put("count", limit(limit));
		return new SearchView.Places(
				Gedcomx.places(get(token, "/platform/places/search", parameters, ATOM_JSON, "поиск мест")));
	}

	public SearchView.Records searchRecords(String token, SearchView.Query query) {
		Map<String, Object> parameters = commonParameters(query);
		if (query.birthYear() != null) {
			parameters.put("q.birthLikeDate.from", query.birthYear() - BIRTH_SPREAD);
			parameters.put("q.birthLikeDate.to", query.birthYear() + BIRTH_SPREAD);
		}
		if (query.deathYear() != null) {
			parameters.put("q.deathLikeDate.from", query.deathYear() - BIRTH_SPREAD);
			parameters.put("q.deathLikeDate.to", query.deathYear() + BIRTH_SPREAD);
		}
		requireConditions(parameters);
		put(parameters, "f.collectionId", query.collectionId());
		parameters.put("count", limit(query.limit()));
		JsonNode feed = get(token, RECORD_SEARCH, parameters, "application/json", "поиск записей");
		return new SearchView.Records(feed.path("results").asLong(0), Gedcomx.records(feed));
	}

	public SearchView.RecordView record(String token, String recordId) {
		String subject = "запись " + recordId;
		JsonNode document = get(token, "/platform/records/personas/" + requireId(recordId), subject);
		if (document.path("persons").isEmpty()) {
			throw notFound(subject);
		}
		return Gedcomx.record(recordId, document);
	}

	private static Map<String, Object> commonParameters(SearchView.Query query) {
		Map<String, Object> parameters = new LinkedHashMap<>();
		put(parameters, "q.givenName", query.givenName());
		put(parameters, "q.surname", query.surname());
		put(parameters, "q.sex", query.sex());
		put(parameters, "q.birthLikePlace", query.birthPlace());
		put(parameters, "q.deathLikePlace", query.deathPlace());
		putRelative(parameters, "father", query.father());
		putRelative(parameters, "mother", query.mother());
		putRelative(parameters, "spouse", query.spouse());
		return parameters;
	}

	/**
	 * Последнее слово считается фамилией, одиночное — именем: отцов в метриках часто
	 * называют без фамилии.
	 */
	private static void putRelative(Map<String, Object> parameters, String role, String fullName) {
		if (!StringUtils.hasText(fullName)) {
			return;
		}
		String name = fullName.strip();
		int lastSpace = name.lastIndexOf(' ');
		put(parameters, "q." + role + "GivenName", (lastSpace > 0) ? name.substring(0, lastSpace) : name);
		put(parameters, "q." + role + "Surname", (lastSpace > 0) ? name.substring(lastSpace + 1) : null);
	}

	private static void put(Map<String, Object> parameters, String name, Object value) {
		if (value != null && StringUtils.hasText(value.toString())) {
			parameters.put(name, value);
		}
	}

	private static void requireConditions(Map<String, Object> parameters) {
		if (parameters.isEmpty()) {
			throw new IllegalArgumentException("Укажите хотя бы одно условие поиска: имя, фамилию, год или место.");
		}
	}

	private static int limit(Integer requested) {
		return (requested != null) ? Math.clamp(requested, 1, MAX_LIMIT) : DEFAULT_LIMIT;
	}

	private static String personPath(String personId, String suffix) {
		return "/platform/tree/persons/" + requireId(personId) + suffix;
	}

	private static String requireId(String id) {
		if (id == null || !ID.matcher(id).matches()) {
			throw new FamilySearchException(Reason.NOT_FOUND,
					"Идентификатор должен быть вида KWCB-XXX, как в адресе страницы.");
		}
		return id;
	}

	private JsonNode get(String token, String path, String subject) {
		return get(token, path, Map.of(), FS_JSON, subject);
	}

	private JsonNode get(String token, String path, Map<String, Object> parameters, String accept, String subject) {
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
			case 200, 204 -> {
				// 204 — пустой ответ: ничего не прикреплено или не найдено
			}
			case 301 -> throw new FamilySearchException(Reason.MERGED,
					"Этого человека объединили с другим, теперь это " + survivor(headers.getLocation()) + ".");
			case 400, 404 -> throw notFound(subject);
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

	private static FamilySearchException notFound(String subject) {
		return new FamilySearchException(Reason.NOT_FOUND, "FamilySearch не нашёл: " + subject + ".");
	}

	private static String survivor(URI location) {
		Matcher matcher = PERSON_IN_URL.matcher(String.valueOf(location));
		return matcher.find() ? matcher.group(1) : "другая карточка, FamilySearch не назвал какая";
	}

}
