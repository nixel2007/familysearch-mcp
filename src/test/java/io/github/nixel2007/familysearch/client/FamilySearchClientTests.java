package io.github.nixel2007.familysearch.client;

import io.github.nixel2007.familysearch.client.FamilySearchException.Reason;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class FamilySearchClientTests {

	private static final String PERSON_URL = "https://api.familysearch.org/platform/tree/persons/KWCB-XXX";

	private static final String PERSON = """
			{"persons": [{
			  "id": "KWCB-XXX",
			  "living": false,
			  "gender": {"type": "http://gedcomx.org/Male"},
			  "display": {"name": "Иван Петров", "gender": "Male", "lifespan": "1865-1920"},
			  "names": [
			    {"id": "n-1", "type": "http://gedcomx.org/BirthName", "preferred": true, "nameForms": [
			      {"lang": "ru", "fullText": "Иван Петров", "parts": [{"type": "http://gedcomx.org/Given", "value": "Иван"},
			       {"type": "http://gedcomx.org/Surname", "value": "Петров"}]}]},
			    {"id": "n-2", "preferred": false,"nameForms": [{"fullText": "Ivan Petrov"}]}
			  ],
			  "facts": [
			    {"id": "f-1", "type": "http://gedcomx.org/Birth",
			     "date": {"original": "3 мая 1865", "formal": "+1865-05-03"},"place": {"original": "Тула, Россия"}},
			    {"id": "f-2", "type": "data:,Estate", "value": "крестьянин"}
			  ]
			}]}
			""";

	private MockRestServiceServer familySearch;

	private FamilySearchClient client;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder().baseUrl("https://api.familysearch.org");
		this.familySearch = MockRestServiceServer.bindTo(builder).build();
		this.client = new FamilySearchClient(builder.build());
	}

	@Test
	void readsPersonWithFactsAndTheirIds() {
		this.familySearch.expect(requestTo(PERSON_URL))
			.andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer token-1"))
			.andExpect(header(HttpHeaders.ACCEPT, "application/x-fs-v1+json"))
			.andRespond(withSuccess(PERSON, MediaType.parseMediaType("application/x-fs-v1+json;charset=UTF-8")));

		PersonView person = this.client.person("token-1", "KWCB-XXX");

		assertThat(person).isNotNull();
		assertThat(person.name()).isEqualTo("Иван Петров");
		assertThat(person.names()).containsExactly(
				new PersonView.NameView("n-1", "BirthName", "ru", "Иван", "Петров", "Иван Петров", true),
				new PersonView.NameView("n-2", null, null, null, null, "Ivan Petrov", false));
		assertThat(person.living()).isFalse();
		assertThat(person.gender()).isEqualTo("Male");
		assertThat(person.lifespan()).isEqualTo("1865-1920");
		assertThat(person.url()).isEqualTo("https://www.familysearch.org/tree/person/details/KWCB-XXX");
		assertThat(person.facts()).containsExactly(
				new PersonView.FactView("f-1", "Birth", null, "3 мая 1865", "+1865-05-03", "Тула, Россия"),
				new PersonView.FactView("f-2", "Estate", "крестьянин", null, null, null));
	}

	@ParameterizedTest
	@CsvSource({ "'data:,%D0%A1%D0%BE%D1%81%D0%BB%D0%BE%D0%B2%D0%B8%D0%B5',Сословие", "'data:,Will+Written',Will Written",
			"'data:,%22Presented+to+Society%22','\"Presented to Society\"'", "'data:,100% sure',100% sure",
			"http://gedcomx.org/MilitaryService,MilitaryService" })
	void readsCustomFactTypes(String type, String expected) {
		String body = "{\"persons\": [{\"id\": \"KWCB-XXX\", \"facts\": [{\"id\": \"f-1\", \"type\": \"%s\"}]}]}"
			.formatted(type);
		this.familySearch.expect(requestTo(PERSON_URL)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

		assertThat(this.client.person("token-1", "KWCB-XXX").facts()).singleElement()
			.extracting(PersonView.FactView::type)
			.isEqualTo(expected);
	}

	@ParameterizedTest
	@CsvSource({ "400,NOT_FOUND", "401,SESSION_EXPIRED", "403,FORBIDDEN", "404,NOT_FOUND", "410,DELETED",
			"429,THROTTLED", "500,UPSTREAM" })
	void explainsWhyPersonIsUnavailable(int status, Reason reason) {
		this.familySearch.expect(requestTo(PERSON_URL)).andRespond(withStatus(HttpStatus.valueOf(status)));

		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.client.person("token-1", "KWCB-XXX"))
			.satisfies(ex -> assertThat(ex.reason()).isEqualTo(reason))
			.satisfies(ex -> assertThat(ex.getMessage()).doesNotContain("token-1"));
	}

	@ParameterizedTest
	@ValueSource(strings = { "<html>Sign in</html>", "{\"persons\": \"KWCB-XXX\"}" })
	void answerOfAnotherShapeIsAnErrorAndNotAnEmptyPerson(String body) {
		this.familySearch.expect(requestTo(PERSON_URL)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.client.person("token-1", "KWCB-XXX"))
			.withMessageContaining("cannot read")
			.satisfies(ex -> assertThat(ex.reason()).isEqualTo(Reason.UPSTREAM));
	}

	@Test
	void namesTheSurvivorOfMergedPerson() {
		HttpHeaders headers = new HttpHeaders();
		headers.set(HttpHeaders.LOCATION, "https://api.familysearch.org/platform/tree/persons/T2SD-CF4");
		this.familySearch.expect(requestTo(PERSON_URL))
			.andRespond(withStatus(HttpStatus.MOVED_PERMANENTLY).headers(headers).body(PERSON));

		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.client.person("token-1", "KWCB-XXX"))
			.withMessageContaining("T2SD-CF4")
			.satisfies(ex -> assertThat(ex.reason()).isEqualTo(Reason.MERGED));
	}

	@Test
	void refusesMalformedIdWithoutCallingFamilySearch() {
		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.client.person("token-1", "../users/current"))
			.satisfies(ex -> assertThat(ex.reason()).isEqualTo(Reason.NOT_FOUND));
		this.familySearch.verify();
	}

	@Test
	void readsCurrentUserName() {
		this.familySearch.expect(requestTo("https://api.familysearch.org/platform/users/current"))
			.andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer token-1"))
			.andRespond(withSuccess("{\"users\": [{\"id\": \"cis.user\", \"displayName\": \"nixel2007\"}]}",
					MediaType.APPLICATION_JSON));

		assertThat(this.client.currentUser("token-1")).isEqualTo("nixel2007");
	}

}
