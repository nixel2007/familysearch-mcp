package io.github.nixel2007.familysearch.client;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonInclude.Include;
import org.jspecify.annotations.Nullable;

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

	@JsonInclude(Include.NON_NULL)
	public record PersonHit(@Nullable String id, @Nullable String name, @Nullable String gender,
			@Nullable String birthDate, @Nullable String birthPlace, @Nullable String deathDate,
			@Nullable String deathPlace, String url) {
	}

	public record Places(List<PlaceHit> places) {
	}

	@JsonInclude(Include.NON_NULL)
	public record PlaceHit(@Nullable String id, @Nullable String name, @Nullable String type,
			@Nullable Double latitude, @Nullable Double longitude) {
	}

	public record Records(long total, List<RecordHit> records) {
	}

	@JsonInclude(Include.NON_NULL)
	public record RecordHit(@Nullable String id, @Nullable String name, @Nullable String title,
			@Nullable String collection, @Nullable String date, @Nullable String place, List<String> otherPeople,
			String url) {
	}

	/**
	 * A whole indexed record with everyone named in it.
	 */
	@JsonInclude(Include.NON_NULL)
	public record RecordView(String id, @Nullable String title, @Nullable String collection,
			@Nullable String citation, @Nullable String date, @Nullable String place, List<RecordPerson> people,
			@Nullable String imageUrl, String url) {
	}

	@JsonInclude(Include.NON_NULL)
	public record RecordPerson(@Nullable String name, @Nullable String gender, List<PersonView.FactView> facts) {
	}

}
