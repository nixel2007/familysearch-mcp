package io.github.nixel2007.familysearch.client;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.nixel2007.familysearch.client.AttachmentsView.NoteView;
import io.github.nixel2007.familysearch.client.AttachmentsView.SourceView;
import io.github.nixel2007.familysearch.client.EditView.Fact;
import io.github.nixel2007.familysearch.client.EditView.Name;
import io.github.nixel2007.familysearch.client.EditView.NewPerson;
import io.github.nixel2007.familysearch.client.EditView.Result;
import io.github.nixel2007.familysearch.client.EditView.Source;
import io.github.nixel2007.familysearch.client.FamilySearchHttp.Written;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Attribution;
import io.github.nixel2007.familysearch.client.GedcomxDocument.ChildAndParents;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Conclusion;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Couple;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Gender;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Note;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Person;
import io.github.nixel2007.familysearch.client.GedcomxDocument.ResourceReference;
import io.github.nixel2007.familysearch.client.GedcomxDocument.SourceDescription;
import io.github.nixel2007.familysearch.client.GedcomxDocument.SourceReference;
import io.github.nixel2007.familysearch.client.GedcomxDocument.SourceTag;
import io.github.nixel2007.familysearch.client.MatchesView.Duplicate;

import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import static io.github.nixel2007.familysearch.client.FamilySearchHttp.bearer;
import static io.github.nixel2007.familysearch.client.FamilySearchHttp.encoded;
import static io.github.nixel2007.familysearch.client.FamilySearchHttp.requireId;
import static io.github.nixel2007.familysearch.client.FamilySearchHttp.requireInnerId;
import static io.github.nixel2007.familysearch.client.FamilySearchHttp.requireReason;
import static io.github.nixel2007.familysearch.client.GedcomxDocument.GEDCOMX;

/**
 * Edits the FamilySearch tree. Every edit has a reason, which goes into the change
 * history of the profile.
 */
public class FamilySearchEditor {

	/**
	 * Documents refer to people and sources by full address.
	 */
	private static final String PERSON_ADDRESS = "https://api.familysearch.org/platform/tree/persons/";

	private static final String SOURCE_ADDRESS = "https://api.familysearch.org/platform/sources/descriptions/";

	private static final Set<String> GEDCOMX_FACTS = Set.of("Adoption", "AdultChristening", "Annulment", "Baptism",
			"BarMitzvah", "BatMitzvah", "Birth", "Blessing", "Burial", "Census", "Christening", "Circumcision",
			"CommonLawMarriage", "Confirmation", "Cremation", "Death", "Divorce", "DivorceFiling", "Education",
			"Emigration", "Engagement", "Excommunication", "FirstCommunion", "Funeral", "Immigration", "Imprisonment",
			"LandTransaction", "Marriage", "MarriageBanns", "MarriageContract", "MarriageLicense", "MilitaryAward",
			"MilitaryDischarge", "MilitaryDraftRegistration", "MilitaryInduction", "MilitaryService", "Mission",
			"MoveFrom", "MoveTo", "Nationality", "Naturalization", "Occupation", "Ordination", "PhysicalDescription",
			"Probate", "Property", "Religion", "Residence", "Retirement", "Separation", "Stillbirth", "Will");

	private static final Set<String> FAMILYSEARCH_FACTS = Set.of("LifeSketch", "TitleOfNobility");

	/**
	 * FamilySearch answers with an unclear error to any other tag.
	 */
	private static final List<String> SOURCE_TAGS = List.of("Name", "Gender", "Birth", "Christening", "Death",
			"Burial", "Cremation", "Stillbirth", "BarMitzvah");

	private static final int MATCH_COUNT = 10;

	/**
	 * From 1 to 5. Weaker matches would turn up for nearly every new person.
	 */
	private static final int MATCH_CONFIDENCE = 3;

	private final FamilySearchHttp http;

	private final FamilySearchApi api;

	public FamilySearchEditor(RestClient restClient) {
		this.http = new FamilySearchHttp(restClient);
		this.api = this.http.api();
	}

	/**
	 * Whoever facts belong to: a person or a couple. Both functions take the subject for
	 * error messages.
	 */
	private record Owner(String id, Function<String, List<GedcomxDocument.Fact>> facts,
			BiFunction<String, GedcomxDocument, Written> change) {
	}

	private Owner person(String token, String personId) {
		requireId(personId);
		return new Owner(personId, (subject) -> readPerson(token, personId, subject).facts(),
				(subject, document) -> changePerson(token, personId, document, subject));
	}

