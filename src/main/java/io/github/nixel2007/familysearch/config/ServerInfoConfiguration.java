package io.github.nixel2007.familysearch.config;

import java.util.List;

import io.modelcontextprotocol.server.McpServer.StatelessSyncSpecification;
import io.modelcontextprotocol.spec.McpSchema.Icon;
import io.modelcontextprotocol.spec.McpSchema.Implementation;

import org.springframework.ai.mcp.customizer.McpServerCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * How the server introduces itself to a client: title, description and instructions for
 * the model.
 */
@Configuration(proxyBeanMethods = false)
class ServerInfoConfiguration {

	private static final String DESCRIPTION = "Genealogy on FamilySearch: read and edit the shared family tree, "
			+ "sources and notes, and search people, places and historical records.";

	private static final String INSTRUCTIONS = """
			This server works with FamilySearch on behalf of the signed-in user, in their own account.

			Searching. search_tree finds people in the shared tree, search_records finds indexed records (church \
			books, censuses, revision lists), search_places finds places. Fewer conditions give a wider search: if \
			nothing turns up, drop the place or the year and try another spelling. Church books often record a child \
			without a surname, so search by the father too. For someone already in the tree, find_duplicates and \
			find_record_hints return what FamilySearch itself takes for a match.

			Reading. get_person returns names and facts with their ids, get_relatives the family with relationship \
			ids, get_people both for up to 100 people at once; get_sources, get_notes and get_memories return what is attached. get_record reads a whole record and \
			links to the scan. The index can be wrong, so draw conclusions from the scan.

			Editing. The tree is shared and others see every edit. Check search_tree before creating a person (create_person \
			stops and lists possible duplicates if FamilySearch finds any) and \
			get_relatives before adding a relationship. To change a fact, name or note, pass its id, otherwise a \
			second one appears. Only save_fact, save_couple_fact and save_name are safe to repeat after a failed call: \
			they add nothing if exactly the same is there already. In reason, name the \
			source the edit rests on. When adding a source, tag what it supports. Changing or deleting a fact, a name, \
			a note or a source returns the previous content in before, so the edit can be undone.

			Undoing. get_changes shows the change history. To undo an edit, save the values from before under the same \
			id; for a fact of a couple that is save_couple_fact with the relationship id and the fact id, never a new \
			relationship. Undo an added relationship by deleting it and a deleted one by linking the people from \
			before again. If a person in a relationship was replaced, link the right people, save the other facts of \
			the couple there too, and only then delete the wrong relationship; look at get_relatives first. \
			restore_change brings back a deleted name or fact, restore_person someone deleted or merged, and \
			undo_merge takes back a whole merge.

			Duplicates and files. compare_people shows what merging two people would do, merge_people merges them, \
			mark_not_a_match records that they are different people. \
			create_upload_link gives a link to send a scan or photo to, add_story attaches a text. Memories are \
			public.

			Keep names, dates and places in the language of the source. Next to the text of a place give its id from \
			search_places, choosing the place as it was at the date of the event. If there is no session or it has \
			expired, the user needs to sign in to familysearch.org again or use this server's /session page.
			""";

	@Bean
	McpServerCustomizer<StatelessSyncSpecification> serverInfo(@Value("${spring.ai.mcp.server.name}") String name,
			@Value("${spring.ai.mcp.server.version:1.0.0}") String version, AppProperties properties) {
		List<Icon> icons = List.of(
				Icon.builder(properties.publicUrl() + "/icon.svg").mimeType("image/svg+xml").sizes(List.of("any")).build(),
				Icon.builder(properties.publicUrl() + "/icon-192.png")
					.mimeType("image/png")
					.sizes(List.of("192x192"))
					.build());
		return (server) -> server
			.serverInfo(Implementation.builder(name, version)
				.title("FamilySearch")
				.description(DESCRIPTION)
				.icons(icons)
				.websiteUrl("https://github.com/nixel2007/familysearch-mcp")
				.build())
			.instructions(INSTRUCTIONS);
	}

}
