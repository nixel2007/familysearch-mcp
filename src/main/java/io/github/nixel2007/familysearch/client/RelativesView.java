package io.github.nixel2007.familysearch.client;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonInclude.Include;
import org.jspecify.annotations.Nullable;

/**
 * A person's immediate family. Relationship ids are needed to edit them later.
 */
public record RelativesView(String personId, List<ParentsView> parents, List<SpouseView> spouses,
		List<ParentsView> children, List<ParentsView> siblings) {

	@JsonInclude(Include.NON_NULL)
	public record RelativeView(String id, @Nullable String name, @Nullable String gender, @Nullable String lifespan,
			boolean living) {
	}

	/**
	 * A child-and-parents relationship. Either parent may be missing.
	 */
	@JsonInclude(Include.NON_NULL)
	public record ParentsView(@Nullable String relationshipId, @Nullable RelativeView child,
			@Nullable RelativeView parent1, @Nullable String parent1Type, @Nullable RelativeView parent2,
			@Nullable String parent2Type) {
	}

	@JsonInclude(Include.NON_NULL)
	public record SpouseView(@Nullable String relationshipId, @Nullable RelativeView spouse,
			List<PersonView.FactView> facts) {
	}

}
