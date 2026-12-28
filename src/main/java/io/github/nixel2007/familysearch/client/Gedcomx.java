package io.github.nixel2007.familysearch.client;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.nixel2007.familysearch.client.AttachmentsView.MemoryView;
import io.github.nixel2007.familysearch.client.AttachmentsView.NoteView;
import io.github.nixel2007.familysearch.client.AttachmentsView.SourceView;
import io.github.nixel2007.familysearch.client.ChangesView.Change;
import io.github.nixel2007.familysearch.client.ChangesView.State;
import io.github.nixel2007.familysearch.client.GedcomxDocument.ChildAndParents;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Conclusion;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Couple;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Display;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Fact;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Name;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Person;
import io.github.nixel2007.familysearch.client.GedcomxDocument.PlaceDescription;
import io.github.nixel2007.familysearch.client.GedcomxDocument.PlaceDisplay;
import io.github.nixel2007.familysearch.client.GedcomxDocument.ResourceReference;
import io.github.nixel2007.familysearch.client.GedcomxDocument.SourceDescription;
import io.github.nixel2007.familysearch.client.GedcomxDocument.SourceReference;
import io.github.nixel2007.familysearch.client.GedcomxFeed.ChangeInfo;
import io.github.nixel2007.familysearch.client.GedcomxFeed.Contributor;
import io.github.nixel2007.familysearch.client.GedcomxFeed.Entry;
import io.github.nixel2007.familysearch.client.GedcomxFeed.Link;
import io.github.nixel2007.familysearch.client.GedcomxFeed.MatchInfo;
import io.github.nixel2007.familysearch.client.MatchesView.Duplicate;
import io.github.nixel2007.familysearch.client.MatchesView.RecordHint;
import io.github.nixel2007.familysearch.client.PersonView.FactView;
import io.github.nixel2007.familysearch.client.PersonView.NameView;
import io.github.nixel2007.familysearch.client.RelativesView.CoupleView;
import io.github.nixel2007.familysearch.client.RelativesView.ParentsView;
import io.github.nixel2007.familysearch.client.RelativesView.RelativeView;
import io.github.nixel2007.familysearch.client.RelativesView.SpouseView;
import io.github.nixel2007.familysearch.client.SearchView.PersonHit;
import io.github.nixel2007.familysearch.client.SearchView.PlaceHit;
import io.github.nixel2007.familysearch.client.SearchView.RecordHit;
import io.github.nixel2007.familysearch.client.SearchView.RecordPerson;
import io.github.nixel2007.familysearch.client.SearchView.RecordView;

import org.springframework.web.util.UriComponentsBuilder;

/**
 * Turns FamilySearch answers (GEDCOM X) into a short form for the model.
 */
final class Gedcomx {

	private static final String SITE = "https://www.familysearch.org";

	private static final Pattern RESTORE_LINK = Pattern.compile("/changes/([^/?]+)/restore");

	private Gedcomx() {
	}

	static PersonView person(String personId, Person person) {
		Display display = person.displayed();
		String id = (person.id() != null) ? person.id() : personId;
		return new PersonView(id, display.name(), display.gender(), Boolean.TRUE.equals(person.living()),
				display.lifespan(), person.names().stream().map(Gedcomx::name).toList(), facts(person.facts()),
				personUrl(id));
	}

	static RelativesView relatives(String personId, GedcomxDocument document) {
		Map<String, RelativeView> people = people(document);
		List<ParentsView> parents = new ArrayList<>();
		List<ParentsView> children = new ArrayList<>();
		List<ParentsView> others = new ArrayList<>();
		for (ChildAndParents link : document.childAndParentsRelationships()) {
			ParentsView view = parents(link.id(), link, people);
			if (refersTo(link.child(), personId)) {
				parents.add(view);
			}
			else if (refersTo(link.parent1(), personId) || refersTo(link.parent2(), personId)) {
				children.add(view);
			}
			else {
				others.add(view);
			}
		}
		// The answer includes grandparents too, so siblings are only children of the same parents
		Set<String> parentIds = parents.stream()
			.flatMap((view) -> Stream.of(Optional.ofNullable(view.parent1()), Optional.ofNullable(view.parent2())))
			.flatMap(Optional::stream)
			.map(RelativeView::id)
			.collect(Collectors.toSet());
		List<ParentsView> siblings = others.stream()
			.filter((view) -> isOneOf(view.parent1(), parentIds) || isOneOf(view.parent2(), parentIds))
			.toList();
		List<SpouseView> spouses = document.relationships()
			.stream()
			.filter((couple) -> "Couple".equals(shortType(couple.type())))
			.flatMap((couple) -> spouse(couple, personId)
				.map((spouse) -> new SpouseView(couple.id(), relative(people, spouse), facts(couple.facts())))
				.stream())
			.toList();
		return new RelativesView(personId, parents, spouses, children, siblings);
	}

