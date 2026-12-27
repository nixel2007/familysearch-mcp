package io.github.nixel2007.familysearch.client;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonInclude.Include;
import org.jspecify.annotations.Nullable;

/**
 * Change history of a person, newest first. {@code next} asks for older changes and is
 * {@code null} when there are none.
 */
@JsonInclude(Include.NON_NULL)
public record ChangesView(String personId, List<Change> changes, @Nullable String next) {

	/**
	 * One change. {@code before} and {@code after} are known for names, facts and sex.
	 */
	@JsonInclude(Include.NON_NULL)
	public record Change(@Nullable String id, @Nullable String title, @Nullable Instant date, @Nullable String author,
			@Nullable String reason, @Nullable Content before, @Nullable Content after, boolean restorable) {
	}

}
