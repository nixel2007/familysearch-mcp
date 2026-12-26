package io.github.nixel2007.familysearch.client;

import java.util.List;

/**
 * What is attached to a person: sources, notes and memories.
 */
public final class AttachmentsView {

	private AttachmentsView() {
	}

	public record Sources(String personId, List<SourceView> sources) {
	}

	/**
	 * {@code referenceId} is the link to the person, {@code descriptionId} the source
	 * itself. {@code tags} say what about the person it supports: vital
	 * information by name, any other fact or name by its id.
	 */
	public record SourceView(String referenceId, String descriptionId, String title, String url, String citation,
			String note, List<String> tags) {
	}

	public record Notes(String personId, List<NoteView> notes) {
	}

	public record NoteView(String id, String subject, String text) {
	}

	public record Memories(String personId, List<MemoryView> memories) {
	}

	public record MemoryView(String id, String title, String mediaType, String url) {
	}

}
