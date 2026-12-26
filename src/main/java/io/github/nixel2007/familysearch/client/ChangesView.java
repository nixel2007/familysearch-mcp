package io.github.nixel2007.familysearch.client;

import java.time.Instant;
import java.util.List;

/**
 * Change history of a person, newest first. {@code next} asks for older changes and is
 * {@code null} when there are none.
 */
public record ChangesView(String personId, List<Change> changes, String next) {

	/**
	 * One change. {@code before} and {@code after} are known for names, facts and sex.
	 */
	public record Change(String id, String title, Instant date, String author, String reason, Content before,
			Content after, boolean restorable) {
	}

}
