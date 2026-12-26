package io.github.nixel2007.familysearch.client;

import java.util.List;

/**
 * Who is marked as not being the same person, so that they are not offered as duplicates.
 */
public record DifferentPeopleView(String personId, List<Mark> marks) {

	public record Mark(String personId, String reason) {
	}

}
