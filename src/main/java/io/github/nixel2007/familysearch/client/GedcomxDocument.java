package io.github.nixel2007.familysearch.client;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.util.StringUtils;

/**
 * What an edit sends to FamilySearch. Empty fields are left out of the JSON, so a
 * document only mentions what it changes.
 */
record GedcomxDocument(List<Person> persons, List<Couple> relationships,
		List<ChildAndParents> childAndParentsRelationships, List<SourceDescription> sourceDescriptions,
		List<Merge> merges) {

	static final String GEDCOMX = "http://gedcomx.org/";

	static GedcomxDocument of(Person person) {
		return new GedcomxDocument(List.of(person), null, null, null, null);
	}

	static GedcomxDocument of(Couple couple) {
		return new GedcomxDocument(null, List.of(couple), null, null, null);
	}

	static GedcomxDocument of(ChildAndParents family) {
		return new GedcomxDocument(null, null, List.of(family), null, null);
	}

	static GedcomxDocument of(SourceDescription source) {
		return new GedcomxDocument(null, null, null, List.of(source), null);
	}

	static GedcomxDocument of(Merge merge) {
		return new GedcomxDocument(null, null, null, null, List.of(merge));
	}

	record Merge(List<ResourceReference> resourcesToCopy, List<ResourceReference> resourcesToDelete) {
	}

	record Person(String id, Boolean living, Gender gender, List<Name> names, List<Fact> facts,
			List<SourceReference> sources, List<Note> notes, Attribution attribution) {

		static Person create(boolean living, Gender gender, Name name, List<Fact> facts, Attribution attribution) {
			return new Person(null, living, gender, List.of(name), facts, null, null, attribution);
		}

		static Person mention(String id, Attribution attribution) {
			return new Person(id, null, null, null, null, null, null, attribution);
		}

		static Person change(String id, Gender gender) {
			return new Person(id, null, gender, null, null, null, null, null);
		}

		static Person change(String id, Name name) {
			return new Person(id, null, null, List.of(name), null, null, null, null);
		}

		static Person change(String id, Fact fact) {
			return new Person(id, null, null, null, List.of(fact), null, null, null);
		}

		static Person change(String id, SourceReference source) {
			return new Person(id, null, null, null, null, List.of(source), null, null);
		}

		static Person change(String id, Note note) {
			return new Person(id, null, null, null, null, null, List.of(note), null);
		}

	}

	record Couple(String id, String type, ResourceReference person1, ResourceReference person2, List<Fact> facts,
			Attribution attribution) {

		static Couple create(ResourceReference person1, ResourceReference person2, List<Fact> facts,
				Attribution attribution) {
			return new Couple(null, GEDCOMX + "Couple", person1, person2, facts, attribution);
		}

		static Couple change(String id, Fact fact) {
			return new Couple(id, null, null, null, List.of(fact), null);
		}

	}

	record ChildAndParents(ResourceReference parent1, List<Fact> parent1Facts, ResourceReference parent2,
			List<Fact> parent2Facts, ResourceReference child, Attribution attribution) {
	}

	record SourceDescription(String id, String about, List<TextValue> titles, List<TextValue> citations,
			List<Note> notes, Attribution attribution) {

		static SourceDescription of(String id, EditView.Source source, Attribution attribution) {
			String note = textOrNull(source.note());
			return new SourceDescription(id, textOrNull(source.url()), TextValue.listOf(source.title()),
					TextValue.listOf(source.citation()),
					(note != null) ? List.of(new Note(null, null, note, null)) : null, attribution);
		}

	}

	record Gender(String type, Attribution attribution) {
	}

	record Name(String id, String type, Boolean preferred, List<NameForm> nameForms, Attribution attribution) {

		static Name of(String id, EditView.Name name, Attribution attribution) {
			List<NamePart> parts = new ArrayList<>();
			if (StringUtils.hasText(name.given())) {
				parts.add(new NamePart(GEDCOMX + "Given", name.given()));
			}
			if (StringUtils.hasText(name.surname())) {
				parts.add(new NamePart(GEDCOMX + "Surname", name.surname()));
			}
			String fullText = parts.stream().map(NamePart::value).collect(Collectors.joining(" "));
			return new Name(id, textOrNull(name.type()), name.preferred(), List.of(new NameForm(fullText, parts)),
					attribution);
		}

		String part(String type) {
			return this.nameForms.getFirst()
				.parts()
				.stream()
				.filter((part) -> part.type().equals(GEDCOMX + type))
				.map(NamePart::value)
				.findFirst()
				.orElse(null);
		}

	}

	record NameForm(String fullText, List<NamePart> parts) {
	}

	record NamePart(String type, String value) {
	}

	record Fact(String id, String type, Date date, Place place, String value, Attribution attribution) {

		static Fact of(String id, String type, EditView.Fact fact, Attribution attribution) {
			return new Fact(id, type, Date.of(fact.date(), fact.dateFormal()), Place.of(fact.place()),
					textOrNull(fact.value()), attribution);
		}

		static Fact ofType(String type) {
			return new Fact(null, type, null, null, null, null);
		}

		boolean saysNothing() {
			return Stream.of(this.date, this.place, this.value).allMatch((part) -> part == null);
		}

	}

	record Date(String original, String formal) {

		static Date of(String original, String formal) {
			if (!StringUtils.hasText(original) && !StringUtils.hasText(formal)) {
				return null;
			}
			return new Date(textOrNull(original), textOrNull(formal));
		}

	}

	record Place(String original) {

		static Place of(String original) {
			return StringUtils.hasText(original) ? new Place(original) : null;
		}

	}

	record Note(String id, String subject, String text, Attribution attribution) {
	}

	record TextValue(String value) {

		static List<TextValue> listOf(String value) {
			return StringUtils.hasText(value) ? List.of(new TextValue(value)) : null;
		}

	}

	record SourceReference(String description, Attribution attribution) {
	}

	record ResourceReference(String resource, String resourceId) {
	}

	record Attribution(String changeMessage) {
	}

	private static String textOrNull(String text) {
		return StringUtils.hasText(text) ? text : null;
	}

}