	private static Map<String, RelativeView> people(GedcomxDocument document) {
		return document.persons()
			.stream()
			.filter((person) -> person.id() != null)
			.map(Gedcomx::relative)
			.collect(Collectors.toMap(RelativeView::id, Function.identity(), (first, second) -> second));
	}

	private static ParentsView parents(String relationshipId, ChildAndParents family,
			Map<String, RelativeView> people) {
		return new ParentsView(relationshipId, relative(people, family.child()),
				relative(people, family.parent1()), parentType(family.parent1Facts()),
				relative(people, family.parent2()), parentType(family.parent2Facts()));
	}

	private static Optional<ResourceReference> spouse(Couple couple, String personId) {
		if (refersTo(couple.person1(), personId)) {
			return Optional.ofNullable(couple.person2());
		}
		return refersTo(couple.person2(), personId) ? Optional.ofNullable(couple.person1()) : Optional.empty();
	}

	private static boolean isOneOf(RelativeView parent, Set<String> ids) {
		return parent != null && ids.contains(parent.id());
	}

	static NameView name(Name name) {
		return new NameView(name.id(), shortType(name.type()), name.language(), name.part("Given"),
				name.part("Surname"), name.latinForm().map((latin) -> latin.part("Given")).orElse(null),
				name.latinForm().map((latin) -> latin.part("Surname")).orElse(null), name.fullText(),
				Boolean.TRUE.equals(name.preferred()));
	}

	static Content content(Conclusion conclusion) {
		return switch (conclusion) {
			case Name name -> Content.of(name(name));
			case Fact fact -> Content.of(fact(fact));
		};
	}

	/**
	 * Whether this is the fact that was sent. The formal date is not compared:
	 * FamilySearch may write it its own way.
	 */
	static boolean matches(Fact found, Fact sent) {
		return Objects.equals(shortType(found.type()), shortType(sent.type()))
				&& Objects.equals(found.value(), sent.value())
				&& Objects.equals(found.originalDate(), sent.originalDate())
				&& Objects.equals(found.originalPlace(), sent.originalPlace());
	}

	static boolean matches(Name found, Name sent) {
		return Objects.equals(shortType(found.type()), shortType(sent.type()))
				&& NameLanguage.same(found.language(), sent.language())
				&& Objects.equals(found.fullText(), sent.fullText())
				&& Objects.equals(found.part("Given"), sent.part("Given"))
				&& Objects.equals(found.part("Surname"), sent.part("Surname"));
	}

	/**
	 * Whether adding this fact would change nothing, so that a repeated request does not
	 * leave a second copy.
	 */
	static boolean alreadySays(Fact found, Fact sent) {
		return matches(found, sent)
				&& (sent.formalDate() == null || sent.formalDate().equals(found.formalDate()));
	}

	static boolean alreadySays(Name found, Name sent) {
		return matches(found, sent) && (sent.preferred() == null
				|| sent.preferred().equals(Boolean.TRUE.equals(found.preferred())));
	}

	static EditView.Source source(SourceDescription description) {
		return new EditView.Source(description.title(), description.about(), description.citation(),
				description.note());
	}

	static List<SourceView> sources(GedcomxDocument document) {
		return document.person()
			.stream()
			.flatMap((person) -> person.sources().stream())
			.map((reference) -> attached(reference, document))
			.toList();
	}

	private static SourceView attached(SourceReference reference, GedcomxDocument document) {
		Optional<SourceDescription> source = document.source(reference.descriptionId());
		return new SourceView(reference.id(), reference.descriptionId(),
				source.map(SourceDescription::title).orElse(null), source.map(SourceDescription::about).orElse(null),
				source.map(Gedcomx::citation).orElse(null), source.map(SourceDescription::note).orElse(null),
				reference.tags()
					.stream()
					.map((tag) -> (tag.resource() != null) ? shortType(tag.resource()) : tag.conclusionId())
					.filter(Objects::nonNull)
					.toList());
	}

	static List<NoteView> notes(GedcomxDocument document) {
		return document.person()
			.stream()
			.flatMap((person) -> person.notes().stream())
			.map((note) -> new NoteView(note.id(), note.subject(), note.text()))
			.toList();
	}

