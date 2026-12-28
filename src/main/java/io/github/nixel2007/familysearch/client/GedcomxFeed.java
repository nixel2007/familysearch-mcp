package io.github.nixel2007.familysearch.client;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonFormat.Feature;
import io.github.nixel2007.familysearch.client.GedcomxDocument.ResourceReference;

/**
 * A list of GEDCOM X documents: search results or a change history.
 */
record GedcomxFeed(Long results, List<Entry> entries, Links links) {

	static final GedcomxFeed EMPTY = new GedcomxFeed(null, null, null);

	GedcomxFeed {
		results = (results != null) ? results : 0;
		entries = (entries != null) ? entries : List.of();
		links = (links != null) ? links : Links.NONE;
	}

	/**
	 * @param updated comes in milliseconds
	 */
	record Entry(String id, String title,
			@JsonFormat(without = Feature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS) Instant updated,
			List<Contributor> contributors, List<ChangeInfo> changeInfo, Double score, Integer confidence,
			List<MatchInfo> matchInfo, Content content, Links links) {

		Entry {
			updated = (updated != null) ? updated : Instant.EPOCH;
			matchInfo = (matchInfo != null) ? matchInfo : List.of();
			contributors = (contributors != null) ? contributors : List.of();
			changeInfo = (changeInfo != null) ? changeInfo : List.of();
			links = (links != null) ? links : Links.NONE;
		}

		GedcomxDocument document() {
			return (this.content != null && this.content.gedcomx() != null) ? this.content.gedcomx()
					: GedcomxDocument.EMPTY;
		}

	}

	record Content(GedcomxDocument gedcomx) {
	}

	record Contributor(String name) {
	}

	/**
	 * What people decided about a match.
	 */
	record MatchInfo(String status) {
	}

	/**
	 * Refers to the people or relationships in the entry's document that show the state
	 * before and after the change.
	 */
	record ChangeInfo(String operation, String reason, ResourceReference original, ResourceReference removed,
			ResourceReference resulting) {

		static final ChangeInfo UNKNOWN = new ChangeInfo(null, null, null, null, null);

		String beforeId() {
			ResourceReference before = (this.original != null) ? this.original : this.removed;
			return (before != null) ? before.resourceId() : null;
		}

		String afterId() {
			return (this.resulting != null) ? this.resulting.resourceId() : null;
		}

	}

	record Links(Link next, Link restore) {

		static final Links NONE = new Links(null, null);

	}

	record Link(String href) {
	}

}