	private Owner couple(String token, String relationshipId) {
		requireId(relationshipId);
		return new Owner(relationshipId,
				(subject) -> this.http.read(subject, () -> this.api.couple(bearer(token), relationshipId))
					.relationships()
					.stream()
					.limit(1)
					.flatMap((couple) -> couple.facts().stream())
					.toList(),
				(subject, document) -> this.http.write(subject,
						() -> this.api.changeCouple(bearer(token), relationshipId, document)));
	}

	private Person readPerson(String token, String personId, String subject) {
		return this.http.read(subject, () -> this.api.person(bearer(token), personId))
			.person()
			.orElseThrow(() -> FamilySearchHttp.notFound("person " + personId));
	}

	private Written changePerson(String token, String personId, GedcomxDocument document, String subject) {
		return this.http.write(subject, () -> this.api.changePerson(bearer(token), personId, document));
	}

	/**
	 * @param differentPerson whether the caller has made sure that nobody in the tree is
	 * this person
	 */
	public CreationView createPerson(String token, NewPerson person, boolean differentPerson, String reason) {
		Attribution attribution = attribution(reason);
		requireName(person.given(), person.surname());
		requireKnownPlace(token, person.birth());
		requireKnownPlace(token, person.death());
		List<GedcomxDocument.Fact> facts = new ArrayList<>();
		if (person.birth() != null) {
			facts.add(GedcomxDocument.Fact.of(null, GEDCOMX + "Birth", person.birth(), null));
		}
		if (person.death() != null) {
			facts.add(GedcomxDocument.Fact.of(null, GEDCOMX + "Death", person.death(), null));
		}
		Name name = new Name(GEDCOMX + "BirthName", person.nameLanguage(), person.given(), person.surname(), true);
		Person body = Person.create(person.living(), new Gender(null, sexType(person.sex()), null),
				GedcomxDocument.Name.of(null, name, null), facts, attribution);
		// Other people's living relatives are hidden, so there is nobody to compare with
		if (!person.living() && !differentPerson) {
			List<Duplicate> known = peopleLike(token, body);
			if (!known.isEmpty()) {
				return new CreationView("Nobody was created: the tree already has people like this. If one of them is "
						+ "this person, use them. If none is, call again with differentPerson.", null, known);
			}
		}
		Written written = this.http.write("creating a person",
				() -> this.api.createPerson(bearer(token), GedcomxDocument.of(body)));
		return new CreationView("Person created", written.id(), List.of());
	}

	private List<Duplicate> peopleLike(String token, Person person) {
		try {
			return Gedcomx.duplicates(this.http.read("search for duplicates", GedcomxFeed.EMPTY,
					() -> this.api.matches(bearer(token), MATCH_COUNT, MATCH_CONFIDENCE, MatchExample.of(person))));
		}
		catch (FamilySearchException ex) {
			throw new FamilySearchException(ex.reason(), "Nobody was created: the search for duplicates failed. "
					+ ex.getMessage() + " Try again, or search with search_tree and then set differentPerson.");
		}
	}

	public Result deletePerson(String token, String personId, String reason) {
		requireReason(reason);
		requireId(personId);
		this.http.write("deleting " + personId,
				() -> this.api.deletePerson(bearer(token), encoded(reason), personId));
		return new Result("Person deleted from the tree", personId, null);
	}

	public Result saveFact(String token, String personId, String factId, Fact fact, String reason) {
		requireKnownPlace(token, fact);
		return saveFact(person(token, personId), factId, fact, reason,
				(body) -> GedcomxDocument.of(Person.change(personId, body)));
	}

	public Result saveCoupleFact(String token, String relationshipId, String factId, Fact fact, String reason) {
		requireKnownPlace(token, fact);
		return saveFact(couple(token, relationshipId), factId, fact, reason,
				(body) -> GedcomxDocument.of(Couple.change(relationshipId, body)));
	}

