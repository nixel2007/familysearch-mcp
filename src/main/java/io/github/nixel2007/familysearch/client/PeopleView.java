package io.github.nixel2007.familysearch.client;

import java.util.List;

import io.github.nixel2007.familysearch.client.FamilySearchException.Reason;
import io.github.nixel2007.familysearch.client.PersonView.FactView;
import io.github.nixel2007.familysearch.client.PersonView.NameView;

/**
 * Many people at once. Every requested id is either in {@code people} or in
 * {@code failed}.
 */
public record PeopleView(List<Card> people, List<Failure> failed) {

	/**
	 * A person with relatives by id only. {@code id} differs from {@code requestedId} if
	 * the person was merged into another one. The relatives are {@code null} if they were
	 * not asked for and empty if there are none.
	 */
	public record Card(String id, String requestedId, String gender, boolean living, List<NameView> names,
			List<FactView> facts, List<Parents> parents, List<Spouse> spouses, List<Child> children) {
	}

	public record Parents(String relationshipId, String parent1Id, String parent1Type, String parent2Id,
			String parent2Type) {
	}

	public record Spouse(String relationshipId, String spouseId, List<FactView> facts) {
	}

	public record Child(String relationshipId, String childId, String otherParentId) {
	}

	public record Failure(String id, Reason reason) {
	}

}
