package io.github.nixel2007.familysearch.tools;

import java.util.List;

import io.github.nixel2007.familysearch.client.AttachmentsView;
import io.github.nixel2007.familysearch.client.FamilySearchClient;
import io.github.nixel2007.familysearch.client.FamilySearchPeople;
import io.github.nixel2007.familysearch.client.PeopleSourcesView;
import io.github.nixel2007.familysearch.client.PeopleView;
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

	private final FamilySearchPeople people;

	private final FamilySearchSession session;

	PersonTools(FamilySearchClient client, FamilySearchPeople people, FamilySearchSession session) {
		this.client = client;
		this.people = people;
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

	@McpTool(name = "get_people", title = "Get many people",
			description = "Reads up to 100 people at once: names, facts and, by id only, parents, spouses with their "
					+ "marriages, and children. Use it instead of many get_person and get_relatives calls. Every id "
					+ "ends up in people or in failed with a reason; read the THROTTLED ones again later. If id "
					+ "differs from requestedId, that person was merged into this one.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	PeopleView getPeople(
			@McpToolParam(description = "From 1 to 100 person ids; repeats are dropped",
					required = true) List<String> personIds,
			@McpToolParam(description = "Whether to add parents, spouses and children. Default true; without them it is "
					+ "much faster and they are null", required = false) Boolean includeRelatives) {
		return this.people.read(this.session.token(), personIds, !Boolean.FALSE.equals(includeRelatives));
	}

	@McpTool(name = "get_relatives", title = "Get relatives",
			description = "Parents, spouses, children and siblings of a person, with relationship ids and kinds of "
					+ "parentage. Siblings are children of the same parents, half-siblings included.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	RelativesView getRelatives(@McpToolParam(description = PERSON_ID, required = true) String personId) {
		return this.client.relatives(this.session.token(), personId);
	}

	@McpTool(name = "get_sources", title = "Get sources",
			description = "Sources attached to a person: title, link, citation, note and tags, which say what the "
					+ "source supports.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	AttachmentsView.Sources getSources(@McpToolParam(description = PERSON_ID, required = true) String personId) {
		return this.client.sources(this.session.token(), personId);
	}

	@McpTool(name = "get_people_sources", title = "Get sources of many people",
			description = "Reads the sources of up to 100 people at once. Use it instead of many get_sources calls. "
					+ "Each source is described once in sources, and people refer to it by descriptionId. recordDate, "
					+ "recordPlace and entryFor tell when, where and about whom the record was made; entryFor is there "
					+ "only if that is someone else, such as a child in whose baptism record a parent is named. Empty "
					+ "fields are left out. Every id ends up in people or in failed with a reason; read the THROTTLED "
					+ "ones again later. If id differs from requestedId, that person was merged into this one.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	PeopleSourcesView getPeopleSources(
			@McpToolParam(description = "From 1 to 100 person ids; repeats are dropped",
					required = true) List<String> personIds,
			@McpToolParam(description = "Whether to add the citations of FamilySearch records, which mostly repeat the "
					+ "title, link and date. Other citations are always there. Default false",
					required = false) Boolean includeCitations) {
		return this.people.sources(this.session.token(), personIds, Boolean.TRUE.equals(includeCitations));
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
