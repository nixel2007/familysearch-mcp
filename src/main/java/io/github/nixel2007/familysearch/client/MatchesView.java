package io.github.nixel2007.familysearch.client;

import java.util.List;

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
	public record Duplicate(String id, String name, String gender, String birthDate, String birthPlace,
			String deathDate, String deathPlace, Integer confidence, Double score, String status, String url) {
	}

	public record RecordHints(String personId, List<RecordHint> hints) {
	}

	/**
	 * Nothing from the record itself: FamilySearch lets apps show only the title of a
	 * hinted record and the confidence.
	 * @param confidence from 1 to 5, the higher the surer
	 * @param status Pending, Accepted or Rejected
	 */
	public record RecordHint(String id, String title, Integer confidence, Double score, String status, String url) {
	}

}