	private Result saveFact(Owner owner, String factId, Fact fact, String reason,
			Function<GedcomxDocument.Fact, GedcomxDocument> document) {
		Attribution attribution = attribution(reason);
		String subject = "fact of " + owner.id();
		Content before = null;
		String type = (fact.type() != null) ? factType(fact.type()) : null;
		Fact merged = fact;
		if (factId != null) {
			GedcomxDocument.Fact old = byId(owner.facts().apply(subject), factId)
				.orElseThrow(() -> FamilySearchHttp.notFound("fact " + factId + " of " + owner.id()));
			before = Gedcomx.content(old);
			type = (type != null) ? type : old.type();
			merged = merge(old, fact);
		}
		if (type == null) {
			throw new IllegalArgumentException("Give the fact type, such as Birth, Residence or a custom name.");
		}
		GedcomxDocument.Fact body = GedcomxDocument.Fact.of(factId, type, merged, attribution);
		if (body.saysNothing()) {
			throw new IllegalArgumentException("A fact needs a date, a place or a value.");
		}
		if (factId == null) {
			Optional<GedcomxDocument.Fact> same = owner.facts()
				.apply(subject)
				.stream()
				.filter((found) -> Gedcomx.alreadySays(found, body))
				.findFirst();
			if (same.isPresent()) {
				boolean linked = body.placeId() == null || body.placeId().equals(same.get().placeId());
				return new Result("Nothing added, the same fact is there already"
						+ (linked ? "" : ". To link its place, call again with its factId and placeId"),
						same.get().id(), null);
			}
		}
		Written written = owner.change().apply(subject, document.apply(body));
		if (factId != null) {
			return new Result("Fact changed", factId, before);
		}
		String id = (written.id() != null) ? written.id()
				: findAdded(() -> owner.facts().apply("what was added"), (found) -> Gedcomx.matches(found, body));
		return new Result("Fact added", id, null);
	}

	/**
	 * FamilySearch does not name the id of a new fact or name, so it is found by content.
	 * The edit itself has gone through by now, so not finding the id is not an error.
	 */
	private static <T extends Conclusion> String findAdded(Supplier<List<T>> conclusions, Predicate<T> added) {
		try {
			List<String> ids = ids(conclusions.get(), added);
			return (ids.size() == 1) ? ids.getFirst() : null;
		}
		catch (FamilySearchException ex) {
			return null;
		}
	}

	private static <T extends Conclusion> List<String> ids(List<T> conclusions, Predicate<T> condition) {
		return conclusions.stream().filter(condition).map(Conclusion::id).toList();
	}

	private static <T extends Conclusion> Optional<T> byId(List<T> conclusions, String id) {
		return conclusions.stream().filter((conclusion) -> id.equals(conclusion.id())).findFirst();
	}

	public Result saveName(String token, String personId, String nameId, Name name, String reason) {
		Attribution attribution = attribution(reason);
		requireId(personId);
		String subject = "name of " + personId;
		String type = nameType(name.type());
		if (nameId != null) {
			GedcomxDocument.Name old = byId(readPerson(token, personId, subject).names(), nameId)
				.orElseThrow(() -> FamilySearchHttp.notFound("name " + nameId + " of " + personId));
			Name merged = new Name((type != null) ? type : old.type(), name.language(),
					(name.given() != null) ? name.given() : old.part("Given"),
					(name.surname() != null) ? name.surname() : old.part("Surname"),
					(name.preferred() != null) ? name.preferred() : (Boolean) Boolean.TRUE.equals(old.preferred()));
			requireName(merged.given(), merged.surname());
			GedcomxDocument.Name body = GedcomxDocument.Name.of(nameId, merged, attribution).withOtherFormsOf(old);
			changePerson(token, personId, GedcomxDocument.of(Person.change(personId, body)), subject);
			return new Result("Name changed" + aboutOtherForms(old, body), nameId, Gedcomx.content(old));
		}
		requireName(name.given(), name.surname());
		GedcomxDocument.Name body = GedcomxDocument.Name.of(null,
				new Name(type, name.language(), name.given(), name.surname(), name.preferred()), attribution);
		List<String> same = ids(readPerson(token, personId, subject).names(),
				(found) -> Gedcomx.alreadySays(found, body));
		if (!same.isEmpty()) {
			return new Result("Nothing added, the same name is there already", same.getFirst(), null);
		}
		Written written = changePerson(token, personId, GedcomxDocument.of(Person.change(personId, body)), subject);
		String id = (written.id() != null) ? written.id()
				: findAdded(() -> readPerson(token, personId, "what was added").names(),
						(found) -> Gedcomx.matches(found, body));
		return new Result("Name added", id, null);
	}

