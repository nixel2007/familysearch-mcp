package io.github.nixel2007.familysearch.client;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonInclude.Include;
import org.jspecify.annotations.Nullable;

/**
 * A person from the shared FamilySearch tree in a form that suits the model.
 */
@JsonInclude(Include.NON_NULL)
public record PersonView(String id, @Nullable String name, @Nullable String gender, boolean living,
		@Nullable String lifespan, List<NameView> names, List<FactView> facts, String url) {

	/**
	 * A name. The {@code id} is needed to change or delete it later. {@code givenLatin}
	 * and {@code surnameLatin} are there if the name is also written in Latin letters.
	 */
	@JsonInclude(Include.NON_NULL)
	public record NameView(@Nullable String id, @Nullable String type, @Nullable String language,
			@Nullable String given, @Nullable String surname, @Nullable String givenLatin,
			@Nullable String surnameLatin, @Nullable String fullText, boolean preferred) {

		NameView(String id, String type, String language, String given, String surname, String fullText,
				boolean preferred) {
			this(id, type, language, given, surname, null, null, fullText, preferred);
		}

	}

	/**
	 * A fact. The {@code id} is needed to change or delete it later. {@code dateFormal}
	 * is how FamilySearch understood the date. {@code placeId} and {@code placeStandard}
	 * say which place of the FamilySearch directory the fact is linked to, if any.
	 */
	@JsonInclude(Include.NON_NULL)
	public record FactView(@Nullable String id, @Nullable String type, @Nullable String value, @Nullable String date,
			@Nullable String dateFormal, @Nullable String place, @Nullable String placeId,
			@Nullable String placeStandard) {

		FactView(String id, String type, String value, String date, String dateFormal, String place) {
			this(id, type, value, date, dateFormal, place, null, null);
		}

	}

}
