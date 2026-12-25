package io.github.nixel2007.familysearch.tools;

import io.github.nixel2007.familysearch.client.FamilySearchClient;
import io.github.nixel2007.familysearch.client.PersonView;
import io.github.nixel2007.familysearch.session.FamilySearchSession;

import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

@Component
class PersonTools {

	private final FamilySearchClient client;

	private final FamilySearchSession session;

	PersonTools(FamilySearchClient client, FamilySearchSession session) {
		this.client = client;
		this.session = session;
	}

	@McpTool(name = "get_person", title = "Человек из дерева FamilySearch",
			description = "Читает человека из общего дерева FamilySearch: имена, пол, жив ли, все факты с датами, "
					+ "местами и id. Дерево правят все желающие, поэтому сведения из него нужно проверять "
					+ "по источникам.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	PersonView getPerson(@McpToolParam(description = "Id человека из адреса его страницы, например KWCB-XXX",
			required = true) String personId) {
		return this.client.person(this.session.token(), personId);
	}

}
