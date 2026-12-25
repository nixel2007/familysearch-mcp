package io.github.nixel2007.familysearch.client;

import java.util.List;

/**
 * Человек из общего дерева FamilySearch в виде, удобном для модели.
 */
public record PersonView(String id, String name, String gender, boolean living, String lifespan,
		List<String> otherNames, List<FactView> facts, String url) {

	/**
	 * Факт. {@code id} нужен, чтобы потом этот факт изменить или удалить.
	 */
	public record FactView(String id, String type, String value, String date, String place) {
	}

}
