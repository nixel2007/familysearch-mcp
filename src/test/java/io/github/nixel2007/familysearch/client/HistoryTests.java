package io.github.nixel2007.familysearch.client;

import java.time.Instant;

import io.github.nixel2007.familysearch.client.ChangesView.Change;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class HistoryTests {

	private static final String TREE = "https://api.familysearch.org/platform/tree";

	private static final String REASON = "Проверка сервера";

	private static final String FEED = """
			{"links": {"next": {"href": "https://api.familysearch.org/platform/tree/persons/TEST-AAA/changes?flag=fsh&from=older-1"}},
			 "entries": [
			  {"id": "c-1_0_0", "title": "Birth Changed", "updated": 1760366765469,
			   "contributors": [{"name": "nixel2007"}],
			   "links": {"restore": {"href": "https://api.familysearch.org/platform/tree/changes/r-1/restore?flag=fsh"}},
			   "changeInfo": [{"reason": "Метрика", "original": {"resourceId": "c-1.original"},
			     "resulting": {"resourceId": "c-1.resulting"}}],
			   "content": {"gedcomx": {"persons": [
			     {"id": "c-1.original", "facts": [{"type": "http://gedcomx.org/Birth", "date": {"original": "1900"}}]},
			     {"id": "c-1.resulting", "facts": [{"type": "http://gedcomx.org/Birth", "date": {"original": "1901"}}]}]}}},
			  {"id": "c-2_0_0", "title": "Person Source Reference Removed", "updated": 1723560218647,
			   "contributors": [{"name": "FamilySearch"}],
			   "changeInfo": [{"removed": {"resourceId": "c-2.removed"}}],
			   "content": {"gedcomx": {"persons": [{"id": "c-2.removed"}]}}}]}
			""";

	private MockRestServiceServer familySearch;

	private FamilySearchHistory history;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder().baseUrl("https://api.familysearch.org");
		this.familySearch = MockRestServiceServer.bindTo(builder).build();
		this.history = new FamilySearchHistory(builder.build());
	}

	@AfterEach
	void everyExpectedCallIsMade() {
		this.familySearch.verify();
	}

	@Test
	void readsWhoChangedWhatAndWhy() {
		read(TREE + "/persons/TEST-AAA/changes", FEED);

		ChangesView view = this.history.changes("token-1", "TEST-AAA", null);

		assertThat(view.next()).isEqualTo("older-1");
		assertThat(view.changes()).hasSize(2);
		Change birth = view.changes().getFirst();
		assertThat(birth.id()).as("the id that restoring takes").isEqualTo("r-1");
		assertThat(birth.title()).isEqualTo("Birth Changed");
		assertThat(birth.date()).isEqualTo(Instant.ofEpochMilli(1760366765469L));
		assertThat(birth.author()).isEqualTo("nixel2007");
		assertThat(birth.reason()).isEqualTo("Метрика");
		assertThat(Answer.of(birth).<String>read("$.before.fact.type")).isEqualTo("Birth");
		assertThat(Answer.of(birth).<String>read("$.before.fact.date")).isEqualTo("1900");
		assertThat(Answer.of(birth).<String>read("$.after.fact.date")).isEqualTo("1901");
		assertThat(birth.restorable()).isTrue();
		Change source = view.changes().getLast();
		assertThat(source.id()).isEqualTo("c-2_0_0");
		assertThat(source.before()).isNull();
		assertThat(source.after()).isNull();
		assertThat(source.restorable()).isFalse();
	}

	@Test
	void readsOlderChanges() {
		read(TREE + "/persons/TEST-AAA/changes?from=older-1", "{\"entries\": []}");

		ChangesView view = this.history.changes("token-1", "TEST-AAA", "older-1");

		assertThat(view.changes()).isEmpty();
		assertThat(view.next()).isNull();
	}

	@Test
	void restoresChangeAndPerson() {
		expectRestore(TREE + "/changes/person.TEST-AAA.c-1_0_0/restore");
		expectRestore(TREE + "/persons/TEST-AAA/restore");

		assertThat(this.history.restoreChange("token-1", "person.TEST-AAA.c-1_0_0", REASON).id())
			.isEqualTo("person.TEST-AAA.c-1_0_0");
		assertThat(this.history.restorePerson("token-1", "TEST-AAA", REASON).id()).isEqualTo("TEST-AAA");
	}

	@Test
	void restoresNothingWithoutReasonOrWithDangerousId() {
		assertThatIllegalArgumentException()
			.isThrownBy(() -> this.history.restorePerson("token-1", "TEST-AAA", " "));
		assertThatIllegalArgumentException().isThrownBy(() -> this.history.restoreChange("token-1", "c-1_0_0", null));
		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.history.restoreChange("token-1", "../persons/TEST-AAA", REASON));
		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.history.restoreChange("token-1", "person..", REASON));
	}

	private void read(String url, String body) {
		this.familySearch.expect(requestTo(url))
			.andExpect(method(HttpMethod.GET))
			.andExpect(header(HttpHeaders.ACCEPT, "application/x-gedcomx-atom+json"))
			.andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
	}

	private void expectRestore(String url) {
		this.familySearch.expect(requestTo(url))
			.andExpect(method(HttpMethod.POST))
			.andExpect(header("X-Reason", EditTests.ENCODED_REASON))
			.andRespond(withNoContent());
	}

}