	/**
	 * After a change of the text the other forms may no longer agree with it.
	 */
	private static String aboutOtherForms(GedcomxDocument.Name old, GedcomxDocument.Name changed) {
		if (old.otherForms().isEmpty() || Objects.equals(old.fullText(), changed.fullText())) {
			return "";
		}
		return ". The forms in other languages or letters stay as they were, check them on the site: "
				+ old.otherForms()
					.stream()
					.map((form) -> form.fullText() + ((form.lang() != null) ? " (" + form.lang() + ")" : ""))
					.collect(Collectors.joining(", "));
	}

	public Result setSex(String token, String personId, String sex, String reason) {
		Person body = Person.change(personId, new Gender(null, sexType(sex), attribution(reason)));
		requireId(personId);
		changePerson(token, personId, GedcomxDocument.of(body), "sex of " + personId);
		return new Result("Sex changed", personId, null);
	}

	public Result deleteConclusion(String token, String personId, String conclusionId, String reason) {
		requireReason(reason);
		requireId(personId);
		requireInnerId(conclusionId);
		String subject = "fact or name " + conclusionId + " of " + personId;
		Person person = readPerson(token, personId, subject);
		Conclusion old = Stream.<Conclusion>concat(person.facts().stream(), person.names().stream())
			.filter((conclusion) -> conclusionId.equals(conclusion.id()))
			.findFirst()
			.orElseThrow(() -> FamilySearchHttp.notFound(subject));
		this.http.write(subject,
				() -> this.api.deleteConclusion(bearer(token), encoded(reason), personId, conclusionId));
		return new Result("Deleted", conclusionId, Gedcomx.content(old));
	}

	public Result linkParents(String token, String childId, String parent1Id, String parent1Type, String parent2Id,
			String parent2Type, String reason) {
		Attribution attribution = attribution(reason);
		if (parent1Id == null && parent2Id == null) {
			throw new IllegalArgumentException("Give at least one parent.");
		}
		ChildAndParents body = new ChildAndParents(null, parentReference(parent1Id),
				parentFacts(parent1Id, parent1Type), parentReference(parent2Id), parentFacts(parent2Id, parent2Type),
				reference(childId), attribution);
		Written written = this.http.write("linking parents of " + childId,
				() -> this.api.createRelationship(bearer(token), GedcomxDocument.of(body)));
		return new Result("Parents linked", written.id(), null);
	}

	public Result linkSpouses(String token, String person1Id, String person2Id, Fact marriage, String reason) {
		Attribution attribution = attribution(reason);
		requireKnownPlace(token, marriage);
		List<GedcomxDocument.Fact> facts = (marriage != null)
				? List.of(GedcomxDocument.Fact.of(null, GEDCOMX + "Marriage", marriage, null)) : List.of();
		Couple body = Couple.create(reference(person1Id), reference(person2Id), facts, attribution);
		Written written = this.http.write("linking spouses " + person1Id + " and " + person2Id,
				() -> this.api.createRelationship(bearer(token), GedcomxDocument.of(body)));
		return new Result("Spouses linked", written.id(), null);
	}

	public Result deleteRelationship(String token, String kind, String relationshipId, String reason) {
		requireReason(reason);
		Supplier<ResponseEntity<Void>> request = switch (String.valueOf(kind)) {
			case "couple" -> () -> this.api.deleteCouple(bearer(token), encoded(reason), relationshipId);
			case "parents" -> () -> this.api.deleteChildAndParents(bearer(token), encoded(reason), relationshipId);
			default -> throw new IllegalArgumentException(
					"Relationship kind must be couple (spouses) or parents (a child and parents).");
		};
		requireId(relationshipId);
		this.http.write("relationship " + relationshipId, request);
		return new Result("Relationship deleted, the people stay", relationshipId, null);
	}

	/**
	 * Replaces all tags: FamilySearch keeps only those that are sent.
	 */
	public Result tagSource(String token, String personId, String referenceId, List<String> tags, String reason) {
		Attribution attribution = attribution(reason);
		List<SourceTag> wanted = sourceTags(tags);
		SourceView attached = attachedSources(token, personId).stream()
			.filter((source) -> source.referenceId().equals(referenceId))
			.findFirst()
			.orElseThrow(() -> FamilySearchHttp.notFound("source " + referenceId + " of " + personId));
		SourceReference reference = new SourceReference(referenceId, SOURCE_ADDRESS + attached.descriptionId(), null,
				wanted, attribution);
		changePerson(token, personId, GedcomxDocument.of(Person.change(personId, reference)),
				"source of " + personId);
		return new Result("Source tags changed", referenceId, Content.ofTags(attached.tags()));
	}

