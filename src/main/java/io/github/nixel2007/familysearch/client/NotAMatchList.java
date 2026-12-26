package io.github.nixel2007.familysearch.client;

import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Attribution;

/**
 * Marks that people are not the same person.
 */
record NotAMatchList(List<Declaration> persons) {

	static final NotAMatchList EMPTY = new NotAMatchList(null);

	NotAMatchList {
		persons = (persons != null) ? persons : List.of();
	}

	/**
	 * @param id the other person. The mark has an id of its own, which is only in the link
	 */
	record Declaration(String id, Attribution attribution, Links links) {

		String reason() {
			return (this.attribution != null) ? this.attribution.changeMessage() : null;
		}

		Optional<String> markId() {
			return Optional.ofNullable(this.links)
				.map(Links::nonMatch)
				.map(Link::href)
				.map((href) -> href.replaceFirst("[?#].*", ""))
				.map((path) -> path.substring(path.lastIndexOf('/') + 1));
		}

	}

	record Links(@JsonProperty("non-match") Link nonMatch) {
	}

	record Link(String href) {
	}

}
