package io.github.nixel2007.familysearch.client;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonInclude.Include;
import org.jspecify.annotations.Nullable;

/**
 * Who is marked as not being the same person, so that they are not offered as duplicates.
 */
public record DifferentPeopleView(String personId, List<Mark> marks) {

	@JsonInclude(Include.NON_NULL)
	public record Mark(@Nullable String personId, @Nullable String reason) {
	}

}
