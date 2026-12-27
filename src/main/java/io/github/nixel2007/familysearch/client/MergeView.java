package io.github.nixel2007.familysearch.client;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonInclude.Include;
import org.jspecify.annotations.Nullable;

/**
 * What merging a duplicate into another person would do. If FamilySearch does not allow
 * the merge, {@code obstacle} says why.
 */
@JsonInclude(Include.NON_NULL)
public record MergeView(String survivorId, String duplicateId, boolean allowed, @Nullable String obstacle,
		List<Item> onlyInSurvivor, List<Item> onlyInDuplicate, List<Conflict> conflicts) {

	/**
	 * A name, fact, sex, relationship, source or note. The content is known for names,
	 * facts and sex, the rest is only named by its kind.
	 */
	@JsonInclude(Include.NON_NULL)
	public record Item(String id, @Nullable String kind, @Nullable Content content) {
	}

	/**
	 * Both people have it, but only one can stay.
	 */
	public record Conflict(Item survivor, Item duplicate) {
	}

	/**
	 * What differs from the usual merge, which keeps the survivor's side of every
	 * conflict and copies everything only the duplicate has.
	 */
	public record Choices(List<String> takeFromDuplicate, List<String> leaveOut) {

		public Choices {
			takeFromDuplicate = (takeFromDuplicate != null) ? List.copyOf(takeFromDuplicate) : List.of();
			leaveOut = (leaveOut != null) ? List.copyOf(leaveOut) : List.of();
		}

	}

}
