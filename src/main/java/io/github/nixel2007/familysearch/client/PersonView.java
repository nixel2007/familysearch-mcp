package io.github.nixel2007.familysearch.client;

import java.util.List;

/**
 * A person from the shared FamilySearch tree in a form that suits the model.
 */
public record PersonView(String id, String name, String gender, boolean living, String lifespan,
		List<NameView> names, List<FactView> facts, String url) {

	/**
	 * A name. The {@code id} is needed to change or delete it later.
	 */
	public record NameView(String id, String type, String language, String given, String surname, String fullText,
			boolean preferred) {
	}

	/**
	 * A fact. The {@code id} is needed to change or delete it later. {@code dateFormal}
	 * is how FamilySearch understood the date. {@code placeId} and {@code placeStandard}
	 * say which place of the FamilySearch directory the fact is linked to, if any.
	 */
	public record FactView(String id, String type, String value, String date, String dateFormal, String place,
			String placeId, String placeStandard) {

		FactView(String id, String type, String value, String date, String dateFormal, String place) {
			this(id, type, value, date, dateFormal, place, null, null);
		}

	}

}
