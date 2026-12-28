package io.github.nixel2007.familysearch.client;

import java.time.Instant;
import java.util.Map;

import com.jayway.jsonpath.DocumentContext;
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
	void showsWhoWasReplacedInFamily() {
		DocumentContext change =change("Parent2 Changed", "Update", """
				"original": {"resourceId": "c-1.original"}, "resulting": {"resourceId": "c-1.resulting"}""", """
				"child-and-parents-relationships": [
				 {"id": "c-1.original", %1$s, "parent1": {"resourceId": "TEST-DAD"},
				  "parent2": {"resourceId": "TEST-MOM"}, "child": {"resourceId": "TEST-SON"}},
				 {"id": "c-1.resulting", %1$s, "parent1": {"resourceId": "TEST-DAD"},
				  "parent1Facts": [{"type": "http://gedcomx.org/StepParent"}],
				  "parent2": {"resourceId": "TEST-NEW"}, "child": {"resourceId": "TEST-SON"}}]
				""".formatted(primary("child-and-parents-relationships/REL1-AAA")));

		assertThat(change.<String>read("$.operation")).isEqualTo("Update");
		assertThat(change.<String>read("$.before.parents.relationshipId")).as("the id that editing takes")
			.isEqualTo("REL1-AAA");
		assertThat(change.<String>read("$.before.parents.parent2.id")).isEqualTo("TEST-MOM");
		assertThat(change.<String>read("$.before.parents.parent2.name")).isEqualTo("Анна Тестова");
		assertThat(change.<String>read("$.after.parents.parent2.id")).isEqualTo("TEST-NEW");
		assertThat(change.<String>read("$.after.parents.parent2.name")).isEqualTo("Мария Тестова");
		assertThat(change.<String>read("$.after.parents.child.id")).isEqualTo("TEST-SON");
		assertThat(change.<String>read("$.after.parents.parent1Type")).isEqualTo("StepParent");
	}

	@Test
	void showsNothingBeforeNewRelationship() {
		DocumentContext child =change("Child Added", "Create", """
				"original": {"resourceId": "c-1.original"}, "resulting": {"resourceId": "c-1.resulting"}""", """
				"child-and-parents-relationships": [
				 {"id": "c-1.original", %1$s},
				 {"id": "c-1.resulting", %1$s, "parent1": {"resourceId": "TEST-DAD"},
				  "child": {"resourceId": "TEST-SON"}}]
				""".formatted(primary("child-and-parents-relationships/REL1-AAA")));

		assertThat(child.<Object>read("$.after.parents.child.id")).isEqualTo("TEST-SON");
		assertThat(child.<Map<String, Object>>read("$")).doesNotContainKey("before");

		DocumentContext spouse =change("Spouse1 Added", "Create", """
				"original": {"resourceId": "c-1.original"}, "resulting": {"resourceId": "c-1.resulting"}""", """
				"relationships": [
				 {"id": "c-1.original", "type": "http://gedcomx.org/Couple", %1$s},
				 {"id": "c-1.resulting", "type": "http://gedcomx.org/Couple", %1$s,
				  "person1": {"resourceId": "TEST-DAD"}, "person2": {"resourceId": "TEST-MOM"}}]
				""".formatted(primary("couple-relationships/CPL1-AAA")));

		assertThat(spouse.<Object>read("$.after.couple.person2.id")).isEqualTo("TEST-MOM");
		assertThat(spouse.<Map<String, Object>>read("$")).doesNotContainKey("before");
	}

	@Test
	void showsMarriageWithBothSpouses() {
		DocumentContext change =change("Marriage Added", "Create", """
				"resulting": {"resourceId": "c-1.resulting"}""", """
				"relationships": [
				 {"id": "c-1.resulting", "type": "http://gedcomx.org/Couple", %s,
				  "person1": {"resourceId": "TEST-DAD"}, "person2": {"resourceId": "TEST-MOM"},
				  "facts": [{"id": "f-1", "type": "http://gedcomx.org/Marriage", "date": {"original": "1 мая 1900"}}]}]
				""".formatted(primary("couple-relationships/CPL1-AAA")));

		assertThat(change.<String>read("$.after.couple.relationshipId")).isEqualTo("CPL1-AAA");
		assertThat(change.<String>read("$.after.couple.person1.name")).isEqualTo("Иван Тестов");
		assertThat(change.<String>read("$.after.couple.person2.name")).isEqualTo("Анна Тестова");
		assertThat(change.<String>read("$.after.couple.facts[0].id")).isEqualTo("f-1");
		assertThat(change.<String>read("$.after.couple.facts[0].date")).isEqualTo("1 мая 1900");
	}

	@Test
	void showsDeletedRelationship() {
		DocumentContext change =change("Couple Relationship Removed", "Delete", """
				"removed": {"resourceId": "c-1.removed"}""", """
				"relationships": [
				 {"id": "c-1.removed", "type": "http://gedcomx.org/Couple", %s,
				  "person1": {"resourceId": "TEST-DAD"}, "person2": {"resourceId": "TEST-GONE"}}]
				""".formatted(primary("couple-relationships/CPL1-AAA")));

		assertThat(change.<String>read("$.operation")).isEqualTo("Delete");
		assertThat(change.<String>read("$.before.couple.relationshipId")).isEqualTo("CPL1-AAA");
		assertThat(change.<String>read("$.before.couple.person2.id")).as("known by id only").isEqualTo("TEST-GONE");
		assertThat(change.<Map<String, Object>>read("$")).doesNotContainKey("after");
	}

	@Test
	void showsWhichSourceWasDetachedAndItsTags() {
		DocumentContext change =change("Person Source Reference Removed", "Delete", """
				"removed": {"resourceId": "c-1.removed"}""", """
				"persons": [{"id": "c-1.removed", "sources": [{"id": "ref-1", "descriptionId": "SRC1-AAA",
				 "tags": [{"resource": "http://gedcomx.org/Name"}, {"conclusionId": "f-1"}]}]}]
				""");

		assertThat(change.<String>read("$.before.attachedSource.referenceId")).isEqualTo("ref-1");
		assertThat(change.<String>read("$.before.attachedSource.descriptionId")).isEqualTo("SRC1-AAA");
		assertThat(change.<String>read("$.before.attachedSource.tags[0]")).isEqualTo("Name");
		assertThat(change.<String>read("$.before.attachedSource.tags[1]")).isEqualTo("f-1");
	}

	@Test
	void givesNoRelationshipIdRatherThanWrongOne() {
		DocumentContext change = change("Child and Parents Relationship Removed", "Delete", """
				"removed": {"resourceId": "c-1.removed"}""", """
				"child-and-parents-relationships": [
				 {"id": "c-1.removed", "child": {"resourceId": "TEST-SON"},
				  "identifiers": {"http://gedcomx.org/Primary": ["https://familysearch.org/ark:/61903/4:2:OTHER"]}}]
				""");

		assertThat(change.<String>read("$.before.parents.child.id")).isEqualTo("TEST-SON");
		assertThat(change.<Map<String, Object>>read("$.before.parents")).doesNotContainKey("relationshipId");
	}

	private static String primary(String path) {
		return "\"identifiers\": {\"http://gedcomx.org/Primary\": [\"" + TREE + "/" + path + "\"]}";
	}

	/**
	 * Reads a history of one change.
	 * @param states fields of the change that refer to what was before and after
	 * @param content what they refer to
	 */
	private DocumentContext change(String title, String operation, String states, String content) {
		String people = content.contains("\"persons\"") ? "" : """
				"persons": [
				 {"id": "TEST-DAD", "living": false, "display": {"name": "Иван Тестов"}},
				 {"id": "TEST-MOM", "living": false, "display": {"name": "Анна Тестова"}},
				 {"id": "TEST-NEW", "living": false, "display": {"name": "Мария Тестова"}},
				 {"id": "TEST-SON", "living": false, "display": {"name": "Пётр Тестов"}}],
				""";
		this.familySearch.reset();
		read(TREE + "/persons/TEST-AAA/changes", """
				{"entries": [{"id": "c-1_0_0", "title": "%s", "updated": 1760366765469,
				 "changeInfo": [{"operation": "http://familysearch.org/v1/%s", %s}],
				 "content": {"gedcomx": {%s %s}}}]}""".formatted(title, operation, states, people, content));
		return Answer.of(this.history.changes("token-1", "TEST-AAA", null).changes().getFirst());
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