	static ChangesView changes(String personId, GedcomxFeed feed) {
		Link next = feed.links().next();
		return new ChangesView(personId, feed.entries().stream().map(Gedcomx::change).toList(),
				(next != null && next.href() != null)
						? UriComponentsBuilder.fromUriString(next.href()).build().getQueryParams().getFirst("from")
						: null);
	}

	private static Change change(Entry entry) {
		ChangeInfo info = entry.changeInfo().stream().findFirst().orElse(ChangeInfo.UNKNOWN);
		GedcomxDocument document = entry.document();
		String restoreId = restoreId(entry.links().restore());
		return new Change((restoreId != null) ? restoreId : entry.id(), entry.title(), shortType(info.operation()),
				entry.updated(), entry.contributors().stream().findFirst().map(Contributor::name).orElse(null),
				info.reason(), state(document, info.beforeId()), state(document, info.afterId()), restoreId != null);
	}

	/**
	 * Restoring takes the id from the link, which is not the id of the history entry.
	 */
	private static String restoreId(Link restore) {
		if (restore == null || restore.href() == null) {
			return null;
		}
		Matcher link = RESTORE_LINK.matcher(restore.href());
		return link.find() ? link.group(1) : null;
	}

	private static State state(GedcomxDocument document, String id) {
		Map<String, RelativeView> people = people(document);
		return document.person(id)
			.flatMap(Gedcomx::state)
			.or(() -> document.childAndParents(id)
				.filter((family) -> !family.saysNothing())
				.map((family) -> State.of(parents(family.identified().relationshipId(), family, people))))
			.or(() -> document.couple(id)
				.filter((couple) -> !couple.saysNothing())
				.map((couple) -> State.of(new CoupleView(couple.identified().relationshipId(),
						relative(people, couple.person1()), relative(people, couple.person2()),
						facts(couple.facts())))))
			.orElse(null);
	}

	/**
	 * One entry of the history is about one thing, so the person in it has only a name, a
	 * fact, a sex or a source.
	 */
	private static Optional<State> state(Person person) {
		return Stream
			.of(person.names().stream().map(Gedcomx::name).map(State::of),
					person.facts().stream().map(Gedcomx::fact).map(State::of),
					Stream.ofNullable(shortType(person.sexType())).map(State::ofSex),
					person.sources().stream().map((source) -> State.of(attached(source, GedcomxDocument.EMPTY))))
			.flatMap(Function.identity())
			.findFirst();
	}

	static List<MemoryView> memories(GedcomxDocument document) {
		return document.sourceDescriptions()
			.stream()
			.map((memory) -> new MemoryView(memory.id(), memory.title(), memory.mediaType(), memory.about()))
			.toList();
	}

	static List<PersonHit> people(GedcomxFeed feed) {
		return feed.entries().stream().map((entry) -> {
			Display display = entry.document().person(entry.id()).map(Person::displayed).orElse(Display.EMPTY);
			return new PersonHit(entry.id(), display.name(), display.gender(), display.birthDate(),
					display.birthPlace(), display.deathDate(), display.deathPlace(), personUrl(entry.id()));
		}).toList();
	}

	static List<Duplicate> duplicates(GedcomxFeed feed) {
		return feed.entries().stream().map((entry) -> {
			Display display = entry.document().person(entry.id()).map(Person::displayed).orElse(Display.EMPTY);
			return new Duplicate(entry.id(), display.name(), display.gender(), display.birthDate(),
					display.birthPlace(), display.deathDate(), display.deathPlace(), entry.confidence(), entry.score(),
					matchStatus(entry), personUrl(entry.id()));
		}).toList();
	}

	/**
	 * Hints name a record by its whole address; everything else here takes the bare id.
	 */
	static List<RecordHint> recordHints(GedcomxFeed feed) {
		return feed.entries().stream().map((entry) -> {
			String id = entry.id().substring(entry.id().lastIndexOf(':') + 1);
			return new RecordHint(id, entry.title(), entry.confidence(), entry.score(), matchStatus(entry),
					recordUrl(id));
		}).toList();
	}

	private static String matchStatus(Entry entry) {
		return entry.matchInfo().stream().findFirst().map(MatchInfo::status).map(Gedcomx::shortType).orElse(null);
	}

	/**
	 * In each entry the place itself comes first, followed by the places that contain it.
	 */
	static List<PlaceHit> places(GedcomxFeed feed) {
		return feed.entries()
			.stream()
			.flatMap((entry) -> entry.document().places().stream().limit(1))
			.map(Gedcomx::place)
			.toList();
	}

