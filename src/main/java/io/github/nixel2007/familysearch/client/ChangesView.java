package io.github.nixel2007.familysearch.client;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonInclude.Include;
import io.github.nixel2007.familysearch.client.AttachmentsView.SourceView;
import io.github.nixel2007.familysearch.client.PersonView.FactView;
import io.github.nixel2007.familysearch.client.PersonView.NameView;
import io.github.nixel2007.familysearch.client.RelativesView.CoupleView;
import io.github.nixel2007.familysearch.client.RelativesView.ParentsView;
import org.jspecify.annotations.Nullable;

/**
 * Change history of a person, newest first. {@code next} asks for older changes and is
 * {@code null} when there are none.
 */
@JsonInclude(Include.NON_NULL)
public record ChangesView(String personId, List<Change> changes, @Nullable String next) {

	/**
	 * One change. {@code operation} is Create, Update, Delete or the like. There is no
	 * {@code before} when something is added and no {@code after} when it is deleted.
	 */
	@JsonInclude(Include.NON_NULL)
	public record Change(@Nullable String id, @Nullable String title, @Nullable String operation,
			@Nullable Instant date, @Nullable String author, @Nullable String reason, @Nullable State before,
			@Nullable State after, boolean restorable) {
	}

	/**
	 * What the changed thing looked like. Only one field is filled, and its name tells
	 * what this is. A fact of a couple comes inside {@code couple}.
	 */
	@JsonInclude(Include.NON_NULL)
	public record State(@Nullable FactView fact, @Nullable NameView name, @Nullable String sex,
			@Nullable ParentsView parents, @Nullable CoupleView couple, @Nullable SourceView attachedSource) {

		static State of(FactView fact) {
			return new State(fact, null, null, null, null, null);
		}

		static State of(NameView name) {
			return new State(null, name, null, null, null, null);
		}

		static State ofSex(String sex) {
			return new State(null, null, sex, null, null, null);
		}

		static State of(ParentsView parents) {
			return new State(null, null, null, parents, null, null);
		}

		static State of(CoupleView couple) {
			return new State(null, null, null, null, couple, null);
		}

		static State of(SourceView attachedSource) {
			return new State(null, null, null, null, null, attachedSource);
		}

	}

}
