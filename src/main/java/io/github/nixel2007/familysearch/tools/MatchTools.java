package io.github.nixel2007.familysearch.tools;

import io.github.nixel2007.familysearch.client.FamilySearchClient;
import io.github.nixel2007.familysearch.client.MatchesView;
import io.github.nixel2007.familysearch.session.FamilySearchSession;

import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

@Component
class MatchTools {

	private static final String PERSON_ID = "Person id from the address of their page, e.g. KWCB-XXX";

	private static final String LIMIT = "How many results to return, 1 to 50 (default 10)";

	private final FamilySearchClient client;

	private final FamilySearchSession session;

	MatchTools(FamilySearchClient client, FamilySearchSession session) {
		this.client = client;
		this.session = session;
	}

	@McpTool(generateOutputSchema = true, name ="find_duplicates", title = "Find possible duplicates",
			description = "People in the shared tree whom FamilySearch takes for the same person, with its confidence "
					+ "from 1 to 5. This is a guess: check it with compare_people and the sources before merging. An "
					+ "empty list does not prove there are no duplicates, so try search_tree too.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	MatchesView.Duplicates findDuplicates(@McpToolParam(description = PERSON_ID, required = true) String personId,
			@McpToolParam(description = "Whether to add the matches people have already rejected. Default false",
					required = false) Boolean includeResolved,
			@McpToolParam(description = LIMIT, required = false) Integer limit) {
		return this.client.duplicates(this.session.token(), personId, Boolean.TRUE.equals(includeResolved), limit);
	}

	@McpTool(generateOutputSchema = true, name ="find_record_hints", title = "Find record hints",
			description = "Historical records that FamilySearch takes for records of this person, with its confidence "
					+ "from 1 to 5. This is a guess: read the record with get_record and check the scan. Few records "
					+ "are indexed, so an empty list does not mean there are none; try search_records too.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	MatchesView.RecordHints findRecordHints(@McpToolParam(description = PERSON_ID, required = true) String personId,
			@McpToolParam(description = "Whether to add the hints people have already accepted or rejected. Default "
					+ "false", required = false) Boolean includeResolved,
			@McpToolParam(description = LIMIT, required = false) Integer limit) {
		return this.client.recordHints(this.session.token(), personId, Boolean.TRUE.equals(includeResolved), limit);
	}

}