	private List<SourceView> attachedSources(String token, String personId) {
		requireId(personId);
		return Gedcomx
			.sources(this.http.read("sources of " + personId, () -> this.api.sources(bearer(token), personId)));
	}

	private static List<SourceTag> sourceTags(List<String> tags) {
		return (tags != null) ? tags.stream().distinct().map(FamilySearchEditor::sourceTag).toList() : List.of();
	}

	private static SourceTag sourceTag(String tag) {
		if (SOURCE_TAGS.contains(tag)) {
			return new SourceTag(GEDCOMX + tag, null);
		}
		// Every id has a hyphen, and no fact type does
		if (tag.contains("-")) {
			return new SourceTag(null, requireInnerId(tag));
		}
		throw new IllegalArgumentException("FamilySearch has no source tag " + tag + ". Possible: "
				+ String.join(", ", SOURCE_TAGS) + ". For anything else give the id of the fact or name.");
	}

	public Result addSource(String token, String personId, Source source, List<String> tags, String reason) {
		Attribution attribution = attribution(reason);
		requireId(personId);
		if (!StringUtils.hasText(source.title())) {
			throw new IllegalArgumentException("Give the source title.");
		}
		List<SourceTag> supported = sourceTags(tags);
		List<SourceView> sameLink = !StringUtils.hasText(source.url()) ? List.of()
				: attachedSources(token, personId).stream()
					.filter((attached) -> source.url().equals(attached.url()))
					.toList();
		Optional<SourceView> repeated = sameLink.stream()
			.filter((attached) -> source.title().equals(attached.title()))
			.findFirst();
		if (repeated.isPresent()) {
			return new Result("Nothing added, a source with this title and link is attached already. To change its "
					+ "tags, call tag_source with referenceId " + repeated.get().referenceId(),
					repeated.get().descriptionId(), null);
		}
		GedcomxDocument description = GedcomxDocument.of(SourceDescription.of(null, source, attribution));
		Written created = this.http.write("creating a source",
				() -> this.api.createSource(bearer(token), description));
		if (created.id() == null) {
			throw new FamilySearchException(FamilySearchException.Reason.UPSTREAM,
					"FamilySearch created the source but gave no id, so it is not attached to the person.");
		}
		SourceReference reference = new SourceReference(null, SOURCE_ADDRESS + created.id(), null, supported,
				attribution);
		try {
			changePerson(token, personId, GedcomxDocument.of(Person.change(personId, reference)),
					"source of " + personId);
		}
		catch (FamilySearchException ex) {
			throw new FamilySearchException(ex.reason(),
					"Source " + created.id() + " was created but not attached. " + ex.getMessage());
		}
		String warning = sameLink.isEmpty() ? ""
				: sameLink.stream()
					.map(SourceView::descriptionId)
					.collect(Collectors.joining(", ", ". The person already has a source with the same link: ", ""));
		return new Result("Source created and attached" + warning, created.id(), null);
	}

	public Result saveSource(String token, String descriptionId, Source source, String reason) {
		Attribution attribution = attribution(reason);
		Source current = readSource(token, descriptionId);
		Source merged = new Source((source.title() != null) ? source.title() : current.title(),
				(source.url() != null) ? source.url() : current.url(),
				(source.citation() != null) ? source.citation() : current.citation(),
				(source.note() != null) ? source.note() : current.note());
		GedcomxDocument document = GedcomxDocument.of(SourceDescription.of(descriptionId, merged, attribution));
		this.http.write("source " + descriptionId,
				() -> this.api.changeSource(bearer(token), descriptionId, document));
		return new Result("Source changed", descriptionId, Content.of(current));
	}

	public Result detachSource(String token, String personId, String referenceId, String reason) {
		requireReason(reason);
		requireId(personId);
		requireInnerId(referenceId);
		this.http.write("source of " + personId,
				() -> this.api.detachSource(bearer(token), encoded(reason), personId, referenceId));
		return new Result("Source detached but not deleted", referenceId, null);
	}

	public Result deleteSource(String token, String descriptionId, String reason) {
		requireReason(reason);
		Source current = readSource(token, descriptionId);
		this.http.write("source " + descriptionId,
				() -> this.api.deleteSource(bearer(token), encoded(reason), descriptionId));
		return new Result("Source deleted", descriptionId, Content.of(current));
	}

