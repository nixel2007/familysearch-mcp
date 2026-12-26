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

	private static final String PERSON_ID = "Id человека из адреса его страницы, например KWCB-XXX";

	private final FamilySearchClient client;

	private final FamilySearchSession session;

	PersonTools(FamilySearchClient client, FamilySearchSession session) {
		this.client = client;
		this.session = session;
	}

	@McpTool(name = "get_person", title = "Человек из дерева FamilySearch",
			description = "Читает человека из общего дерева FamilySearch: имена, пол, жив ли, все факты с датами, "
					+ "местами и id. Биография — это факт LifeSketch. Дерево правят все желающие, поэтому сведения "
					+ "из него нужно проверять по источникам.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	PersonView getPerson(@McpToolParam(description = PERSON_ID, required = true) String personId) {
		return this.client.person(this.session.token(), personId);
	}

	@McpTool(name = "get_relatives", title = "Родственники",
			description = "Родители, супруги, дети, братья и сёстры человека из дерева, с id связей и видом родства. "
					+ "В siblings попадают дети тех же родителей.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	RelativesView getRelatives(@McpToolParam(description = PERSON_ID, required = true) String personId) {
		return this.client.relatives(this.session.token(), personId);
	}

	@McpTool(name = "get_sources", title = "Источники человека",
			description = "Источники, прикреплённые к человеку: название, ссылка, цитата и примечание.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	AttachmentsView.Sources getSources(@McpToolParam(description = PERSON_ID, required = true) String personId) {
		return this.client.sources(this.session.token(), personId);
	}

	@McpTool(name = "get_notes", title = "Заметки о человеке",
			description = "Заметки, оставленные на странице человека в дереве.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	AttachmentsView.Notes getNotes(@McpToolParam(description = PERSON_ID, required = true) String personId) {
		return this.client.notes(this.session.token(), personId);
	}

	@McpTool(name = "get_memories", title = "Воспоминания о человеке",
			description = "Фотографии, документы и истории, прикреплённые к человеку: название, тип и ссылка.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	AttachmentsView.Memories getMemories(@McpToolParam(description = PERSON_ID, required = true) String personId) {
		return this.client.memories(this.session.token(), personId);
	}

}
