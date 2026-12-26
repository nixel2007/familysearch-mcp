package io.github.nixel2007.familysearch.client;

import java.util.List;

/**
 * A person's immediate family. Relationship ids are needed to edit them later.
 */
public record RelativesView(String personId, List<ParentsView> parents, List<SpouseView> spouses,
		List<ParentsView> children, List<ParentsView> siblings) {

	public record RelativeView(String id, String name, String gender, String lifespan, boolean living) {
	}

	/**
	 * A child-and-parents relationship. Either parent may be missing.
	 */
	public record ParentsView(String relationshipId, RelativeView child, RelativeView parent1, String parent1Type,
			RelativeView parent2, String parent2Type) {
	}

	public record SpouseView(String relationshipId, RelativeView spouse, List<PersonView.FactView> facts) {
	}

}
