package io.github.nixel2007.familysearch.tools;

import io.github.nixel2007.familysearch.client.FamilySearchClient;
import io.github.nixel2007.familysearch.client.SearchView;
import io.github.nixel2007.familysearch.session.FamilySearchSession;

import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

@Component
class SearchTools {

	private static final String GIVEN = "Given name, with patronymic if any";

	private static final String RELATIVE = " as 'Given Surname'; a single word is taken as the given name";

	private static final String LIMIT = "How many results to return, 1 to 50 (default 10)";

	private final FamilySearchClient client;

	private final FamilySearchSession session;

	SearchTools(FamilySearchClient client, FamilySearchSession session) {
		this.client = client;
		this.session = session;
	}

	@McpTool(generateOutputSchema = true, name ="search_tree", title = "Search tree",
			description = "Searches for people in the shared FamilySearch tree. At least one condition is required. "
					+ "A matching name and year do not prove it is the same person.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	SearchView.People searchTree(@McpToolParam(description = GIVEN, required = false) String givenName,
			@McpToolParam(description = "Surname", required = false) String surname,
			@McpToolParam(description = "Male or Female", required = false) String sex,
			@McpToolParam(description = "Birth year", required = false) Integer birthYear,
			@McpToolParam(description = "Birth place", required = false) String birthPlace,
			@McpToolParam(description = "Death year", required = false) Integer deathYear,
			@McpToolParam(description = "Death place", required = false) String deathPlace,
			@McpToolParam(description = "Father" + RELATIVE, required = false) String father,
			@McpToolParam(description = "Mother" + RELATIVE, required = false) String mother,
			@McpToolParam(description = "Spouse" + RELATIVE, required = false) String spouse,
			@McpToolParam(description = LIMIT, required = false) Integer limit) {
		return this.client.searchTree(this.session.token(), new SearchView.Query(givenName, surname, sex, birthYear,
				birthPlace, deathYear, deathPlace, father, mother, spouse, null, limit));
	}

	@McpTool(generateOutputSchema = true, name ="search_records", title = "Search historical records",
			description = "Searches indexed historical records: church books, censuses, revision lists. Years match "
					+ "within 2 years either way. The index was made by people and software, so check a find against "
					+ "the scan (get_record links to it).",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	SearchView.Records searchRecords(@McpToolParam(description = GIVEN, required = false) String givenName,
			@McpToolParam(description = "Surname", required = false) String surname,
			@McpToolParam(description = "Male or Female", required = false) String sex,
			@McpToolParam(description = "Birth year", required = false) Integer birthYear,
			@McpToolParam(description = "Birth place", required = false) String birthPlace,
			@McpToolParam(description = "Death year", required = false) Integer deathYear,
			@McpToolParam(description = "Death place", required = false) String deathPlace,
			@McpToolParam(description = "Father" + RELATIVE, required = false) String father,
			@McpToolParam(description = "Mother" + RELATIVE, required = false) String mother,
			@McpToolParam(description = "Spouse" + RELATIVE, required = false) String spouse,
			@McpToolParam(description = "Collection number, to search only there", required = false) String collectionId,
			@McpToolParam(description = LIMIT, required = false) Integer limit) {
		return this.client.searchRecords(this.session.token(), new SearchView.Query(givenName, surname, sex, birthYear,
				birthPlace, deathYear, deathPlace, father, mother, spouse, collectionId, limit));
	}

	@McpTool(generateOutputSchema = true, name ="get_record", title = "Get historical record",
			description = "Reads a whole record: collection, citation, date, place, everyone named in it with their "
					+ "facts, and a link to the scan if there is one.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	SearchView.RecordView getRecord(
			@McpToolParam(description = "Record id from search_records or from an ark:/61903/1:1:<id> link",
					required = true) String recordId) {
		return this.client.record(this.session.token(), recordId);
	}

	@McpTool(generateOutputSchema = true, name ="search_places", title = "Search places",
			description = "Searches the FamilySearch place directory: full name, type, coordinates and id.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	SearchView.Places searchPlaces(@McpToolParam(description = "Place name", required = true) String name,
			@McpToolParam(description = LIMIT, required = false) Integer limit) {
		return this.client.searchPlaces(this.session.token(), name, limit);
	}

}
