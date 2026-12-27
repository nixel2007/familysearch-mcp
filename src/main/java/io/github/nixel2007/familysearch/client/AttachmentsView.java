package io.github.nixel2007.familysearch.client;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonInclude.Include;
import org.jspecify.annotations.Nullable;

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
	@JsonInclude(Include.NON_NULL)
	public record SourceView(@Nullable String referenceId, @Nullable String descriptionId, @Nullable String title,
			@Nullable String url, @Nullable String citation, @Nullable String note, List<String> tags) {
	}

	public record Notes(String personId, List<NoteView> notes) {
	}

	@JsonInclude(Include.NON_NULL)
	public record NoteView(@Nullable String id, @Nullable String subject, @Nullable String text) {
	}

	public record Memories(String personId, List<MemoryView> memories) {
	}

	@JsonInclude(Include.NON_NULL)
	public record MemoryView(@Nullable String id, @Nullable String title, @Nullable String mediaType,
			@Nullable String url) {
	}

}
