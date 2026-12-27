package io.github.nixel2007.familysearch.client;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonInclude.Include;
import org.jspecify.annotations.Nullable;

/**
 * What FamilySearch itself takes for the same person.
 */
public final class MatchesView {

	private MatchesView() {
	}

	public record Duplicates(String personId, List<Duplicate> duplicates) {
	}

	/**
	 * @param confidence from 1 to 5, the higher the surer
	 * @param status Pending, Accepted or Rejected
	 */
	@JsonInclude(Include.NON_NULL)
	public record Duplicate(@Nullable String id, @Nullable String name, @Nullable String gender,
			@Nullable String birthDate, @Nullable String birthPlace, @Nullable String deathDate,
			@Nullable String deathPlace, @Nullable Integer confidence, @Nullable Double score, @Nullable String status,
			String url) {
	}

	public record RecordHints(String personId, List<RecordHint> hints) {
	}

	/**
	 * Nothing from the record itself: FamilySearch lets apps show only the title of a
	 * hinted record and the confidence.
	 * @param confidence from 1 to 5, the higher the surer
	 * @param status Pending, Accepted or Rejected
	 */
	@JsonInclude(Include.NON_NULL)
	public record RecordHint(String id, @Nullable String title, @Nullable Integer confidence, @Nullable Double score,
			@Nullable String status, String url) {
	}

}
