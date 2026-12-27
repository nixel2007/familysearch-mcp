package io.github.nixel2007.familysearch.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.util.StringUtils;

/**
 * A GEDCOM X document, as FamilySearch sends and takes it. Only the fields this server
 * uses are here. Missing lists are read as empty ones, and empty fields are not written,
 * so an edit only mentions what it changes.
 */
record GedcomxDocument(List<Person> persons, List<Couple> relationships,
		List<ChildAndParents> childAndParentsRelationships, List<SourceDescription> sourceDescriptions,
		List<PlaceDescription> places, List<Merge> merges) {

	static final String GEDCOMX = "http://gedcomx.org/";

	static final GedcomxDocument EMPTY = new GedcomxDocument(null, null, null, null, null, null);

	GedcomxDocument {
		persons = orEmpty(persons);
		relationships = orEmpty(relationships);
		childAndParentsRelationships = orEmpty(childAndParentsRelationships);
		sourceDescriptions = orEmpty(sourceDescriptions);
		places = orEmpty(places);
		merges = orEmpty(merges);
	}

	static GedcomxDocument of(Person person) {
		return new GedcomxDocument(List.of(person), null, null, null, null, null);
	}

	static GedcomxDocument of(Couple couple) {
		return new GedcomxDocument(null, List.of(couple), null, null, null, null);
	}

	static GedcomxDocument of(ChildAndParents family) {
		return new GedcomxDocument(null, null, List.of(family), null, null, null);
	}

	static GedcomxDocument of(SourceDescription source) {
		return new GedcomxDocument(null, null, null, List.of(source), null, null);
	}

	static GedcomxDocument of(Merge merge) {
		return new GedcomxDocument(null, null, null, null, null, List.of(merge));
	}

	Optional<Person> person() {
		return first(this.persons);
	}

	Optional<Person> person(String id) {
		return this.persons.stream().filter((person) -> id != null && id.equals(person.id())).findFirst();
	}

	Optional<SourceDescription> source() {
		return first(this.sourceDescriptions);
	}

	Optional<SourceDescription> source(String id) {
		return this.sourceDescriptions.stream().filter((source) -> id != null && id.equals(source.id())).findFirst();
	}

	Optional<SourceDescription> sourceOfType(String type) {
		return this.sourceDescriptions.stream()
			.filter((source) -> (GEDCOMX + type).equals(source.resourceType()))
			.findFirst();
	}

	/**
	 * A fact or a name: what has an id of its own and is edited on its own.
	 */
	sealed interface Conclusion {

		String id();

	}

	record Merge(List<ResourceReference> resourcesToCopy, List<ResourceReference> resourcesToDelete) {
	}

	record Person(String id, Boolean living, Boolean principal, Gender gender, List<Name> names, List<Fact> facts,
			List<SourceReference> sources, List<Note> notes, Display display, Attribution attribution) {

		Person {
			names = orEmpty(names);
			facts = orEmpty(facts);
			sources = orEmpty(sources);
			notes = orEmpty(notes);
		}

		static Person create(boolean living, Gender gender, Name name, List<Fact> facts, Attribution attribution) {
			return new Person(null, living, null, gender, List.of(name), facts, null, null, null, attribution);
		}

		static Person mention(String id, Attribution attribution) {
			return new Person(id, null, null, null, null, null, null, null, null, attribution);
		}

		static Person change(String id, Gender gender) {
			return new Person(id, null, null, gender, null, null, null, null, null, null);
		}

		static Person change(String id, Name name) {
			return new Person(id, null, null, null, List.of(name), null, null, null, null, null);
		}

		static Person change(String id, Fact fact) {
			return new Person(id, null, null, null, null, List.of(fact), null, null, null, null);
		}

		static Person change(String id, SourceReference source) {
			return new Person(id, null, null, null, null, null, List.of(source), null, null, null);
		}

		static Person change(String id, Note note) {
			return new Person(id, null, null, null, null, null, null, List.of(note), null, null);
		}

		Display displayed() {
			return (this.display != null) ? this.display : Display.EMPTY;
		}

		String sexType() {
			return (this.gender != null) ? this.gender.type() : null;
		}

	}

	/**
	 * What FamilySearch itself shows about a person.
	 */
	record Display(String name, String gender, String lifespan, String birthDate, String birthPlace, String deathDate,
			String deathPlace) {

		static final Display EMPTY = new Display(null, null, null, null, null, null, null);

	}

	record Couple(String id, String type, ResourceReference person1, ResourceReference person2, List<Fact> facts,
			Attribution attribution) {

		Couple {
			facts = orEmpty(facts);
		}

		static Couple create(ResourceReference person1, ResourceReference person2, List<Fact> facts,
				Attribution attribution) {
			return new Couple(null, GEDCOMX + "Couple", person1, person2, facts, attribution);
		}

		static Couple change(String id, Fact fact) {
			return new Couple(id, null, null, null, List.of(fact), null);
		}

	}

	record ChildAndParents(String id, ResourceReference parent1, List<Fact> parent1Facts, ResourceReference parent2,
			List<Fact> parent2Facts, ResourceReference child, Attribution attribution) {

		ChildAndParents {
			parent1Facts = orEmpty(parent1Facts);
			parent2Facts = orEmpty(parent2Facts);
		}

	}

	record SourceDescription(String id, String about, String mediaType, String resourceType, List<TextValue> titles,
			List<TextValue> citations, List<Note> notes, List<Coverage> coverage, SourceReference componentOf,
			Attribution attribution) {

		SourceDescription {
			titles = orEmpty(titles);
			citations = orEmpty(citations);
			notes = orEmpty(notes);
			coverage = orEmpty(coverage);
		}

		static SourceDescription of(String id, EditView.Source source, Attribution attribution) {
			String note = textOrNull(source.note());
			return new SourceDescription(id, textOrNull(source.url()), null, null, TextValue.listOf(source.title()),
					TextValue.listOf(source.citation()),
					(note != null) ? List.of(new Note(null, null, note, null)) : null, null, null, attribution);
		}

		String title() {
			return first(this.titles).map(TextValue::value).orElse(null);
		}

		String citation() {
			return first(this.citations).map(TextValue::value).orElse(null);
		}

		String note() {
			return first(this.notes).map(Note::text).orElse(null);
		}

		String date() {
			return first(this.coverage).map(Coverage::temporal).map(Date::original).orElse(null);
		}

		String place() {
			return first(this.coverage).map(Coverage::spatial).map(Place::original).orElse(null);
		}

	}

	/**
	 * When and where what a source tells about happened.
	 */
	record Coverage(Date temporal, Place spatial) {
	}

	record Gender(String id, String type, Attribution attribution) {
	}

	record Name(String id, String type, Boolean preferred, List<NameForm> nameForms, Attribution attribution)
			implements Conclusion {

		Name {
			nameForms = orEmpty(nameForms);
		}

		static Name of(String id, EditView.Name name, Attribution attribution) {
			List<NamePart> parts = new ArrayList<>();
			if (StringUtils.hasText(name.given())) {
				parts.add(new NamePart(GEDCOMX + "Given", name.given()));
			}
			if (StringUtils.hasText(name.surname())) {
				parts.add(new NamePart(GEDCOMX + "Surname", name.surname()));
			}
			String fullText = parts.stream().map(NamePart::value).collect(Collectors.joining(" "));
			NameForm form = new NameForm(textOrNull(name.language()), fullText, parts);
			return new Name(id, textOrNull(name.type()), name.preferred(), List.of(form), attribution);
		}

		/**
		 * The same name with what it had in other languages or letters: FamilySearch
		 * erases the forms an edit does not mention.
		 */
		Name withOtherFormsOf(Name old) {
			return new Name(this.id, this.type, this.preferred,
					Stream.concat(this.nameForms.stream(), old.otherForms().stream()).toList(), this.attribution);
		}

		String language() {
			return first(this.nameForms).map(NameForm::lang).orElse(null);
		}

		List<NameForm> otherForms() {
			return this.nameForms.stream().skip(1).toList();
		}

		String fullText() {
			return first(this.nameForms).map(NameForm::fullText).orElse(null);
		}

		String part(String type) {
			return first(this.nameForms).stream()
				.flatMap((form) -> form.parts().stream())
				.filter((part) -> (GEDCOMX + type).equals(part.type()))
				.map(NamePart::value)
				.findFirst()
				.orElse(null);
		}

	}

	/**
	 * A name in one language and one kind of letters, such as {@code ru} or
	 * {@code ru-Latn}.
	 */
	record NameForm(String lang, String fullText, List<NamePart> parts) {

		NameForm {
			parts = orEmpty(parts);
		}

	}

	record NamePart(String type, String value) {
	}

	record Fact(String id, String type, Date date, Place place, String value, Attribution attribution)
			implements Conclusion {

		static Fact of(String id, String type, EditView.Fact fact, Attribution attribution) {
			return new Fact(id, type, Date.of(fact.date(), fact.dateFormal()), Place.of(fact.place(), fact.placeId()),
					textOrNull(fact.value()), attribution);
		}

		static Fact ofType(String type) {
			return new Fact(null, type, null, null, null, null);
		}

		boolean saysNothing() {
			return Stream.of(Optional.ofNullable(this.date), Optional.ofNullable(this.place),
					Optional.ofNullable(this.value)).allMatch(Optional::isEmpty);
		}

		String originalDate() {
			return (this.date != null) ? this.date.original() : null;
		}

		String formalDate() {
			return (this.date != null) ? this.date.formal() : null;
		}

		String originalPlace() {
			return (this.place != null) ? this.place.original() : null;
		}

		String placeId() {
			return (this.place != null) ? this.place.id() : null;
		}

		String standardPlace() {
			return (this.place != null) ? this.place.standard() : null;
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

	/**
	 * {@code description} is a hash and the id of a place in the directory. FamilySearch
	 * itself fills {@code normalized} with the name of that place.
	 */
	record Place(String original, String description, List<TextValue> normalized) {

		Place {
			normalized = orEmpty(normalized);
		}

		static Place of(String original, String id) {
			if (StringUtils.hasText(original)) {
				return new Place(original, StringUtils.hasText(id) ? "#" + id : null, null);
			}
			if (StringUtils.hasText(id)) {
				throw new IllegalArgumentException("Together with placeId give place, the text from the source.");
			}
			return null;
		}

		String id() {
			return (this.description != null) ? this.description.replaceFirst("^#", "") : null;
		}

		String standard() {
			return first(this.normalized).map(TextValue::value).orElse(null);
		}

	}

	/**
	 * A place from the FamilySearch catalog.
	 */
	record PlaceDescription(String id, Double latitude, Double longitude, PlaceDisplay display) {
	}

	record PlaceDisplay(String fullName, String type) {
	}

	record Note(String id, String subject, String text, Attribution attribution) {
	}

	record TextValue(String value) {

		static List<TextValue> listOf(String value) {
			return StringUtils.hasText(value) ? List.of(new TextValue(value)) : null;
		}

	}

	/**
	 * {@code description} is the address of the source and {@code descriptionId} its id,
	 * which FamilySearch adds in answers. {@code tags} name what the source supports.
	 */
	record SourceReference(String id, String description, String descriptionId, List<SourceTag> tags,
			Attribution attribution) {

		SourceReference {
			tags = orEmpty(tags);
		}

	}

	/**
	 * Vital information is named by {@code resource}, any other fact or name by its id.
	 */
	record SourceTag(String resource, String conclusionId) {
	}

	record ResourceReference(String resource, String resourceId) {
	}

	record Attribution(String changeMessage) {
	}

	private static <T> List<T> orEmpty(List<T> list) {
		return (list != null) ? list : List.of();
	}

	private static <T> Optional<T> first(List<T> list) {
		return list.stream().findFirst();
	}

	private static String textOrNull(String text) {
		return StringUtils.hasText(text) ? text : null;
	}

}
