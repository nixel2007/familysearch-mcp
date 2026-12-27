package io.github.nixel2007.familysearch.client;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.nixel2007.familysearch.client.AttachmentsView.MemoryView;
import io.github.nixel2007.familysearch.client.AttachmentsView.NoteView;
import io.github.nixel2007.familysearch.client.PersonView.FactView;
import io.github.nixel2007.familysearch.client.PersonView.NameView;
import org.jspecify.annotations.Nullable;

/**
 * What something says at one moment, for example before an edit. Only one field is
 * filled, and its name tells what this is.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Content(@Nullable FactView fact, @Nullable NameView name, @Nullable String sex,
		EditView.@Nullable Source source, @Nullable List<String> tags, @Nullable NoteView note,
		@Nullable MemoryView memory) {

	static Content of(FactView fact) {
		return new Content(fact, null, null, null, null, null, null);
	}

	static Content of(NameView name) {
		return new Content(null, name, null, null, null, null, null);
	}

	static Content ofSex(String sex) {
		return new Content(null, null, sex, null, null, null, null);
	}

	static Content of(EditView.Source source) {
		return new Content(null, null, null, source, null, null, null);
	}

	static Content ofTags(List<String> tags) {
		return new Content(null, null, null, null, tags, null, null);
	}

	static Content of(NoteView note) {
		return new Content(null, null, null, null, null, note, null);
	}

	static Content of(MemoryView memory) {
		return new Content(null, null, null, null, null, null, memory);
	}

}