	private static PlaceHit place(PlaceDescription place) {
		Optional<PlaceDisplay> display = Optional.ofNullable(place.display());
		return new PlaceHit(place.id(), display.map(PlaceDisplay::fullName).orElse(null),
				display.map(PlaceDisplay::type).orElse(null), place.latitude(), place.longitude());
	}

	static List<RecordHit> records(GedcomxFeed feed) {
		return feed.entries().stream().map(Gedcomx::recordHit).toList();
	}

	private static RecordHit recordHit(Entry entry) {
		GedcomxDocument document = entry.document();
		Optional<Person> principal = document.persons()
			.stream()
			.filter((person) -> Boolean.TRUE.equals(person.principal()) && displayName(person) != null)
			.findFirst();
		List<String> others = document.persons()
			.stream()
			.filter((person) -> principal.filter((main) -> main == person).isEmpty())
			.map(Gedcomx::displayName)
			.filter(Objects::nonNull)
			.toList();
		Optional<SourceDescription> record = document.sourceOfType("Record");
		return new RecordHit(entry.id(), principal.map(Gedcomx::displayName).orElse(null),
				record.map(SourceDescription::title).orElse(null), collection(document, record),
				record.map(SourceDescription::date).orElse(null), record.map(SourceDescription::place).orElse(null),
				others, recordUrl(entry.id()));
	}

	static RecordView record(String recordId, GedcomxDocument document) {
		Optional<SourceDescription> record = document.sourceOfType("Record");
		List<RecordPerson> people = document.persons()
			.stream()
			.map((person) -> new RecordPerson(displayName(person), sex(person), facts(person.facts())))
			.toList();
		return new RecordView(recordId, record.map(SourceDescription::title).orElse(null),
				collection(document, record), record.map(Gedcomx::citation).orElse(null),
				record.map(SourceDescription::date).orElse(null), record.map(SourceDescription::place).orElse(null),
				people, document.sourceOfType("DigitalArtifact").map(SourceDescription::about).orElse(null),
				recordUrl(recordId));
	}

	private static String sex(Person person) {
		String displayed = person.displayed().gender();
		return (displayed != null) ? displayed : shortType(person.sexType());
	}

	private static List<FactView> facts(List<Fact> facts) {
		return facts.stream().map(Gedcomx::fact).toList();
	}

	private static FactView fact(Fact fact) {
		return new FactView(fact.id(), shortType(fact.type()), fact.value(), fact.originalDate(), fact.formalDate(),
				fact.originalPlace(), fact.placeId(), fact.standardPlace());
	}

	private static RelativeView relative(Person person) {
		Display display = person.displayed();
		return new RelativeView(person.id(), display.name(), display.gender(), display.lifespan(),
				Boolean.TRUE.equals(person.living()));
	}

	private static RelativeView relative(Map<String, RelativeView> people, ResourceReference reference) {
		if (reference == null || reference.resourceId() == null) {
			return null;
		}
		String id = reference.resourceId();
		return people.getOrDefault(id, new RelativeView(id, null, null, null, false));
	}

	private static boolean refersTo(ResourceReference reference, String personId) {
		return reference != null && personId.equals(reference.resourceId());
	}

	private static String parentType(List<Fact> facts) {
		return facts.stream().findFirst().map(Fact::type).map(Gedcomx::shortType).orElse(null);
	}

	private static String collection(GedcomxDocument document, Optional<SourceDescription> record) {
		return record.map(SourceDescription::componentOf)
			.flatMap((collection) -> document.source(collection.descriptionId()))
			.map(SourceDescription::title)
			.orElse(null);
	}

	private static String citation(SourceDescription description) {
		String citation = description.citation();
		return (citation != null) ? citation.replaceAll("</?[a-zA-Z]+>", "") : null;
	}

	private static String displayName(Person person) {
		String displayed = person.displayed().name();
		return (displayed != null) ? displayed
				: person.names().stream().findFirst().map(Name::fullText).orElse(null);
	}

	private static String personUrl(String id) {
		return SITE + "/tree/person/details/" + id;
	}

	private static String recordUrl(String id) {
		return SITE + "/ark:/61903/1:1:" + id;
	}

	static String shortType(String type) {
		if (type == null) {
			return null;
		}
		return type.startsWith("data:,") ? decode(type.substring("data:,".length()))
				: type.substring(type.lastIndexOf('/') + 1);
	}

	/**
	 * FamilySearch returns custom fact names URL-encoded, but now and then as they are.
	 */
	private static String decode(String value) {
		try {
			return URLDecoder.decode(value, StandardCharsets.UTF_8);
		}
		catch (IllegalArgumentException ex) {
			return value;
		}
	}

}
