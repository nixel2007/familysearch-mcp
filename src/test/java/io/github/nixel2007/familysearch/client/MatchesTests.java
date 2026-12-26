package io.github.nixel2007.familysearch.client;

import java.net.URI;

import io.github.nixel2007.familysearch.client.MatchesView.Duplicate;
import io.github.nixel2007.familysearch.client.MatchesView.RecordHint;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.RequestMatcher;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class MatchesTests {

	private MockRestServiceServer familySearch;

	private FamilySearchClient client;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder().baseUrl("https://api.familysearch.org");
		this.familySearch = MockRestServiceServer.bindTo(builder).build();
		this.client = new FamilySearchClient(builder.build());
	}

	@Test
	void findsDuplicatesInTheTree() {
		this.familySearch.expect(matches("collection=tree", "count=10"))
			.andExpect(header("Accept", "application/x-gedcomx-atom+json"))
			.andExpect(header("Authorization", "Bearer token-1"))
			.andRespond(withSuccess("""
					{"results": 1, "entries": [{"id": "DP11-AAA", "score": 0.98, "confidence": 4,
					  "matchInfo": [{"collection": "https://familysearch.org/platform/collections/tree",
					    "status": "http://familysearch.org/v1/Pending"}],
					  "content": {"gedcomx": {"persons": [
					    {"id": "FA11-AAA", "display": {"name": "Пётр"}},
					    {"id": "DP11-AAA", "display": {"name": "Иван Петров", "gender": "Male", "birthDate": "1865",
					     "birthPlace": "Тула", "deathDate": "1920", "deathPlace": "Москва"}}]}}}]}
					""", MediaType.APPLICATION_JSON));

		assertThat(this.client.duplicates("token-1", "ME11-AAA", false, null).duplicates())
			.containsExactly(new Duplicate("DP11-AAA", "Иван Петров", "Male", "1865", "Тула", "1920", "Москва", 4, 0.98,
					"Pending", "https://www.familysearch.org/tree/person/details/DP11-AAA"));
	}

	@Test
	void hintsAtRecordsWithIdsThatGetRecordTakes() {
		this.familySearch.expect(matches("collection=records", "count=3"))
			.andRespond(withSuccess("""
					{"results": 1, "entries": [{"id": "https://familysearch.org/ark:/61903/1:1:RC11-AAA",
					  "title": "Метрические книги", "score": 0.0157, "confidence": 3,
					  "matchInfo": [{"collection": "https://familysearch.org/platform/collections/records",
					    "status": "http://familysearch.org/v1/Pending"}],
					  "content": {"gedcomx": {"persons": [
					    {"names": [{"nameForms": [{"fullText": "Пётр Иванов"}]}]},
					    {"principal": true, "names": [{"nameForms": [{"fullText": "Иоанн Петров"}]}]}]}}}]}
					""", MediaType.APPLICATION_JSON));

		MatchesView.RecordHints found = this.client.recordHints("token-1", "ME11-AAA", false, 3);

		assertThat(found.hints()).containsExactly(new RecordHint("RC11-AAA", "Метрические книги", 3, 0.0157, "Pending",
				"https://www.familysearch.org/ark:/61903/1:1:RC11-AAA"));
	}

	@Test
	void asksForEveryStatusWhenResolvedOnesAreWanted() {
		this.familySearch
			.expect(matches("collection=records", "count=10", "status=pending", "status=accepted", "status=rejected"))
			.andRespond(withSuccess("""
					{"entries": [{"id": "https://familysearch.org/ark:/61903/1:1:RC11-AAA",
					  "matchInfo": [{"status": "http://familysearch.org/v1/Rejected"}]}]}
					""", MediaType.APPLICATION_JSON));

		assertThat(this.client.recordHints("token-1", "ME11-AAA", true, null).hints()).extracting(RecordHint::status)
			.containsExactly("Rejected");
	}

	@Test
	void emptyAnswerMeansNoMatches() {
		this.familySearch.expect(matches("collection=tree", "count=10")).andRespond(withNoContent());

		assertThat(this.client.duplicates("token-1", "ME11-AAA", false, null).duplicates()).isEmpty();
		this.familySearch.verify();
	}

	@Test
	void refusesAnIdThatIsNotOne() {
		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.client.duplicates("token-1", "../users", false, null));
		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.client.recordHints("token-1", "../users", false, null));
	}

	private static RequestMatcher matches(String... parameters) {
		return (request) -> {
			URI uri = request.getURI();
			assertThat(uri.getPath()).isEqualTo("/platform/tree/persons/ME11-AAA/matches");
			assertThat(uri.getRawQuery().split("&")).containsExactlyInAnyOrder(parameters);
		};
	}

}
