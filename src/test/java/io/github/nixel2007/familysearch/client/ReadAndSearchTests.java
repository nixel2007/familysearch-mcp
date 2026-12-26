package io.github.nixel2007.familysearch.client;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

import io.github.nixel2007.familysearch.client.AttachmentsView.MemoryView;
import io.github.nixel2007.familysearch.client.AttachmentsView.NoteView;
import io.github.nixel2007.familysearch.client.AttachmentsView.SourceView;
import io.github.nixel2007.familysearch.client.FamilySearchException.Reason;
import io.github.nixel2007.familysearch.client.PersonView.FactView;
import io.github.nixel2007.familysearch.client.RelativesView.ParentsView;
import io.github.nixel2007.familysearch.client.RelativesView.RelativeView;
import io.github.nixel2007.familysearch.client.RelativesView.SpouseView;
import io.github.nixel2007.familysearch.client.SearchView.PersonHit;
import io.github.nixel2007.familysearch.client.SearchView.PlaceHit;
import io.github.nixel2007.familysearch.client.SearchView.Query;
import io.github.nixel2007.familysearch.client.SearchView.RecordHit;
import io.github.nixel2007.familysearch.client.SearchView.RecordPerson;
import io.github.nixel2007.familysearch.client.SearchView.RecordView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.RequestMatcher;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ReadAndSearchTests {

	private static final String TREE = "https://api.familysearch.org/platform/tree/persons/ME11-AAA";

	private MockRestServiceServer familySearch;

	private FamilySearchClient client;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder().baseUrl("https://api.familysearch.org");
		this.familySearch = MockRestServiceServer.bindTo(builder).build();
		this.client = new FamilySearchClient(builder.build());
	}

	@Test
	void sortsFamilyIntoParentsSpousesChildrenAndSiblings() {
		answer(TREE + "/families", """
				{"persons": [
				  {"id": "ME11-AAA", "living": false, "display": {"name": "Иван", "gender": "Male", "lifespan": "1907-1970"}},
				  {"id": "FA11-AAA", "living": false, "display": {"name": "Тимофей", "gender": "Male", "lifespan": "1879-"}},
				  {"id": "WF11-AAA", "living": false, "display": {"name": "Клавдия", "gender": "Female", "lifespan": "1913-"}},
				  {"id": "SN11-AAA", "living": false, "display": {"name": "Вячеслав", "gender": "Male", "lifespan": "1936-"}},
				  {"id": "BR11-AAA", "living": false, "display": {"name": "Григорий", "gender": "Male", "lifespan": "1918-"}}],
				 "relationships": [
				  {"id": "CPL1-AAA", "type": "http://gedcomx.org/Couple",
				   "person1": {"resourceId": "ME11-AAA"}, "person2": {"resourceId": "WF11-AAA"},
				   "facts": [{"id": "m-1", "type": "http://gedcomx.org/Marriage", "date": {"original": "9 октября 1935"}}]}],
				 "childAndParentsRelationships": [
				  {"id": "REL1-AAA", "child": {"resourceId": "ME11-AAA"}, "parent1": {"resourceId": "FA11-AAA"},
				   "parent1Facts": [{"type": "http://gedcomx.org/BiologicalParent"}]},
				  {"id": "REL2-AAA", "child": {"resourceId": "SN11-AAA"}, "parent1": {"resourceId": "ME11-AAA"},
				   "parent2": {"resourceId": "WF11-AAA"}},
				  {"id": "REL3-AAA", "child": {"resourceId": "BR11-AAA"}, "parent1": {"resourceId": "FA11-AAA"}},
				  {"id": "REL4-AAA", "child": {"resourceId": "FA11-AAA"}, "parent1": {"resourceId": "GF11-AAA"}}]}
				""");

		RelativesView family = this.client.relatives("token-1", "ME11-AAA");

		RelativeView me = new RelativeView("ME11-AAA", "Иван", "Male", "1907-1970", false);
		RelativeView father = new RelativeView("FA11-AAA", "Тимофей", "Male", "1879-", false);
		RelativeView wife = new RelativeView("WF11-AAA", "Клавдия", "Female", "1913-", false);
		RelativeView son = new RelativeView("SN11-AAA", "Вячеслав", "Male", "1936-", false);
		RelativeView brother = new RelativeView("BR11-AAA", "Григорий", "Male", "1918-", false);
		assertThat(family).isEqualTo(new RelativesView("ME11-AAA",
				List.of(new ParentsView("REL1-AAA", me, father, "BiologicalParent", null, null)),
				List.of(new SpouseView("CPL1-AAA", wife,
						List.of(new FactView("m-1", "Marriage", null, "9 октября 1935", null, null)))),
				List.of(new ParentsView("REL2-AAA", son, me, null, wife, null)),
				List.of(new ParentsView("REL3-AAA", brother, father, null, null, null))));
	}

	@Test
	void joinsSourceReferencesWithDescriptions() {
		answer(TREE + "/sources", """
				{"persons": [{"id": "ME11-AAA", "sources": [
				   {"id": "ref-1", "description": "#SRC1-AAA", "descriptionId": "SRC1-AAA",
				    "tags": [{"resource": "http://gedcomx.org/Name"}, {"resource": "http://gedcomx.org/Birth"}]}]}],
				 "sourceDescriptions": [{"id": "SRC1-AAA", "about": "https://example.org/scan",
				   "titles": [{"value": "Метрическая книга 1907"}], "citations": [{"value": "ГАТО ф. 3"}],
				   "notes": [{"text": "запись 12"}]}]}
				""");

		assertThat(this.client.sources("token-1", "ME11-AAA").sources()).containsExactly(new SourceView("ref-1",
				"SRC1-AAA", "Метрическая книга 1907", "https://example.org/scan", "ГАТО ф. 3", "запись 12",
				List.of("Name", "Birth")));
	}

	@Test
	void readsNotesAndMemories() {
		answer(TREE + "/notes", """
				{"persons": [{"id": "ME11-AAA", "notes": [{"id": "n-1", "subject": "Работа", "text": "Патронный завод"}]}]}
				""");
		answer(TREE + "/memories", """
				{"sourceDescriptions": [{"id": "77", "about": "https://example.org/photo.jpg", "mediaType": "image/jpeg",
				  "titles": [{"value": "Фото"}]}]}
				""");

		assertThat(this.client.notes("token-1", "ME11-AAA").notes())
			.containsExactly(new NoteView("n-1", "Работа", "Патронный завод"));
		assertThat(this.client.memories("token-1", "ME11-AAA").memories())
			.containsExactly(new MemoryView("77", "Фото", "image/jpeg", "https://example.org/photo.jpg"));
	}

	@Test
	void emptyAnswerMeansNothingAttached() {
		this.familySearch.expect(requestTo(TREE + "/sources")).andRespond(withNoContent());

		assertThat(this.client.sources("token-1", "ME11-AAA").sources()).isEmpty();
	}

	@Test
	void searchesTreeWithEncodedCyrillic() {
		this.familySearch
			.expect(query("/platform/tree/search", "q.givenName=Иван", "q.surname=Грызлов", "q.sex=Male",
					"q.birthLikeDate=1907", "q.birthLikePlace=Тула & область", "q.fatherGivenName=Тимофей Егорович",
					"q.fatherSurname=Грызлов", "count=5"))
			.andExpect(header("Accept", "application/x-gedcomx-atom+json"))
			.andRespond(withSuccess("""
					{"results": 1, "entries": [{"id": "ME11-AAA", "content": {"gedcomx": {"persons": [
					  {"id": "FA11-AAA", "display": {"name": "Тимофей"}},
					  {"id": "ME11-AAA", "display": {"name": "Иван Грызлов", "gender": "Male", "birthDate": "1907",
					   "birthPlace": "Демьяново", "deathDate": "1970", "deathPlace": "Тула"}}]}}}]}
					""", MediaType.APPLICATION_JSON));

		SearchView.People found = this.client.searchTree("token-1", new Query("Иван", "Грызлов", "Male", 1907,
				"Тула & область", null, null, "Тимофей Егорович Грызлов", null, null, null, 5));

		assertThat(found.total()).isEqualTo(1);
		assertThat(found.people()).containsExactly(new PersonHit("ME11-AAA", "Иван Грызлов", "Male", "1907",
				"Демьяново", "1970", "Тула", "https://www.familysearch.org/tree/person/details/ME11-AAA"));
	}

	@Test
	void refusesSearchWithoutConditions() {
		Query empty = new Query(null, " ", null, null, null, null, null, null, null, null, "123", 5);

		assertThatIllegalArgumentException().isThrownBy(() -> this.client.searchTree("token-1", empty));
		assertThatIllegalArgumentException().isThrownBy(() -> this.client.searchRecords("token-1", empty));
	}

	@Test
	void searchesPlaces() {
		this.familySearch.expect(query("/platform/places/search", "q=name:\"Тула\"", "count=10"))
			.andRespond(withSuccess("""
					{"entries": [{"content": {"gedcomx": {"places": [
					  {"id": "11", "latitude": 54.2, "longitude": 37.6,
					   "display": {"fullName": "Тула, Тульская, Россия", "type": "City"}},
					  {"id": "1"}]}}}]}
					""", MediaType.APPLICATION_JSON));

		assertThat(this.client.searchPlaces("token-1", "\"Тула\"", null).places())
			.containsExactly(new PlaceHit("11", "Тула, Тульская, Россия", "City", 54.2, 37.6));
	}

	@Test
	void searchesRecordsOnTheWebsiteService() {
		this.familySearch
			.expect(query("/service/search/hr/v2/personas", "q.surname=Грызлов", "q.birthLikeDate.from=1905",
					"q.birthLikeDate.to=1909", "f.collectionId=1469151", "m.queryRequireDefault=on",
					"count=10"))
			.andRespond(withSuccess("""
					{"results": 42, "entries": [{"id": "RC11-AAA", "content": {"gedcomx": {
					  "persons": [
					    {"names": [{"nameForms": [{"fullText": "Тимофей Георгиев"}]}]},
					    {"principal": true, "names": [{"nameForms": [{"fullText": "Иоанн Грызлов"}]}]}],
					  "sourceDescriptions": [
					    {"id": "src", "resourceType": "http://gedcomx.org/Record",
					     "titles": [{"value": "Entry for Иоанн Грызлов"}],
					     "componentOf": {"descriptionId": "col"},
					     "coverage": [{"temporal": {"original": "1907"}, "spatial": {"original": "Тула"}}]},
					    {"id": "col", "resourceType": "http://gedcomx.org/Collection",
					     "titles": [{"value": "Россия, Тула, метрические книги"}]}]}}}]}
					""", MediaType.APPLICATION_JSON));

		SearchView.Records found = this.client.searchRecords("token-1", new Query(null, "Грызлов", null, 1907, null,
				null, null, null, null, null, "1469151", null));

		assertThat(found.total()).isEqualTo(42);
		assertThat(found.records()).containsExactly(new RecordHit("RC11-AAA", "Иоанн Грызлов",
				"Entry for Иоанн Грызлов", "Россия, Тула, метрические книги", "1907", "Тула",
				List.of("Тимофей Георгиев"), "https://www.familysearch.org/ark:/61903/1:1:RC11-AAA"));
	}

	@Test
	void saysPlainlyWhenRecordSearchIsClosedForServers() {
		this.familySearch.expect(query("/service/search/hr/v2/personas", "q.surname=Грызлов", "m.queryRequireDefault=on", "count=10"))
			.andRespond(withStatus(HttpStatus.FORBIDDEN));

		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.client.searchRecords("token-1",
					new Query(null, "Грызлов", null, null, null, null, null, null, null, null, null, null)))
			.withMessageContaining("record search")
			.satisfies(ex -> assertThat(ex.reason()).isEqualTo(Reason.FORBIDDEN));
	}

	@Test
	void readsWholeRecordWithImage() {
		answer("https://api.familysearch.org/platform/records/personas/RC11-AAA", """
				{"persons": [{"display": {"name": "Иоанн Грызлов", "gender": "Male"},
				   "facts": [{"id": "f-1", "type": "http://gedcomx.org/Birth", "date": {"original": "1907"}}]},
				  {"names": [{"nameForms": [{"fullText": "Тимофей Георгиев"}]}]}],
				 "sourceDescriptions": [
				  {"id": "src", "resourceType": "http://gedcomx.org/Record", "titles": [{"value": "Запись"}],
				   "citations": [{"value": "\\"Россия\\", <i>FamilySearch</i>"}], "componentOf": {"descriptionId": "col"},
				   "coverage": [{"temporal": {"original": "1907"}, "spatial": {"original": "Тула"}}]},
				  {"id": "col", "resourceType": "http://gedcomx.org/Collection", "titles": [{"value": "Метрические книги"}]},
				  {"id": "img", "resourceType": "http://gedcomx.org/DigitalArtifact",
				   "about": "https://www.familysearch.org/ark:/61903/3:1:3QS7-8966-G395"}]}
				""");

		assertThat(this.client.record("token-1", "RC11-AAA")).isEqualTo(new RecordView("RC11-AAA", "Запись",
				"Метрические книги", "\"Россия\", FamilySearch", "1907", "Тула",
				List.of(new RecordPerson("Иоанн Грызлов", "Male",
						List.of(new FactView("f-1", "Birth", null, "1907", null, null))),
						new RecordPerson("Тимофей Георгиев", null, List.of())),
				"https://www.familysearch.org/ark:/61903/3:1:3QS7-8966-G395",
				"https://www.familysearch.org/ark:/61903/1:1:RC11-AAA"));
	}

	private void answer(String url, String body) {
		this.familySearch.expect(requestTo(url)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
	}

	private static RequestMatcher query(String path, String... parameters) {
		return (request) -> {
			URI uri = request.getURI();
			assertThat(uri.getPath()).isEqualTo(path);
			assertThat(uri.getRawQuery().split("&"))
				.extracting((pair) -> URLDecoder.decode(pair, StandardCharsets.UTF_8))
				.containsExactlyInAnyOrder(parameters);
		};
	}

}