	private Source readSource(String token, String descriptionId) {
		requireId(descriptionId);
		String subject = "source " + descriptionId;
		return this.http.read(subject, () -> this.api.source(bearer(token), descriptionId))
			.source()
			.map(Gedcomx::source)
			.orElseThrow(() -> FamilySearchHttp.notFound(subject));
	}

	public Result saveNote(String token, String personId, String noteId, String subject, String text, String reason) {
		Note note = new Note(noteId, subject, text, attribution(reason));
		GedcomxDocument body = GedcomxDocument.of(Person.change(personId, note));
		requireId(personId);
		if (noteId == null) {
			Written written = this.http.write("note of " + personId,
					() -> this.api.createNote(bearer(token), personId, body));
			return new Result("Note added", written.id(), null);
		}
		Content before = Content.of(readNote(token, personId, noteId));
		this.http.write("note of " + personId, () -> this.api.changeNote(bearer(token), personId, noteId, body));
		return new Result("Note changed", noteId, before);
	}

	private NoteView readNote(String token, String personId, String noteId) {
		requireId(personId);
		requireInnerId(noteId);
		return Gedcomx.notes(this.http.read("notes of " + personId, () -> this.api.notes(bearer(token), personId)))
			.stream()
			.filter((note) -> noteId.equals(note.id()))
			.findFirst()
			.orElseThrow(() -> FamilySearchHttp.notFound("note " + noteId + " of " + personId));
	}

	public Result deleteNote(String token, String personId, String noteId, String reason) {
		requireReason(reason);
		Content before = Content.of(readNote(token, personId, noteId));
		this.http.write("note of " + personId,
				() -> this.api.deleteNote(bearer(token), encoded(reason), personId, noteId));
		return new Result("Note deleted", noteId, before);
	}

	private static Fact merge(GedcomxDocument.Fact old, Fact change) {
		String date = (change.date() != null) ? change.date() : old.originalDate();
		String formal = change.dateFormal();
		if (formal == null && change.date() == null) {
			// The date is unchanged, so its formal form still holds
			formal = old.formalDate();
		}
		String place = (change.place() != null) ? change.place() : old.originalPlace();
		String placeId = change.placeId();
		if (placeId == null && Objects.equals(place, old.originalPlace())) {
			// FamilySearch drops the link when a changed fact comes without it
			placeId = old.placeId();
		}
		return new Fact(null, date, formal, place, placeId, (change.value() != null) ? change.value() : old.value());
	}

	/**
	 * FamilySearch accepts a fact with an unknown place and silently leaves it without a
	 * link.
	 */
	private void requireKnownPlace(String token, Fact fact) {
		if (fact != null && StringUtils.hasText(fact.placeId())) {
			String placeId = requireInnerId(fact.placeId());
			this.http.read("place " + placeId, () -> this.api.place(bearer(token), placeId));
		}
	}

	private static List<GedcomxDocument.Fact> parentFacts(String parentId, String type) {
		if (parentId == null || !StringUtils.hasText(type)) {
			return List.of();
		}
		return List.of(GedcomxDocument.Fact.ofType(GEDCOMX + type));
	}

	private static ResourceReference parentReference(String parentId) {
		return (parentId != null) ? reference(parentId) : null;
	}

	private static ResourceReference reference(String personId) {
		return new ResourceReference(PERSON_ADDRESS + requireId(personId), personId);
	}

	private static Attribution attribution(String reason) {
		requireReason(reason);
		return new Attribution(reason);
	}

	private static String factType(String type) {
		String name = type.strip();
		if (name.startsWith("http://") || name.startsWith("data:,")) {
			return name;
		}
		if (GEDCOMX_FACTS.contains(name)) {
			return GEDCOMX + name;
		}
		if (FAMILYSEARCH_FACTS.contains(name)) {
			return "http://familysearch.org/v1/" + name;
		}
		return "data:," + URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20");
	}

	private static String nameType(String type) {
		if (!StringUtils.hasText(type)) {
			return null;
		}
		return type.startsWith("http://") ? type : GEDCOMX + type.strip();
	}

	private static String sexType(String sex) {
		return switch (String.valueOf(sex)) {
			case "Male", "Female", "Unknown" -> GEDCOMX + sex;
			default -> throw new IllegalArgumentException("Sex must be Male, Female or Unknown.");
		};
	}

	private static void requireName(String given, String surname) {
		if (!StringUtils.hasText(given) && !StringUtils.hasText(surname)) {
			throw new IllegalArgumentException("Give a given name or a surname.");
		}
	}
}
