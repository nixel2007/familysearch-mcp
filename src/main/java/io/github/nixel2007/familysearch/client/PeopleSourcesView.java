package io.github.nixel2007.familysearch.client;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.nixel2007.familysearch.client.PeopleView.Failure;

/**
 * Sources of many people at once. Every requested id is either in {@code people} or in
 * {@code failed}. One source is often attached to several people, so it is described once
 * and the people refer to it by {@code descriptionId}.
 */
public record PeopleSourcesView(List<PersonSources> people, List<Description> sources, List<Failure> failed) {

	/**
	 * {@code id} differs from {@code requestedId} if the person was merged into another
	 * one.
	 */
	public record PersonSources(String id, String requestedId, List<Attached> sources) {
	}

	/**
	 * There can be many of these, so empty fields are left out.
	 */
	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	public record Attached(String referenceId, String descriptionId, List<String> tags) {
	}

	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	public record Description(String descriptionId, String title, String url, String recordDate, String recordPlace,
			String entryFor, String citation, String note) {
	}

}
