package io.github.nixel2007.familysearch.client;

import java.util.List;

import io.github.nixel2007.familysearch.client.GedcomxDocument.Person;

/**
 * Describes someone who is not in the tree yet, to ask who there is like them. The main
 * source description points to the person in question.
 */
record MatchExample(String description, List<MainSource> sourceDescriptions, List<Person> persons) {

	private static final String PERSON_ID = "example";

	static MatchExample of(Person person) {
		return new MatchExample("#main", List.of(new MainSource("main", "#" + PERSON_ID)),
				List.of(new Person(PERSON_ID, null, null, person.gender(), person.names(), person.facts(), null, null,
						null, null)));
	}

	record MainSource(String id, String about) {
	}

}
