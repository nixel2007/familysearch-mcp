package io.github.nixel2007.familysearch.client;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;

import io.modelcontextprotocol.json.schema.JsonSchemaValidator.ValidationResponse;
import io.modelcontextprotocol.json.schema.jackson3.DefaultJsonSchemaValidator;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import org.springframework.ai.mcp.annotation.method.tool.utils.McpJsonSchemaGenerator;
import org.springframework.ai.util.JsonHelper;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * The server refuses an answer that does not fit the schema of the tool, even after an
 * edit is made. FamilySearch may leave out any field, and the answer must fit without it.
 */
class OutputSchemaTests {

	private static final String TOKEN = "token-1";

	private static final String ID = "TEST-AAA";

	private static final SearchView.Query QUERY = new SearchView.Query("Тест", null, null, null, null, null, null,
			null, null, null, null, null);

	private final JsonHelper json = new JsonHelper();

	private final DefaultJsonSchemaValidator validator = new DefaultJsonSchemaValidator();

	@ParameterizedTest
	@MethodSource
	void emptyFieldsOfFamilySearchFitTheSchema(String response, Function<RestClient, Object> read) {
		RestClient.Builder builder = RestClient.builder().baseUrl("https://api.familysearch.org");
		MockRestServiceServer.bindTo(builder)
			.build()
			.expect(ExpectedCount.manyTimes(), anything())
			.andRespond(withSuccess(response, MediaType.APPLICATION_JSON));

		assertFitsSchema(read.apply(builder.build()));
	}

	static Stream<Arguments> emptyFieldsOfFamilySearchFitTheSchema() {
		return Stream.of(
				read("person", """
						{"persons": [{"names": [{}], "facts": [{}]}]}""",
						(client) -> new FamilySearchClient(client).person(TOKEN, ID)),
				read("people", """
						{"persons": [{"id": "TEST-AAA", "names": [{}], "facts": [{}]}]}""",
						(client) -> new FamilySearchPeople(client).read(TOKEN, List.of(ID), false)),
				read("people with relatives", """
						{"persons": [{"id": "TEST-AAA"}], "childAndParentsRelationships": [
						  {"child": {"resourceId": "TEST-AAA"}}, {"parent1": {"resourceId": "TEST-AAA"}}],
						 "relationships": [{"type": "http://gedcomx.org/Couple", "facts": [{}],
						  "person1": {"resourceId": "TEST-AAA"}, "person2": {}}]}""",
						(client) -> new FamilySearchPeople(client).read(TOKEN, List.of(ID), true)),
				read("relatives", """
						{"childAndParentsRelationships": [{"child": {"resourceId": "TEST-AAA"}, "parent1": {}},
						  {"parent1": {"resourceId": "TEST-AAA"}}],
						 "relationships": [{"type": "http://gedcomx.org/Couple", "facts": [{}],
						  "person1": {"resourceId": "TEST-AAA"}, "person2": {}}]}""",
						(client) -> new FamilySearchClient(client).relatives(TOKEN, ID)),
				read("sources", """
						{"persons": [{"sources": [{"tags": [{}]}]}]}""",
						(client) -> new FamilySearchClient(client).sources(TOKEN, ID)),
				read("notes", """
						{"persons": [{"notes": [{}]}]}""", (client) -> new FamilySearchClient(client).notes(TOKEN, ID)),
				read("memories", """
						{"sourceDescriptions": [{}]}""",
						(client) -> new FamilySearchClient(client).memories(TOKEN, ID)),
				read("people found", """
						{"entries": [{}]}""", (client) -> new FamilySearchClient(client).searchTree(TOKEN, QUERY)),
				read("duplicates", """
						{"entries": [{}]}""",
						(client) -> new FamilySearchClient(client).duplicates(TOKEN, ID, false, null)),
				read("record hints", """
						{"entries": [{"id": "ark:/61903/1:1:TEST-REC"}]}""",
						(client) -> new FamilySearchClient(client).recordHints(TOKEN, ID, false, null)),
				read("places", """
						{"entries": [{"content": {"gedcomx": {"places": [{}]}}}]}""",
						(client) -> new FamilySearchClient(client).searchPlaces(TOKEN, "Тула", null)),
				read("records found", """
						{"entries": [{}]}""", (client) -> new FamilySearchClient(client).searchRecords(TOKEN, QUERY)),
				read("record", """
						{"persons": [{"facts": [{}]}]}""",
						(client) -> new FamilySearchClient(client).record(TOKEN, "TEST-REC")),
				read("changes", """
						{"entries": [{},
						 {"changeInfo": [{"resulting": {"resourceId": "c-1"}}],
						  "content": {"gedcomx": {"relationships": [{"id": "c-1", "person1": {"resourceId": "TEST-BBB"}}]}}},
						 {"changeInfo": [{"resulting": {"resourceId": "c-2"}}],
						  "content": {"gedcomx": {"child-and-parents-relationships": [
						   {"id": "c-2", "child": {"resourceId": "TEST-BBB"}}]}}},
						 {"changeInfo": [{"removed": {"resourceId": "c-3"}}],
						  "content": {"gedcomx": {"persons": [{"id": "c-3", "sources": [{}]}]}}}]}""",
						(client) -> new FamilySearchHistory(client).changes(TOKEN, ID, null)));
	}

	@ParameterizedTest
	@MethodSource
	void answersWithoutOptionalPartsFitTheSchema(Object view) {
		assertFitsSchema(view);
	}

	static Stream<Object> answersWithoutOptionalPartsFitTheSchema() {
		EditView.Source emptySource = new EditView.Source(null, null, null, null);
		MergeView.Item unknown = new MergeView.Item("TEST-1", null, null);
		return Stream.of(new EditView.Result("Done", null, null),
				new EditView.Result("Done", ID, Content.of(emptySource)),
				new EditView.Result("Done", ID, Content.of(new PersonView.FactView(null, null, null, null, null, null))),
				new EditView.Result("Done", ID,
						Content.of(new PersonView.NameView(null, null, null, null, null, null, false))),
				new EditView.Result("Done", ID, Content.of(new AttachmentsView.NoteView(null, null, null))),
				new EditView.Result("Done", ID, Content.of(new AttachmentsView.MemoryView(null, null, null, null))),
				new EditView.Result("Done", ID, Content.ofSex(null)),
				new EditView.Result("Done", ID, Content.ofTags(List.of("Name"))),
				new CreationView("Done", null, List.of()),
				new MergeView(ID, "TEST-BBB", false, null, List.of(), List.of(), List.of()),
				new MergeView(ID, "TEST-BBB", true, null, List.of(unknown), List.of(unknown),
						List.of(new MergeView.Conflict(unknown, unknown))),
				new DifferentPeopleView(ID, List.of(new DifferentPeopleView.Mark(null, null))));
	}

	private static Arguments read(String name, String response, Function<RestClient, Object> read) {
		return arguments(Named.of(name, response), Named.of(name, read));
	}

	/**
	 * Does what Spring AI and the MCP SDK do with the answer of a tool.
	 */
	private void assertFitsSchema(Object view) {
		Map<String, Object> schema = this.json.fromJsonToMap(McpJsonSchemaGenerator.generateFromClass(view.getClass()));
		Object structured = this.json.fromJson(this.json.toJson(view), Map.class);

		ValidationResponse validation = this.validator.validate(schema, structured);

		assertThat(validation.valid()).as(validation.errorMessage()).isTrue();
	}

}
