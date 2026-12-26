package io.github.nixel2007.familysearch.tools;

import io.github.nixel2007.familysearch.client.AttachmentsView;
import io.github.nixel2007.familysearch.client.FamilySearchClient;
import io.github.nixel2007.familysearch.client.PersonView;
import io.github.nixel2007.familysearch.client.RelativesView;
import io.github.nixel2007.familysearch.session.FamilySearchSession;

import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

@Component
class PersonTools {

	private static final String PERSON_ID = "Person id from the address of their page, e.g. KWCB-XXX";

	private final FamilySearchClient client;

	private final FamilySearchSession session;

	PersonTools(FamilySearchClient client, FamilySearchSession session) {
		this.client = client;
		this.session = session;
	}

	@McpTool(name = "get_person", title = "Get person",
			description = "Reads a person from the shared FamilySearch tree: sex, living status, and all names and "
					+ "facts with their ids. The biography is the LifeSketch fact. Anyone can edit the tree, so "
					+ "check what it says against sources.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	PersonView getPerson(@McpToolParam(description = PERSON_ID, required = true) String personId) {
		return this.client.person(this.session.token(), personId);
	}

	@McpTool(name = "get_relatives", title = "Get relatives",
			description = "Parents, spouses, children and siblings of a person, with relationship ids and kinds of "
					+ "parentage. Siblings are children of the same parents, half-siblings included.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	RelativesView getRelatives(@McpToolParam(description = PERSON_ID, required = true) String personId) {
		return this.client.relatives(this.session.token(), personId);
	}

	@McpTool(name = "get_sources", title = "Get sources",
			description = "Sources attached to a person: title, link, citation and note.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	AttachmentsView.Sources getSources(@McpToolParam(description = PERSON_ID, required = true) String personId) {
		return this.client.sources(this.session.token(), personId);
	}

	@McpTool(name = "get_notes", title = "Get notes", description = "Notes left on a person's page in the tree.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	AttachmentsView.Notes getNotes(@McpToolParam(description = PERSON_ID, required = true) String personId) {
		return this.client.notes(this.session.token(), personId);
	}

	@McpTool(name = "get_memories", title = "Get memories",
			description = "Photos, documents and stories attached to a person: title, type and link.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	AttachmentsView.Memories getMemories(@McpToolParam(description = PERSON_ID, required = true) String personId) {
		return this.client.memories(this.session.token(), personId);
	}

}
