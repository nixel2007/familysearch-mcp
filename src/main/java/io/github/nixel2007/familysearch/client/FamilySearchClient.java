package io.github.nixel2007.familysearch.client;

import java.util.LinkedHashMap;
import java.util.Map;

import io.github.nixel2007.familysearch.client.FamilySearchException.Reason;
import tools.jackson.databind.JsonNode;

import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

/**
 * Reads and searches FamilySearch. Nearly everything comes from the documented
 * {@code /platform}; only the record search lives on the website.
 */
public class FamilySearchClient {

	private static final String ATOM_JSON = "application/x-gedcomx-atom+json";

	private static final String RECORD_SEARCH = "https://www.familysearch.org/service/search/hr/v2/personas";

	private static final int DEFAULT_LIMIT = 10;

	private static final int MAX_LIMIT = 50;

	private static final int YEAR_SPREAD = 2;

	private final FamilySearchHttp http;

	public FamilySearchClient(RestClient restClient) {
		this.http = new FamilySearchHttp(restClient);
	}

	public String currentUser(String token) {
		JsonNode user = this.http.get(token, "/platform/users/current", "current user").path("users").path(0);
		if (user.isMissingNode()) {
			throw new FamilySearchException(Reason.UPSTREAM, "FamilySearch did not name the session owner.");
		}
		return user.path("displayName").asString(user.path("id").asString("unknown"));
	}

	public PersonView person(String token, String personId) {
		String subject = "person " + personId;
		JsonNode person = this.http.get(token, personPath(personId, ""), subject).path("persons").path(0);
		if (person.isMissingNode()) {
			throw FamilySearchHttp.notFound(subject);
		}
		return Gedcomx.person(personId, person);
	}

	public RelativesView relatives(String token, String personId) {
		return Gedcomx.relatives(personId,
				this.http.get(token, personPath(personId, "/families"), "family of " + personId));
	}

	public AttachmentsView.Sources sources(String token, String personId) {
		return new AttachmentsView.Sources(personId,
				Gedcomx.sources(this.http.get(token, personPath(personId, "/sources"), "sources of " + personId)));
	}

	public AttachmentsView.Notes notes(String token, String personId) {
		return new AttachmentsView.Notes(personId,
				Gedcomx.notes(this.http.get(token, personPath(personId, "/notes"), "notes of " + personId)));
	}

	public AttachmentsView.Memories memories(String token, String personId) {
		return new AttachmentsView.Memories(personId, Gedcomx
			.memories(this.http.get(token, personPath(personId, "/memories"), "memories of " + personId)));
	}

	public SearchView.People searchTree(String token, SearchView.Query query) {
		Map<String, Object> parameters = commonParameters(query);
		put(parameters, "q.birthLikeDate", query.birthYear());
		put(parameters, "q.deathLikeDate", query.deathYear());
		requireConditions(parameters);
		parameters.put("count", limit(query.limit()));
		JsonNode feed = this.http.get(token, "/platform/tree/search", parameters, ATOM_JSON, "tree search");
		return new SearchView.People(feed.path("results").asLong(0), Gedcomx.people(feed));
	}

	public SearchView.Places searchPlaces(String token, String name, Integer limit) {
		String plainName = (name != null) ? name.replace("\"", "").strip() : "";
		if (plainName.isEmpty()) {
			throw new IllegalArgumentException("Give the name of a place.");
		}
		Map<String, Object> parameters = new LinkedHashMap<>();
		parameters.put("q", "name:\"" + plainName + "\"");
		parameters.put("count", limit(limit));
		return new SearchView.Places(Gedcomx
			.places(this.http.get(token, "/platform/places/search", parameters, ATOM_JSON, "place search")));
	}

	public SearchView.Records searchRecords(String token, SearchView.Query query) {
		Map<String, Object> parameters = commonParameters(query);
		if (query.birthYear() != null) {
			parameters.put("q.birthLikeDate.from", query.birthYear() - YEAR_SPREAD);
			parameters.put("q.birthLikeDate.to", query.birthYear() + YEAR_SPREAD);
		}
		if (query.deathYear() != null) {
			parameters.put("q.deathLikeDate.from", query.deathYear() - YEAR_SPREAD);
			parameters.put("q.deathLikeDate.to", query.deathYear() + YEAR_SPREAD);
		}
		requireConditions(parameters);
		put(parameters, "f.collectionId", query.collectionId());
		// Without this a matching place alone is enough and strangers come out on top
		parameters.put("m.queryRequireDefault", "on");
		parameters.put("count", limit(query.limit()));
		JsonNode feed = this.http.get(token, RECORD_SEARCH, parameters, "application/json", "record search");
		return new SearchView.Records(feed.path("results").asLong(0), Gedcomx.records(feed));
	}

	public SearchView.RecordView record(String token, String recordId) {
		String subject = "record " + recordId;
		JsonNode document = this.http.get(token,
				"/platform/records/personas/" + FamilySearchHttp.requireId(recordId), subject);
		if (document.path("persons").isEmpty()) {
			throw FamilySearchHttp.notFound(subject);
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
	 * The last word is taken as the surname and a single word as the given name: church
	 * books often name a father without a surname.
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
			throw new IllegalArgumentException(
					"Give at least one search condition: a given name, surname, year, place or relative.");
		}
	}

	private static int limit(Integer requested) {
		return (requested != null) ? Math.clamp(requested, 1, MAX_LIMIT) : DEFAULT_LIMIT;
	}

	private static String personPath(String personId, String suffix) {
		return "/platform/tree/persons/" + FamilySearchHttp.requireId(personId) + suffix;
	}

}
