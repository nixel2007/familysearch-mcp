package io.github.nixel2007.familysearch.client;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.nixel2007.familysearch.client.FamilySearchException.Reason;
import io.github.nixel2007.familysearch.client.Users.User;

import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import static io.github.nixel2007.familysearch.client.FamilySearchHttp.bearer;
import static io.github.nixel2007.familysearch.client.FamilySearchHttp.requireId;

/**
 * Reads and searches FamilySearch. Nearly everything comes from the documented
 * {@code /platform}; only the record search lives on the website.
 */
public class FamilySearchClient {

	private static final int DEFAULT_LIMIT = 10;

	private static final int MAX_LIMIT = 50;

	private static final int YEAR_SPREAD = 2;

	private static final List<String> ANY_STATUS = List.of("pending", "accepted", "rejected");

	private final FamilySearchHttp http;

	private final FamilySearchApi api;

	public FamilySearchClient(RestClient restClient) {
		this.http = new FamilySearchHttp(restClient);
		this.api = this.http.api();
	}

	public String currentUser(String token) {
		User user = this.http.read("current user", Users.NONE, () -> this.api.currentUser(bearer(token)))
			.users()
			.stream()
			.findFirst()
			.orElseThrow(() -> new FamilySearchException(Reason.UPSTREAM,
					"FamilySearch did not name the session owner."));
		return (user.displayName() != null) ? user.displayName() : String.valueOf(user.id());
	}

	public PersonView person(String token, String personId) {
		requireId(personId);
		String subject = "person " + personId;
		return this.http.read(subject, () -> this.api.person(bearer(token), personId))
			.person()
			.map((person) -> Gedcomx.person(personId, person))
			.orElseThrow(() -> FamilySearchHttp.notFound(subject));
	}

	public RelativesView relatives(String token, String personId) {
		requireId(personId);
		return Gedcomx.relatives(personId,
				this.http.read("family of " + personId, () -> this.api.families(bearer(token), personId)));
	}

	public AttachmentsView.Sources sources(String token, String personId) {
		requireId(personId);
		return new AttachmentsView.Sources(personId, Gedcomx
			.sources(this.http.read("sources of " + personId, () -> this.api.sources(bearer(token), personId))));
	}

	public AttachmentsView.Notes notes(String token, String personId) {
		requireId(personId);
		return new AttachmentsView.Notes(personId,
				Gedcomx.notes(this.http.read("notes of " + personId, () -> this.api.notes(bearer(token), personId))));
	}

	public AttachmentsView.Memories memories(String token, String personId) {
		requireId(personId);
		return new AttachmentsView.Memories(personId, Gedcomx
			.memories(this.http.read("memories of " + personId, () -> this.api.memories(bearer(token), personId))));
	}

	public SearchView.People searchTree(String token, SearchView.Query query) {
		Map<String, Object> parameters = commonParameters(query);
		put(parameters, "q.birthLikeDate", query.birthYear());
		put(parameters, "q.deathLikeDate", query.deathYear());
		requireConditions(parameters);
		parameters.put("count", limit(query.limit()));
		GedcomxFeed feed = this.http.read("tree search", GedcomxFeed.EMPTY,
				() -> this.api.searchTree(bearer(token), parameters));
		return new SearchView.People(feed.results(), Gedcomx.people(feed));
	}

	public MatchesView.Duplicates duplicates(String token, String personId, boolean includeResolved, Integer limit) {
		return new MatchesView.Duplicates(personId,
				Gedcomx.duplicates(matches(token, personId, "tree", includeResolved, limit)));
	}

	public MatchesView.RecordHints recordHints(String token, String personId, boolean includeResolved, Integer limit) {
		return new MatchesView.RecordHints(personId,
				Gedcomx.recordHints(matches(token, personId, "records", includeResolved, limit)));
	}

	private GedcomxFeed matches(String token, String personId, String collection, boolean includeResolved,
			Integer limit) {
		requireId(personId);
		return this.http.read("matches of " + personId, GedcomxFeed.EMPTY, () -> this.api.matches(bearer(token),
				personId, collection, limit(limit), includeResolved ? ANY_STATUS : null));
	}

	public SearchView.Places searchPlaces(String token, String name, Integer limit) {
		String plainName = (name != null) ? name.replace("\"", "").strip() : "";
		if (plainName.isEmpty()) {
			throw new IllegalArgumentException("Give the name of a place.");
		}
		return new SearchView.Places(Gedcomx.places(this.http.read("place search", GedcomxFeed.EMPTY,
				() -> this.api.searchPlaces(bearer(token), "name:\"" + plainName + "\"", limit(limit)))));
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
		GedcomxFeed feed = this.http.read("record search", GedcomxFeed.EMPTY,
				() -> this.http.site().searchRecords(bearer(token), parameters));
		return new SearchView.Records(feed.results(), Gedcomx.records(feed));
	}

	public SearchView.RecordView record(String token, String recordId) {
		requireId(recordId);
		String subject = "record " + recordId;
		GedcomxDocument document = this.http.read(subject, () -> this.api.record(bearer(token), recordId));
		if (document.persons().isEmpty()) {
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

}
