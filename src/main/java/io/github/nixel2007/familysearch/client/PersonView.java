package io.github.nixel2007.familysearch.client;

import java.util.List;

/**
 * Человек из общего дерева FamilySearch в виде, удобном для модели.
 */
public record PersonView(String id, String name, String gender, boolean living, String lifespan,
		List<NameView> names, List<FactView> facts, String url) {

	/**
	 * Имя. {@code id} нужен, чтобы потом это имя изменить или удалить.
	 */
	public record NameView(String id, String type, String given, String surname, String fullText,
			boolean preferred) {
	}

	/**
	 * Факт. {@code id} нужен, чтобы потом этот факт изменить или удалить.
	 */
	public record FactView(String id, String type, String value, String date, String place) {
	}

}
