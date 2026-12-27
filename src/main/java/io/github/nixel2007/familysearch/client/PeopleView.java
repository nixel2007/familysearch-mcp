package io.github.nixel2007.familysearch.client;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonInclude.Include;
import io.github.nixel2007.familysearch.client.FamilySearchException.Reason;
import io.github.nixel2007.familysearch.client.PersonView.FactView;
import io.github.nixel2007.familysearch.client.PersonView.NameView;
import org.jspecify.annotations.Nullable;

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
	@JsonInclude(Include.NON_NULL)
	public record Card(String id, String requestedId, @Nullable String gender, boolean living, List<NameView> names,
			List<FactView> facts, @Nullable List<Parents> parents, @Nullable List<Spouse> spouses,
			@Nullable List<Child> children) {
	}

	@JsonInclude(Include.NON_NULL)
	public record Parents(@Nullable String relationshipId, @Nullable String parent1Id, @Nullable String parent1Type,
			@Nullable String parent2Id, @Nullable String parent2Type) {
	}

	@JsonInclude(Include.NON_NULL)
	public record Spouse(@Nullable String relationshipId, @Nullable String spouseId, List<FactView> facts) {
	}

	@JsonInclude(Include.NON_NULL)
	public record Child(@Nullable String relationshipId, @Nullable String childId, @Nullable String otherParentId) {
	}

	public record Failure(String id, Reason reason) {
	}

}
