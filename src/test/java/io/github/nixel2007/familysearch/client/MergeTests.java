package io.github.nixel2007.familysearch.client;

import java.util.List;
import java.util.Map;

import com.jayway.jsonpath.DocumentContext;
import io.github.nixel2007.familysearch.client.DifferentPeopleView.Mark;
import io.github.nixel2007.familysearch.client.FamilySearchException.Reason;
import io.github.nixel2007.familysearch.client.MergeView.Choices;
import io.github.nixel2007.familysearch.client.MergeView.Item;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseActions;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class MergeTests {

	private static final String PERSONS = "https://api.familysearch.org/platform/tree/persons/";

	private static final String MERGE = PERSONS + "TEST-AAA/merges/TEST-BBB";

	private static final String REASON = "Проверка сервера";

	private static final String ANALYSIS = """
			{"mergeAnalyses": [{
			  "survivorResources": [{"resource": "%1$sTEST-AAA/conclusions/s-1"}],
			  "duplicateResources": [{"resource": "%1$sTEST-BBB/conclusions/d-1"},
			    {"resource": "%1$sTEST-BBB/source-references/d-2"}],
			  "conflictingResources": [{"survivorResource": {"resource": "%1$sTEST-AAA/conclusions/s-3"},
			    "duplicateResource": {"resource": "%1$sTEST-BBB/conclusions/d-3"}},
			   {"survivorResource": {"resource": "%1$sTEST-AAA/conclusions/TEST-AAA-sex"},
			    "duplicateResource": {"resource": "%1$sTEST-BBB/conclusions/TEST-BBB-sex"}}]}]}
			""".formatted(PERSONS);

	private MockRestServiceServer familySearch;

	private FamilySearchMerge merge;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder().baseUrl("https://api.familysearch.org");
		this.familySearch = MockRestServiceServer.bindTo(builder).build();
		this.merge = new FamilySearchMerge(builder.build());
	}

	@AfterEach
	void everyExpectedCallIsMade() {
		this.familySearch.verify();
	}

	@Test
	void showsWhatMergeWouldDo() {
		allow("GET,OPTIONS,POST", null);
		read(MERGE, ANALYSIS);
		read(PERSONS + "TEST-AAA", person("TEST-AAA", "s-1", "Residence", "Тула", "s-3", "Birth", "Калуга"));
		read(PERSONS + "TEST-BBB", person("TEST-BBB", "d-1", "Burial", "Ефремов", "d-3", "Birth", "Одоев"));

		MergeView view = this.merge.compare("token-1", "TEST-AAA", "TEST-BBB");

		assertThat(view.allowed()).isTrue();
		assertThat(view.obstacle()).isNull();
		assertThat(view.onlyInDuplicate()).extracting(Item::id).containsExactly("d-1", "d-2");
		assertThat(view.onlyInDuplicate().getLast()).isEqualTo(new Item("d-2", "source-references", null));
		DocumentContext answer = Answer.of(view);
		assertThat(answer.<Object>read("$.onlyInSurvivor[*].content.fact.type")).asList().containsExactly("Residence");
		assertThat(answer.<Object>read("$.onlyInSurvivor[*].content.fact.place")).asList().containsExactly("Тула");
		assertThat(answer.<String>read("$.conflicts[0].survivor.content.fact.place")).isEqualTo("Калуга");
		assertThat(answer.<String>read("$.conflicts[0].duplicate.content.fact.place")).isEqualTo("Одоев");
		assertThat(answer.<Object>read("$.conflicts[1].survivor.content")).isEqualTo(Map.of("sex", "Male"));
	}

	@Test
	void saysWhyMergeIsImpossible() {
		allow("GET,OPTIONS", "450 FamilySearch \"Can not merge a living person\"");

		MergeView view = this.merge.compare("token-1", "TEST-AAA", "TEST-BBB");

		assertThat(view.allowed()).isFalse();
		assertThat(view.obstacle()).contains("living person");
	}

	@Test
	void copiesEverythingAndKeepsSurvivorInConflicts() {
		allow("GET,OPTIONS,POST", null);
		read(MERGE, ANALYSIS);
		expectMerge("""
				{"merges": [{"resourcesToCopy": [{"resource": "%1$sTEST-BBB/conclusions/d-1"},
				  {"resource": "%1$sTEST-BBB/source-references/d-2"}]}]}
				""");

		assertThat(this.merge.merge("token-1", "TEST-AAA", "TEST-BBB", new Choices(null, null), REASON).id())
			.isEqualTo("TEST-AAA");
	}

	@Test
	void takesChosenConflictFromDuplicateAndLeavesOutTheRest() {
		allow("GET,OPTIONS,POST", null);
		read(MERGE, ANALYSIS);
		expectMerge("""
				{"merges": [{"resourcesToCopy": [{"resource": "%1$sTEST-BBB/conclusions/d-1"},
				    {"resource": "%1$sTEST-BBB/conclusions/d-3"}],
				  "resourcesToDelete": [{"resource": "%1$sTEST-AAA/conclusions/s-3"}]}]}
				""");

		this.merge.merge("token-1", "TEST-AAA", "TEST-BBB", new Choices(List.of("d-3"), List.of("d-2")), REASON);
	}

	@Test
	void refusesUnknownChoicesAndForbiddenMerge() {
		allow("GET,OPTIONS,POST", null);
		read(MERGE, ANALYSIS);
		allow("GET,OPTIONS", "450 FamilySearch \"Can merge, but must switch order\"");

		assertThatIllegalArgumentException().isThrownBy(() -> this.merge.merge("token-1", "TEST-AAA", "TEST-BBB",
				new Choices(List.of("d-404"), null), REASON))
			.withMessageContaining("d-404");
		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(
					() -> this.merge.merge("token-1", "TEST-AAA", "TEST-BBB", new Choices(null, null), REASON))
			.withMessageContaining("switch order")
			.satisfies(ex -> assertThat(ex.reason()).isEqualTo(Reason.REJECTED));
		assertThatIllegalArgumentException().isThrownBy(
				() -> this.merge.merge("token-1", "TEST-AAA", "TEST-AAA", new Choices(null, null), REASON));
		assertThatIllegalArgumentException().isThrownBy(
				() -> this.merge.merge("token-1", "TEST-AAA", "TEST-BBB", new Choices(null, null), " "));
	}

	@Test
	void undoesMergeFoundInHistoryAndMarksPeopleAsDifferent() {
		readHistory();
		expectUndo().andRespond(withNoContent());
		this.familySearch.expect(requestTo(PERSONS + "TEST-AAA/not-a-match"))
			.andExpect(method(HttpMethod.POST))
			.andExpect(content().json("""
					{"persons": [{"id": "TEST-BBB", "attribution": {"changeMessage": "Проверка сервера"}}]}
					""", JsonCompareMode.STRICT))
			.andRespond(withNoContent());

		assertThat(this.merge.undo("token-1", "TEST-AAA", "TEST-BBB", true, REASON).id()).isEqualTo("TEST-BBB");
	}

	@Test
	void undoneMergeIsReportedEvenWhenMarkingFails() {
		readHistory();
		expectUndo().andRespond(withNoContent());
		this.familySearch.expect(requestTo(PERSONS + "TEST-AAA/not-a-match"))
			.andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

		assertThat(this.merge.undo("token-1", "TEST-AAA", "TEST-BBB", true, REASON).done())
			.contains("Merge undone", "not marked");
	}

	@Test
	void pointsToRestoringWhenMergeCannotBeUndone() {
		readHistory();
		expectUndo().andRespond(withStatus(HttpStatus.CONFLICT));

		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.merge.undo("token-1", "TEST-AAA", "TEST-BBB", false, REASON))
			.withMessageContaining("restore_person")
			.satisfies(ex -> assertThat(ex.reason()).isEqualTo(Reason.REJECTED));
	}

	@Test
	void undoesOnlyMergeOfTheseTwo() {
		read(PERSONS + "TEST-BBB/changes", """
				{"entries": [{"id": "m-9_1_0", "title": "Person Removed"}]}
				""");
		read(PERSONS + "TEST-AAA/changes", """
				{"entries": [{"id": "m-1_0_0", "title": "Person Merged"}]}
				""");

		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.merge.undo("token-1", "TEST-AAA", "TEST-BBB", false, REASON))
			.satisfies(ex -> assertThat(ex.reason()).isEqualTo(Reason.NOT_FOUND));
		assertThatIllegalArgumentException()
			.isThrownBy(() -> this.merge.undo("token-1", "TEST-AAA", "TEST-BBB", false, " "));
	}

	@Test
	void marksPeopleAsDifferentWithoutAMerge() {
		this.familySearch.expect(requestTo(PERSONS + "TEST-AAA/not-a-match"))
			.andExpect(method(HttpMethod.POST))
			.andExpect(content().json("""
					{"persons": [{"id": "TEST-BBB", "attribution": {"changeMessage": "Проверка сервера"}}]}
					""", JsonCompareMode.STRICT))
			.andRespond(withNoContent());

		assertThat(this.merge.markDifferent("token-1", "TEST-AAA", "TEST-BBB", REASON).done())
			.contains("different people");
	}

	@Test
	void saysSoWhenPeopleAreNotMarkedAsDifferent() {
		this.familySearch.expect(requestTo(PERSONS + "TEST-AAA/not-a-match"))
			.andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.merge.markDifferent("token-1", "TEST-AAA", "TEST-BBB", REASON))
			.satisfies(ex -> assertThat(ex.reason()).isEqualTo(Reason.THROTTLED));
	}

	@Test
	void listsPeopleMarkedAsDifferent() {
		read(PERSONS + "TEST-AAA/not-a-match", """
				{"persons": [{"id": "TEST-BBB", "attribution": {"changeMessage": "Разные отцы"}}, {"id": "TEST-CCC"}]}
				""");

		assertThat(this.merge.different("token-1", "TEST-AAA")).isEqualTo(new DifferentPeopleView("TEST-AAA",
				List.of(new Mark("TEST-BBB", "Разные отцы"), new Mark("TEST-CCC", null))));
	}

	@Test
	void takesTheMarkBack() {
		read(PERSONS + "TEST-AAA/not-a-match", """
				{"persons": [
				  {"id": "TEST-CCC", "links": {"non-match": {"href": "%1$sTEST-AAA/not-a-match/nm-1?flag=fsh"}}},
				  {"id": "TEST-BBB", "links": {"non-match": {"href": "%1$sTEST-AAA/not-a-match/nm-2?flag=fsh"}}}]}
				""".formatted(PERSONS));
		this.familySearch.expect(requestTo(PERSONS + "TEST-AAA/not-a-match?id=nm-2"))
			.andExpect(method(HttpMethod.DELETE))
			.andExpect(header("X-Reason", EditTests.ENCODED_REASON))
			.andRespond(withNoContent());

		assertThat(this.merge.unmarkDifferent("token-1", "TEST-AAA", "TEST-BBB", REASON).done())
			.contains("no longer marked");
	}

	@Test
	void saysSoWhenThereIsNoMarkToTakeBack() {
		read(PERSONS + "TEST-AAA/not-a-match", "{\"persons\": [{\"id\": \"TEST-CCC\"}]}");

		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.merge.unmarkDifferent("token-1", "TEST-AAA", "TEST-BBB", REASON))
			.withMessageContaining("mark")
			.satisfies(ex -> assertThat(ex.reason()).isEqualTo(Reason.NOT_FOUND));
	}

	@Test
	void marksNobodyWithoutAReasonOrAsDifferentFromThemselves() {
		assertThatIllegalArgumentException()
			.isThrownBy(() -> this.merge.markDifferent("token-1", "TEST-AAA", "TEST-BBB", " "));
		assertThatIllegalArgumentException()
			.isThrownBy(() -> this.merge.markDifferent("token-1", "TEST-AAA", "TEST-AAA", REASON));
		assertThatIllegalArgumentException()
			.isThrownBy(() -> this.merge.unmarkDifferent("token-1", "TEST-AAA", "TEST-BBB", " "));
	}

	private void readHistory() {
		read(PERSONS + "TEST-BBB/changes", """
				{"entries": [{"id": "m-2_1_0", "title": "Person Removed"}, {"id": "c-1_0_0", "title": "Person Created"}]}
				""");
		read(PERSONS + "TEST-AAA/changes", """
				{"entries": [{"id": "m-2_2_0", "title": "Occupation Added"}, {"id": "m-2_0_0", "title": "Person Merged"},
				  {"id": "m-1_0_0", "title": "Person Merged"}]}
				""");
	}

	private ResponseActions expectUndo() {
		return this.familySearch
			.expect(requestTo("https://www.familysearch.org/service/tree/tree-data/merge/person/TEST-BBB/changes/"
					+ "m-2_0_0/undomerge"))
			.andExpect(method(HttpMethod.PUT))
			.andExpect(header(HttpHeaders.CONTENT_TYPE, "application/json"))
			.andExpect(header(HttpHeaders.ACCEPT, "application/json"))
			.andExpect(content().json("{\"reason\": \"Проверка сервера\"}", JsonCompareMode.STRICT));
	}

	private void allow(String methods, String warning) {
		var answer = withNoContent().header("Allow", methods);
		this.familySearch.expect(requestTo(MERGE))
			.andExpect(method(HttpMethod.OPTIONS))
			.andRespond((warning != null) ? answer.header("Warning", warning) : answer);
	}

	private void read(String url, String body) {
		this.familySearch.expect(requestTo(url))
			.andExpect(method(HttpMethod.GET))
			.andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
	}

	private void expectMerge(String body) {
		this.familySearch.expect(requestTo(MERGE))
			.andExpect(method(HttpMethod.POST))
			.andExpect(header("X-Reason", EditTests.ENCODED_REASON))
			.andExpect(content().json(body.formatted(PERSONS), JsonCompareMode.STRICT))
			.andRespond(withNoContent());
	}

	private static String person(String id, String fact1, String type1, String place1, String fact2, String type2,
			String place2) {
		return """
				{"persons": [{"id": "%1$s", "gender": {"id": "%1$s-sex", "type": "http://gedcomx.org/Male"}, "facts": [
				  {"id": "%2$s", "type": "http://gedcomx.org/%3$s", "place": {"original": "%4$s"}},
				  {"id": "%5$s", "type": "http://gedcomx.org/%6$s", "place": {"original": "%7$s"}}]}]}
				""".formatted(id, fact1, type1, place1, fact2, type2, place2);
	}

}
