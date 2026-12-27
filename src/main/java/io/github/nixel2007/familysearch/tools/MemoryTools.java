package io.github.nixel2007.familysearch.tools;

import io.github.nixel2007.familysearch.client.EditView.Result;
import io.github.nixel2007.familysearch.client.FamilySearchMemories;
import io.github.nixel2007.familysearch.client.FamilySearchMemories.Memory;
import io.github.nixel2007.familysearch.config.AppProperties;
import io.github.nixel2007.familysearch.session.FamilySearchSession;
import io.github.nixel2007.familysearch.upload.UploadLinks;

import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

@Component
class MemoryTools {

	private static final String PUBLIC = " Memories are public, so upload only what may be published.";

	private static final String PERSON_ID = "Person id, e.g. KWCB-XXX";

	private final FamilySearchMemories memories;

	private final FamilySearchSession session;

	private final UploadLinks links;

	private final AppProperties properties;

	MemoryTools(FamilySearchMemories memories, FamilySearchSession session, UploadLinks links,
			AppProperties properties) {
		this.memories = memories;
		this.session = session;
		this.links = links;
		this.properties = properties;
	}

	record UploadLink(String url, String command, long validMinutes) {
	}

	@McpTool(generateOutputSchema = true, name ="create_upload_link", title = "Upload photo or document",
			description = "Gives a single-use link for attaching a scan, photo, PDF or audio file of up to 15 MB to a "
					+ "person. Send the file itself to the link with the returned command." + PUBLIC,
			annotations = @McpTool.McpAnnotations(destructiveHint = false))
	UploadLink createUploadLink(@McpToolParam(description = PERSON_ID, required = true) String personId,
			@McpToolParam(description = "Title of the memory", required = true) String title,
			@McpToolParam(description = "What is shown and where it comes from", required = false) String description,
			@McpToolParam(description = "Photo, Document, Story or Audio. A scan of a record is a Document",
					required = false) String type) {
		Memory memory = new Memory(personId, title, description, type);
		this.memories.validate(memory);
		String url = this.properties.publicUrl() + "/api/memories/" + this.links.create(this.session.email(), memory);
		return new UploadLink(url,
				"curl --fail-with-body -H 'Content-Type: image/jpeg' --data-binary @scan.jpg '" + url + "'",
				UploadLinks.LIFETIME.toMinutes());
	}

	@McpTool(generateOutputSchema = true, name ="add_story", title = "Add story",
			description = "Attaches a story, a titled text, to a person's memories. The short biography on the person's "
					+ "page is the LifeSketch fact instead." + PUBLIC,
			annotations = @McpTool.McpAnnotations(destructiveHint = false))
	Result addStory(@McpToolParam(description = PERSON_ID, required = true) String personId,
			@McpToolParam(description = "Title of the story", required = true) String title,
			@McpToolParam(description = "Text of the story", required = true) String text) {
		return this.memories.addStory(this.session.token(), personId, title, text);
	}

	@McpTool(generateOutputSchema = true, name ="delete_memory", title = "Delete memory",
			description = "Deletes a photo, document or story for good, for every person it is attached to. Only what "
					+ "the session owner uploaded can be deleted.")
	Result deleteMemory(@McpToolParam(description = "Memory id from get_memories", required = true) String memoryId,
			@McpToolParam(description = "Why it is deleted", required = true) String reason) {
		return this.memories.delete(this.session.token(), memoryId, reason);
	}

}
