package io.github.nixel2007.familysearch.client;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonInclude.Include;
import org.jspecify.annotations.Nullable;

/**
 * What an edit takes and what it returns. When changing something that exists,
 * {@code null} leaves a field as it was and an empty string clears it.
 */
public final class EditView {

	private EditView() {
	}

	/**
	 * {@code dateFormal} is a date in GEDCOM X format, such as {@code +1910-02-06}.
	 * {@code place} is text from the source, {@code placeId} links it to the FamilySearch
	 * place directory.
	 */
	public record Fact(String type, String date, String dateFormal, String place, String placeId, String value) {

		public Fact(String type, String date, String dateFormal, String place, String value) {
			this(type, date, dateFormal, place, null, value);
		}

	}

	/**
	 * A name. {@code language} is a tag such as {@code ru} or {@code ru-Latn}.
	 * {@code givenLatin} and {@code surnameLatin} are the same name in Latin letters.
	 */
	public record Name(String type, String language, String given, String surname, String givenLatin,
			String surnameLatin, Boolean preferred) {

		public Name(String type, String language, String given, String surname, Boolean preferred) {
			this(type, language, given, surname, null, null, preferred);
		}

	}

	public record NewPerson(String nameLanguage, String given, String surname, String givenLatin, String surnameLatin,
			String sex, boolean living, Fact birth, Fact death) {

		public NewPerson(String nameLanguage, String given, String surname, String sex, boolean living, Fact birth,
				Fact death) {
			this(nameLanguage, given, surname, null, null, sex, living, birth, death);
		}

	}

	@JsonInclude(Include.NON_NULL)
	public record Source(@Nullable String title, @Nullable String url, @Nullable String citation,
			@Nullable String note) {
	}

	/**
	 * {@code before} is the previous content, so that the edit can be undone.
	 */
	@JsonInclude(Include.NON_NULL)
	public record Result(String done, @Nullable String id, @Nullable Content before) {
	}

}
