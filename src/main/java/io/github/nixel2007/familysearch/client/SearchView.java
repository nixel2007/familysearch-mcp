package io.github.nixel2007.familysearch.client;

import java.util.List;

/**
 * Search queries and what they find.
 */
public final class SearchView {

	private SearchView() {
	}

	/**
	 * Search conditions; empty fields are left out of the request. Parents and spouse are
	 * written as "Given Surname".
	 */
	public record Query(String givenName, String surname, String sex, Integer birthYear, String birthPlace,
			Integer deathYear, String deathPlace, String father, String mother, String spouse, String collectionId,
			Integer limit) {
	}

	public record People(long total, List<PersonHit> people) {
	}

	public record PersonHit(String id, String name, String gender, String birthDate, String birthPlace,
			String deathDate, String deathPlace, String url) {
	}

	public record Places(List<PlaceHit> places) {
	}

	public record PlaceHit(String id, String name, String type, Double latitude, Double longitude) {
	}

	public record Records(long total, List<RecordHit> records) {
	}

	public record RecordHit(String id, String name, String title, String collection, String date, String place,
			List<String> otherPeople, String url) {
	}

	/**
	 * A whole indexed record with everyone named in it.
	 */
	public record RecordView(String id, String title, String collection, String citation, String date, String place,
			List<RecordPerson> people, String imageUrl, String url) {
	}

	public record RecordPerson(String name, String gender, List<PersonView.FactView> facts) {
	}

}
