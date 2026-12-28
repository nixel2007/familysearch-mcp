package io.github.nixel2007.familysearch.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonProperty;

import org.springframework.util.StringUtils;

/**
 * A GEDCOM X document, as FamilySearch sends and takes it. Missing lists are read as
 * empty ones, and empty fields are not written.
 *
 * @param childAndParentsRelationships have another name in the change history
 */
record GedcomxDocument(List<Person> persons, List<Couple> relationships,
		@JsonAlias("child-and-parents-relationships") List<ChildAndParents> childAndParentsRelationships,
		List<SourceDescription> sourceDescriptions,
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

	Optional<Couple> couple(String id) {
		return this.relationships.stream().filter((couple) -> id != null && id.equals(couple.id())).findFirst();
	}

	Optional<ChildAndParents> childAndParents(String id) {
		return this.childAndParentsRelationships.stream()
			.filter((family) -> id != null && id.equals(family.id()))
			.findFirst();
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

	/**
	 * In the change history the {@code id} of a relationship belongs to its state, and only
	 * the address here refers to the relationship itself.
	 */
	record Identifiers(@JsonProperty(GEDCOMX + "Primary") List<String> primary) {

		static final Identifiers NONE = new Identifiers(null);

		Identifiers {
			primary = orEmpty(primary);
		}

		String relationshipId() {
			return first(this.primary).filter((address) -> address.contains("-relationships/"))
				.map((address) -> address.substring(address.lastIndexOf('/') + 1))
				.orElse(null);
		}

	}

	record Couple(String id, String type, ResourceReference person1, ResourceReference person2, List<Fact> facts,
			Identifiers identifiers, Attribution attribution) {

		Couple {
			facts = orEmpty(facts);
		}

		static Couple create(ResourceReference person1, ResourceReference person2, List<Fact> facts,
				Attribution attribution) {
			return new Couple(null, GEDCOMX + "Couple", person1, person2, facts, null, attribution);
		}

		static Couple change(String id, Fact fact) {
			return new Couple(id, null, null, null, List.of(fact), null, null);
		}

		Identifiers identified() {
			return (this.identifiers != null) ? this.identifiers : Identifiers.NONE;
		}

		/**
		 * So the change history shows a relationship before it was created.
		 */
		boolean saysNothing() {
			return this.person1== null && this.person2 == null && this.facts.isEmpty();
		}

	}

	record ChildAndParents(String id, ResourceReference parent1, List<Fact> parent1Facts, ResourceReference parent2,
			List<Fact> parent2Facts, ResourceReference child, Identifiers identifiers, Attribution attribution) {

		ChildAndParents {
			parent1Facts = orEmpty(parent1Facts);
			parent2Facts = orEmpty(parent2Facts);
		}

		Identifiers identified() {
			return (this.identifiers != null) ? this.identifiers : Identifiers.NONE;
		}

		boolean saysNothing() {
			return this.parent1== null && this.parent2 == null && this.child == null;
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

	/**
	 * FamilySearch replaces a changed name or fact as a whole. {@code other} keeps the
	 * fields this server does not know, here and below, so that an edit returns them.
	 */
	record Name(String id, String type, Boolean preferred, List<NameForm> nameForms, Attribution attribution,
			@JsonAnySetter @JsonAnyGetter Map<String, Object> other) implements Conclusion {

		Name {
			nameForms = orEmpty(nameForms);
		}

		Name(String type, Boolean preferred, List<NameForm> nameForms, Attribution attribution) {
			this(null, textOrNull(type), preferred, nameForms, attribution, null);
		}

		Name withForms(List<NameForm> forms) {
			return new Name(this.id, this.type, this.preferred, forms, this.attribution, this.other);
		}

		/**
		 * @param type the new type, or {@code null} to leave the old one
		 * @param preferred likewise
		 */
		Name changed(String type, Boolean preferred, List<NameForm> forms, Attribution attribution) {
			return new Name(this.id, (type != null) ? type : this.type,
					(preferred != null) ? preferred : (Boolean) Boolean.TRUE.equals(this.preferred), forms, attribution,
					this.other);
		}

		NameForm mainForm() {
			return first(this.nameForms).orElse(NameForm.EMPTY);
		}

		List<NameForm> otherForms() {
			return this.nameForms.stream().skip(1).toList();
		}

		Optional<NameForm> latinForm() {
			return latinForm(language());
		}

		Optional<NameForm> latinForm(String language) {
			return otherForms().stream()
				.filter((form) -> NameLanguage.isLatinFormOf(form.lang(), language))
				.findFirst();
		}

		String language() {
			return mainForm().lang();
		}

		String fullText() {
			return mainForm().fullText();
		}

		String part(String type) {
			return mainForm().part(type);
		}

	}

	/**
	 * A name in one language and one kind of letters, such as {@code ru} or
	 * {@code ru-Latn}.
	 */
	record NameForm(String lang, String fullText, List<NamePart> parts,
			@JsonAnySetter @JsonAnyGetter Map<String, Object> other) {

		static final NameForm EMPTY = new NameForm(null, null, null, null);

		private static final List<String> ORDER = List.of("Prefix", "Given", "Surname", "Suffix");

		NameForm {
			parts = orEmpty(parts);
		}

		static NameForm of(String lang, List<NamePart> parts) {
			return new NameForm(lang, text(parts), parts, null);
		}

		static NameForm of(String lang, String given, String surname) {
			return EMPTY.changed(lang, given, surname);
		}

		/**
		 * The same form with another language, given name or surname and everything else as
		 * it was, a title and a suffix included.
		 * @param given the new text, {@code null} to leave the old one, empty to remove it
		 * @param surname likewise
		 */
		NameForm changed(String lang, String given, String surname) {
			List<NamePart> changed = with(with(this.parts, "Given", given), "Surname", surname);
			return new NameForm(textOrNull(lang), changed.equals(this.parts) ? this.fullText : text(changed), changed,
					this.other);
		}

		private static List<NamePart> with(List<NamePart> parts, String type, String value) {
			if (value == null) {
				return parts;
			}
			List<NamePart> changed = new ArrayList<>(parts);
			Optional<NamePart> old = parts.stream().filter((part) -> part.is(type)).findFirst();
			if (old.isPresent()) {
				int index = parts.indexOf(old.get());
				changed.remove(index);
				if (StringUtils.hasText(value)) {
					changed.add(index, old.get().withValue(value));
				}
			}
			else if (StringUtils.hasText(value)) {
				List<String> before = ORDER.subList(0, ORDER.indexOf(type));
				changed.add((int) parts.stream().filter((part) -> before.stream().anyMatch(part::is)).count(),
						new NamePart(GEDCOMX + type, value, null));
			}
			return changed;
		}

		private static String text(List<NamePart> parts) {
			return parts.stream().map(NamePart::value).collect(Collectors.joining(" "));
		}

		String part(String type) {
			return this.parts.stream().filter((part) -> part.is(type)).map(NamePart::value).findFirst().orElse(null);
		}

		/**
		 * For people: the text and, if known, the language.
		 */
		String described() {
			return this.fullText + ((this.lang != null) ? " (" + this.lang + ")" : "");
		}

		boolean saysSameAs(NameForm that) {
			return Objects.equals(values(), that.values()) && Objects.equals(this.fullText, that.fullText);
		}

		private List<String> values() {
			return this.parts.stream().map((part) -> part.type() + " " + part.value()).toList();
		}

	}

	record NamePart(String type, String value, @JsonAnySetter @JsonAnyGetter Map<String, Object> other) {

		boolean is(String type) {
			return (GEDCOMX + type).equals(this.type);
		}

		NamePart withValue(String value) {
			return new NamePart(this.type, value, this.other);
		}

	}

	record Fact(String id, String type, Date date, Place place, String value, Attribution attribution,
			@JsonAnySetter @JsonAnyGetter Map<String, Object> other) implements Conclusion {

		static Fact of(String type, EditView.Fact fact, Attribution attribution) {
			return new Fact(null, type, Date.of(fact.date(), fact.dateFormal()),
					Place.of(fact.place(), fact.placeId()), textOrNull(fact.value()), attribution, null);
		}

		static Fact ofType(String type) {
			return new Fact(null, type, null, null, null, null, null);
		}

		/**
		 * The same fact with what the change mentions; {@code null} in it leaves a field as
		 * it was.
		 * @param type the new type, or {@code null} to leave the old one
		 */
		Fact changed(String type, EditView.Fact change, Attribution attribution) {
			return new Fact(this.id, (type != null) ? type : this.type, changedDate(change), changedPlace(change),
					(change.value() != null) ? textOrNull(change.value()) : this.value, attribution, this.other);
		}

		private Date changedDate(EditView.Fact change) {
			if (change.date() == null && change.dateFormal() == null) {
				return this.date;
			}
			return Date.of((change.date() != null) ? change.date() : originalDate(), change.dateFormal());
		}

		private Place changedPlace(EditView.Fact change) {
			boolean sameText = change.place() == null || change.place().equals(originalPlace());
			if (sameText && change.placeId() == null) {
				return this.place;
			}
			return Place.of(sameText ? originalPlace() : change.place(), change.placeId());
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

	record Date(String original, String formal, @JsonAnySetter @JsonAnyGetter Map<String, Object> other) {

		static Date of(String original, String formal) {
			if (!StringUtils.hasText(original) && !StringUtils.hasText(formal)) {
				return null;
			}
			return new Date(textOrNull(original), textOrNull(formal), null);
		}

	}

	/**
	 * {@code description} is a hash and the id of a place in the directory. FamilySearch
	 * itself fills {@code normalized} with the name of that place.
	 */
	record Place(String original, String description, List<TextValue> normalized,
			@JsonAnySetter @JsonAnyGetter Map<String, Object> other) {

		Place {
			normalized = orEmpty(normalized);
		}

		static Place of(String original, String id) {
			if (StringUtils.hasText(original)) {
				return new Place(original, StringUtils.hasText(id) ? "#" + id : null, null, null);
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

	record TextValue(String lang, String value) {

		static List<TextValue> listOf(String value) {
			return StringUtils.hasText(value) ? List.of(new TextValue(null, value)) : null;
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
