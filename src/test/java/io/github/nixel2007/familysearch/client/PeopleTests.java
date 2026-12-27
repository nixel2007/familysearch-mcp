package io.github.nixel2007.familysearch.client;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.IntStream;

import io.github.nixel2007.familysearch.client.FamilySearchException.Reason;
import io.github.nixel2007.familysearch.client.PeopleSourcesView.Attached;
import io.github.nixel2007.familysearch.client.PeopleSourcesView.Description;
import io.github.nixel2007.familysearch.client.PeopleSourcesView.PersonSources;
import io.github.nixel2007.familysearch.client.PeopleView.Card;
import io.github.nixel2007.familysearch.client.PeopleView.Child;
import io.github.nixel2007.familysearch.client.PeopleView.Failure;
import io.github.nixel2007.familysearch.client.PeopleView.Parents;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class PeopleTests {

	private static final String PERSONS = "https://api.familysearch.org/platform/tree/persons";

	private final List<Duration> pauses = Collections.synchronizedList(new ArrayList<>());

	private MockRestServiceServer familySearch;

	private RestClient restClient;

	private FamilySearchPeople people;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder().baseUrl("https://api.familysearch.org");
		this.familySearch = MockRestServiceServer.bindTo(builder).ignoreExpectOrder(true).build();
		this.restClient = builder.build();
		this.people = new FamilySearchPeople(this.restClient, 1, this.pauses::add);
	}

	@AfterEach
	void everyExpectedCallIsMade() {
		this.familySearch.verify();
	}

	@Test
	void readsPeopleInRequestedOrderWithoutRepeats() {
		answer("?pids=TEST-BBB,TEST-AAA", people("TEST-AAA", "TEST-BBB"));

		PeopleView view = this.people.read("token-1", List.of("TEST-BBB", "TEST-AAA", "TEST-BBB"), false);

		assertThat(view.people()).extracting(Card::id).containsExactly("TEST-BBB", "TEST-AAA");
		assertThat(view.failed()).isEmpty();
		Card card = view.people().getLast();
		assertThat(card.names()).singleElement()
			.satisfies((name) -> assertThat(name.fullText()).isEqualTo("Имя TEST-AAA"));
		assertThat(card.facts()).singleElement()
			.satisfies((fact) -> assertThat(fact.dateFormal()).isEqualTo("A+1823"));
		assertThat(card.parents()).as("not asked for").isNull();
		assertThat(card.spouses()).isNull();
		assertThat(card.children()).isNull();
	}

	@Test
	void readsRelativesByIdOnly() {
		answer("?pids=TEST-AAA", people("TEST-AAA"));
		answer("/TEST-AAA/families", """
				{"relationships": [
				  {"id": "CPL1-AAA", "type": "http://gedcomx.org/Couple", "person1": {"resourceId": "TEST-AAA"},
				   "person2": {"resourceId": "WIFE-111"}, "facts": [{"id": "m-1", "type": "http://gedcomx.org/Marriage",
				   "date": {"original": "1843", "formal": "+1843-01-29"}}]},
				  {"id": "CPL2-AAA", "type": "http://gedcomx.org/Couple", "person1": {"resourceId": "WIFE-222"},
				   "person2": {"resourceId": "TEST-AAA"}}],
				 "childAndParentsRelationships": [
				  {"id": "PAR1-AAA", "child": {"resourceId": "TEST-AAA"}, "parent1": {"resourceId": "FATH-111"},
				   "parent1Facts": [{"type": "http://gedcomx.org/AdoptiveParent"}]},
				  {"id": "CHD1-AAA", "child": {"resourceId": "KIDD-111"}, "parent1": {"resourceId": "TEST-AAA"},
				   "parent2": {"resourceId": "WIFE-111"}},
				  {"id": "CHD2-AAA", "child": {"resourceId": "KIDD-222"}, "parent1": {"resourceId": "WIFE-222"},
				   "parent2": {"resourceId": "TEST-AAA"}},
				  {"id": "CHD3-AAA", "child": {"resourceId": "KIDD-333"}, "parent1": {"resourceId": "TEST-AAA"}}]}
				""");

		Card card = this.people.read("token-1", List.of("TEST-AAA"), true).people().getFirst();

		assertThat(card.parents()).containsExactly(new Parents("PAR1-AAA", "FATH-111", "AdoptiveParent", null, null));
		assertThat(card.children()).containsExactly(new Child("CHD1-AAA", "KIDD-111", "WIFE-111"),
				new Child("CHD2-AAA", "KIDD-222", "WIFE-222"), new Child("CHD3-AAA", "KIDD-333", null));
		assertThat(card.spouses()).extracting(PeopleView.Spouse::spouseId).containsExactly("WIFE-111", "WIFE-222");
		assertThat(card.spouses().getFirst().facts()).singleElement()
			.satisfies((marriage) -> assertThat(marriage.dateFormal()).isEqualTo("+1843-01-29"));
	}

	@Test
	void peopleMissingFromListAreReadOneByOne() {
		answer("?pids=TEST-AAA,GONE-111,DELE-111,MERG-111", people("TEST-AAA"));
		answer("/GONE-111", withStatus(HttpStatus.NOT_FOUND));
		answer("/DELE-111", withStatus(HttpStatus.GONE));
		answer("/MERG-111", withStatus(HttpStatus.MOVED_PERMANENTLY).header(HttpHeaders.LOCATION, PERSONS + "/LIVE-111"));
		answer("/LIVE-111", people("LIVE-111"));

		PeopleView view = this.people.read("token-1", List.of("TEST-AAA", "GONE-111", "DELE-111", "MERG-111", "bad id"),
				false);

		assertThat(view.people()).extracting(Card::id).containsExactly("TEST-AAA", "LIVE-111");
		assertThat(view.people()).extracting(Card::requestedId).containsExactly("TEST-AAA", "MERG-111");
		assertThat(view.failed()).containsExactly(new Failure("GONE-111", Reason.NOT_FOUND),
				new Failure("DELE-111", Reason.DELETED), new Failure("bad id", Reason.NOT_FOUND));
	}

	@Test
	void oneBadPersonDoesNotFailTheList() {
		answer("?pids=TEST-AAA,DELE-111", withStatus(HttpStatus.GONE));
		answer("/TEST-AAA", people("TEST-AAA"));
		answer("/DELE-111", withStatus(HttpStatus.GONE));

		PeopleView view = this.people.read("token-1", List.of("TEST-AAA", "DELE-111"), false);

		assertThat(view.people()).extracting(Card::id).containsExactly("TEST-AAA");
		assertThat(view.failed()).containsExactly(new Failure("DELE-111", Reason.DELETED));
	}

	@Test
	void personWithUnreadRelativesIsNotPassedOffAsAlone() {
		answer("?pids=TEST-AAA,TEST-BBB", people("TEST-AAA", "TEST-BBB"));
		answer("/TEST-AAA/families", withServerError());
		answer("/TEST-BBB/families", withNoContent());

		PeopleView view = this.people.read("token-1", List.of("TEST-AAA", "TEST-BBB"), true);

		assertThat(view.failed()).containsExactly(new Failure("TEST-AAA", Reason.UPSTREAM));
		assertThat(view.people()).singleElement().satisfies((card) -> assertThat(card.children()).isEmpty());
	}

	@Test
	void waitsWhenAskedToSlowDown() {
		answer("?pids=TEST-AAA", withStatus(HttpStatus.TOO_MANY_REQUESTS).header(HttpHeaders.RETRY_AFTER, "3"));
		answer("?pids=TEST-AAA", people("TEST-AAA"));

		assertThat(this.people.read("token-1", List.of("TEST-AAA"), false).people()).hasSize(1);
		assertThat(this.pauses).containsExactly(Duration.ofSeconds(3));
	}

	@Test
	void keepsWhatWasReadWhenWaitIsTooLong() {
		answer("?pids=TEST-AAA,TEST-BBB,TEST-CCC", people("TEST-AAA", "TEST-BBB", "TEST-CCC"));
		answer("/TEST-AAA/families", withNoContent());
		answer("/TEST-BBB/families",
				withStatus(HttpStatus.TOO_MANY_REQUESTS).header(HttpHeaders.RETRY_AFTER, "600"));

		PeopleView view = this.people.read("token-1", List.of("TEST-AAA", "TEST-BBB", "TEST-CCC"), true);

		assertThat(view.people()).extracting(Card::id).containsExactly("TEST-AAA");
		assertThat(view.failed()).containsExactly(new Failure("TEST-BBB", Reason.THROTTLED),
				new Failure("TEST-CCC", Reason.THROTTLED));
		assertThat(this.pauses).isEmpty();
	}

	@Test
	void expiredSessionFailsTheWholeCall() {
		answer("?pids=TEST-AAA", people("TEST-AAA"));
		answer("/TEST-AAA/families", withStatus(HttpStatus.UNAUTHORIZED));

		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.people.read("token-1", List.of("TEST-AAA"), true))
			.satisfies((ex) -> assertThat(ex.reason()).isEqualTo(Reason.SESSION_EXPIRED));
	}

	@Test
	void readsFamiliesInParallel() {
		List<String> ids = IntStream.range(100, 140).mapToObj((number) -> "TEST-" + number).toList();
		answer("?pids=" + String.join(",", ids), people(ids.toArray(String[]::new)));
		ids.forEach((id) -> answer("/" + id + "/families", withNoContent()));

		PeopleView view = new FamilySearchPeople(this.restClient, 4, this.pauses::add).read("token-1", ids, true);

		assertThat(view.people()).extracting(Card::id).containsExactlyElementsOf(ids);
	}

	@Test
	void takesFromOneToHundredPeople() {
		List<String> tooMany = IntStream.range(100, 201).mapToObj((number) -> "TEST-" + number).toList();

		assertThatIllegalArgumentException().isThrownBy(() -> this.people.read("token-1", List.of(), true));
		assertThatIllegalArgumentException().isThrownBy(() -> this.people.read("token-1", null, true));
		assertThatIllegalArgumentException().isThrownBy(() -> this.people.read("token-1", tooMany, true))
			.withMessageContaining("100");
	}

	@Test
	void describesSourceOfSeveralPeopleOnce() {
		answer("?pids=TEST-AAA,TEST-BBB,TEST-CCC", people("TEST-AAA", "TEST-BBB", "TEST-CCC"));
		answer("/TEST-AAA/sources", sources("TEST-AAA", "SRC1-AAA"));
		answer("/TEST-BBB/sources", sources("TEST-BBB", "SRC1-AAA"));
		answer("/TEST-CCC/sources", withNoContent());

		PeopleSourcesView view = this.people.sources("token-1", List.of("TEST-AAA", "TEST-BBB", "TEST-CCC"), false);

		assertThat(view.people()).containsExactly(
				new PersonSources("TEST-AAA", "TEST-AAA",
						List.of(new Attached("ref-TEST-AAA", "SRC1-AAA", List.of("Name", "f-2")))),
				new PersonSources("TEST-BBB", "TEST-BBB",
						List.of(new Attached("ref-TEST-BBB", "SRC1-AAA", List.of("Name", "f-2")))),
				new PersonSources("TEST-CCC", "TEST-CCC", List.of()));
		assertThat(view.sources()).extracting(Description::descriptionId).containsExactly("SRC1-AAA");
		assertThat(view.failed()).isEmpty();
	}

	@Test
	void tellsWhenAndWhoseRecordItIsAndLeavesOutRepetitiveCitation() {
		String citation = "\"Книги, 1722-1936\", FamilySearch (https://example.org/1 : Fri Oct 25 19:25:42 UTC 2024), "
				+ "Лев Толстой in entry for Илья, 23 May 1866.";
		answer("?pids=TEST-AAA", people("TEST-AAA"));
		answer("/TEST-AAA/sources", sources("TEST-AAA", "SRC1-AAA"));
		answer("?pids=TEST-AAA", people("TEST-AAA"));
		answer("/TEST-AAA/sources", sources("TEST-AAA", "SRC1-AAA"));

		assertThat(this.people.sources("token-1", List.of("TEST-AAA"), false).sources())
			.containsExactly(new Description("SRC1-AAA", "Лев Толстой", "https://example.org/1", "+1866-05-23",
					"Тульская губерния", "Илья", null, null));
		assertThat(this.people.sources("token-1", List.of("TEST-AAA"), true).sources()).singleElement()
			.satisfies((source) -> assertThat(source.citation()).isEqualTo(citation));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = { "Илья, 23 May 1866. | Илья", "Child, May 23, 1866. | Child",
			"John Smith, Jr, 1866. | John Smith, Jr", "John R. Miller. | John R. Miller",
			"Anna, 1866-1867. | Anna" })
	void takesOnlyTheNameFromCitation(String ending, String name) {
		answer("?pids=TEST-AAA", people("TEST-AAA"));
		answer("/TEST-AAA/sources", """
				{"persons": [{"id": "TEST-AAA", "sources": [{"id": "ref-1", "descriptionId": "SRC2-AAA"}]}],
				 "sourceDescriptions": [{"id": "SRC2-AAA", "citations": [{"value": "Parent in entry for %s"}]}]}
				""".formatted(ending));

		assertThat(this.people.sources("token-1", List.of("TEST-AAA"), false).sources()).singleElement()
			.satisfies((source) -> assertThat(source.entryFor()).isEqualTo(name));
	}

	@Test
	void citationWrittenByPersonIsAlwaysKept() {
		answer("?pids=TEST-AAA", people("TEST-AAA"));
		answer("/TEST-AAA/sources", """
				{"persons": [{"id": "TEST-AAA", "sources": [{"id": "ref-1", "descriptionId": "SRC2-AAA"}]}],
				 "sourceDescriptions": [{"id": "SRC2-AAA", "resourceType": "DEFAULT", "titles": [{"value": "Ревизия"}],
				   "citations": [{"value": "ГАТО ф. 3"}], "notes": [{"text": "лист 12"}]}]}
				""");

		assertThat(this.people.sources("token-1", List.of("TEST-AAA"), false).sources())
			.containsExactly(new Description("SRC2-AAA", "Ревизия", null, null, null, null, "ГАТО ф. 3", "лист 12"));
	}

	@Test
	void everyPersonWithoutReadSourcesIsNamedAsFailed() {
		answer("?pids=TEST-AAA,TEST-BBB,MERG-111,DELE-111", people("TEST-AAA", "TEST-BBB"));
		answer("/MERG-111", withStatus(HttpStatus.MOVED_PERMANENTLY).header(HttpHeaders.LOCATION, PERSONS + "/LIVE-111"));
		answer("/LIVE-111", people("LIVE-111"));
		answer("/DELE-111", withStatus(HttpStatus.GONE));
		answer("/TEST-AAA/sources", withServerError());
		answer("/TEST-BBB/sources", sources("TEST-BBB", "SRC1-AAA"));
		answer("/LIVE-111/sources", withNoContent());

		PeopleSourcesView view = this.people.sources("token-1",
				List.of("TEST-AAA", "TEST-BBB", "MERG-111", "DELE-111"), false);

		assertThat(view.people()).extracting(PersonSources::id).containsExactly("TEST-BBB", "LIVE-111");
		assertThat(view.people()).extracting(PersonSources::requestedId).containsExactly("TEST-BBB", "MERG-111");
		assertThat(view.failed()).containsExactly(new Failure("TEST-AAA", Reason.UPSTREAM),
				new Failure("DELE-111", Reason.DELETED));
	}

	@Test
	void sourcesAlsoTakeFromOneToHundredPeople() {
		assertThatIllegalArgumentException().isThrownBy(() -> this.people.sources("token-1", List.of(), false));
	}

	private static String sources(String personId, String sourceId) {
		return """
				{"persons": [{"id": "%1$s", "sources": [{"id": "ref-%1$s", "descriptionId": "%2$s",
				   "tags": [{"resource": "http://gedcomx.org/Name"}, {"conclusionId": "f-2"}]}]}],
				 "sourceDescriptions": [{"id": "%2$s", "resourceType": "FSREADONLY", "about": "https://example.org/1",
				   "titles": [{"value": "Лев Толстой"}],
				   "coverage": [{"temporal": {"original": "23 May 1866", "formal": "+1866-05-23"},
				     "spatial": {"original": "Тульская губерния"}}],
				   "citations": [{"value": "\\"Книги, 1722-1936\\", <i>FamilySearch</i> (https://example.org/1 : \
				Fri Oct 25 19:25:42 UTC 2024), Лев Толстой in entry for Илья, 23 May 1866."}]}]}
				""".formatted(personId, sourceId);
	}

	private void answer(String path, String body) {
		answer(path, withSuccess(body, MediaType.APPLICATION_JSON));
	}

	private void answer(String path, ResponseCreator response) {
		this.familySearch.expect(requestTo(PERSONS + path.replace(",", "%2C"))).andRespond(response);
	}

	private static String people(String... ids) {
		List<String> persons = new ArrayList<>();
		for (String id : ids) {
			persons.add("""
					{"id": "%1$s", "living": false, "display": {"gender": "Male"},
					 "names": [{"id": "n-1", "nameForms": [{"fullText": "Имя %1$s"}]}],
					 "facts": [{"id": "f-1", "type": "http://gedcomx.org/Birth",
					  "date": {"original": "около 1823", "formal": "A+1823"}}]}
					""".formatted(id));
		}
		return "{\"persons\": [" + String.join(",", persons) + "]}";
	}

}
