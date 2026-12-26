package io.github.nixel2007.familysearch.client;

import java.util.List;

import io.github.nixel2007.familysearch.client.FamilySearchException.Reason;
import io.github.nixel2007.familysearch.client.MergeView.Choices;
import io.github.nixel2007.familysearch.client.MergeView.Item;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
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
		assertThat(view.onlyInSurvivor()).singleElement()
			.satisfies((item) -> assertThat(item.content()).contains("Residence", "Тула"));
		assertThat(view.onlyInDuplicate()).extracting(Item::id).containsExactly("d-1", "d-2");
		assertThat(view.onlyInDuplicate().getLast()).isEqualTo(new Item("d-2", "source-references", null));
		assertThat(view.conflicts()).hasSize(2);
		assertThat(view.conflicts().getFirst().survivor().content()).contains("Калуга");
		assertThat(view.conflicts().getFirst().duplicate().content()).contains("Одоев");
		assertThat(view.conflicts().getLast().survivor().content()).isEqualTo("Male");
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
