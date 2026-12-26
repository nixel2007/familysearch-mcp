package io.github.nixel2007.familysearch.client;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import io.github.nixel2007.familysearch.client.AttachmentsView.NoteView;
import io.github.nixel2007.familysearch.client.EditView.Fact;
import io.github.nixel2007.familysearch.client.EditView.Name;
import io.github.nixel2007.familysearch.client.EditView.NewPerson;
import io.github.nixel2007.familysearch.client.EditView.Result;
import io.github.nixel2007.familysearch.client.EditView.Source;
import io.github.nixel2007.familysearch.client.FamilySearchHttp.Written;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Attribution;
import io.github.nixel2007.familysearch.client.GedcomxDocument.ChildAndParents;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Couple;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Gender;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Note;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Person;
import io.github.nixel2007.familysearch.client.GedcomxDocument.ResourceReference;
import io.github.nixel2007.familysearch.client.GedcomxDocument.SourceDescription;
import io.github.nixel2007.familysearch.client.GedcomxDocument.SourceReference;
import tools.jackson.databind.JsonNode;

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

	private final FamilySearchHttp http;

	private final FamilySearchApi api;

	public FamilySearchEditor(RestClient restClient) {
		this.http = new FamilySearchHttp(restClient);
		this.api = this.http.api();
	}

	/**
	 * Whoever facts and names belong to: a person or a couple.
	 */
	private record Owner(String id, Function<String, JsonNode> read,
			BiFunction<String, GedcomxDocument, Written> change) {
	}

	private Owner person(String token, String personId) {
		requireId(personId);
		return new Owner(personId,
				(subject) -> this.http.read(subject, () -> this.api.person(bearer(token), personId))
					.path("persons")
					.path(0),
				(subject, document) -> this.http.write(subject,
						() -> this.api.changePerson(bearer(token), personId, document)));
	}

	private Owner couple(String token, String relationshipId) {
		requireId(relationshipId);
		return new Owner(relationshipId,
				(subject) -> this.http.read(subject, () -> this.api.couple(bearer(token), relationshipId))
					.path("relationships")
					.path(0),
				(subject, document) -> this.http.write(subject,
						() -> this.api.changeCouple(bearer(token), relationshipId, document)));
	}

	public Result createPerson(String token, NewPerson person, String reason) {
		Attribution attribution = attribution(reason);
		requireName(person.given(), person.surname());
		List<GedcomxDocument.Fact> facts = new ArrayList<>();
		if (person.birth() != null) {
			facts.add(GedcomxDocument.Fact.of(null, GEDCOMX + "Birth", person.birth(), null));
		}
		if (person.death() != null) {
			facts.add(GedcomxDocument.Fact.of(null, GEDCOMX + "Death", person.death(), null));
		}
		Name name = new Name(GEDCOMX + "BirthName", person.given(), person.surname(), true);
		Person body = Person.create(person.living(), new Gender(sexType(person.sex()), null),
				GedcomxDocument.Name.of(null, name, null), facts, attribution);
		Written written = this.http.write("creating a person",
				() -> this.api.createPerson(bearer(token), GedcomxDocument.of(body)));
		return new Result("Person created", written.id(), null);
	}

	public Result deletePerson(String token, String personId, String reason) {
		requireReason(reason);
		requireId(personId);
		this.http.write("deleting " + personId,
				() -> this.api.deletePerson(bearer(token), encoded(reason), personId));
		return new Result("Person deleted from the tree", personId, null);
	}

	public Result saveFact(String token, String personId, String factId, Fact fact, String reason) {
		return saveFact(person(token, personId), factId, fact, reason,
				(body) -> GedcomxDocument.of(Person.change(personId, body)));
	}

	public Result saveCoupleFact(String token, String relationshipId, String factId, Fact fact, String reason) {
		return saveFact(couple(token, relationshipId), factId, fact, reason,
				(body) -> GedcomxDocument.of(Couple.change(relationshipId, body)));
	}

	private Result saveFact(Owner owner, String factId, Fact fact, String reason,
			Function<GedcomxDocument.Fact, GedcomxDocument> document) {
		Attribution attribution = attribution(reason);
		String subject = "fact of " + owner.id();
		String before = null;
		String type = (fact.type() != null) ? factType(fact.type()) : null;
		Fact merged = fact;
		if (factId != null) {
			JsonNode old = conclusion(owner.read().apply(subject), "facts", factId);
			if (old == null) {
				throw FamilySearchHttp.notFound("fact " + factId + " of " + owner.id());
			}
			before = Gedcomx.describe(old);
			type = (type != null) ? type : old.path("type").asString();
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
			List<String> same = ids(owner.read().apply(subject).path("facts"),
					(node) -> Gedcomx.alreadySays(node, body));
			if (!same.isEmpty()) {
				return new Result("Nothing added, the same fact is there already", same.getFirst(), null);
			}
		}
		Written written = owner.change().apply(subject, document.apply(body));
		if (factId != null) {
			return new Result("Fact changed", factId, before);
		}
		String id = (written.id() != null) ? written.id()
				: findAdded(owner, "facts",(node) -> Gedcomx.matches(node, body));
		return new Result("Fact added", id, null);
	}

	/**
	 * FamilySearch does not name the id of a new fact or name, so it is found by content.
	 * The edit itself has gone through by now, so not finding the id is not an error.
	 */
	private static String findAdded(Owner owner, String field, Predicate<JsonNode> added) {
		try {
			List<String> ids = ids(owner.read().apply("what was added").path(field), added);
			return (ids.size() == 1) ? ids.getFirst() : null;
		}
		catch (FamilySearchException ex) {
			return null;
		}
	}

	private static List<String> ids(JsonNode conclusions, Predicate<JsonNode> condition) {
		return conclusions.valueStream().filter(condition).map((node) -> Gedcomx.text(node.path("id"))).toList();
	}

	public Result saveName(String token, String personId, String nameId, Name name, String reason) {
		Attribution attribution = attribution(reason);
		Owner person = person(token, personId);
		String subject = "name of " + personId;
		String before = null;
		Name merged = new Name(nameType(name.type()), name.given(), name.surname(), name.preferred());
		if (nameId != null) {
			JsonNode old = conclusion(person.read().apply(subject), "names", nameId);
			if (old == null) {
				throw FamilySearchHttp.notFound("name " + nameId + " of " + personId);
			}
			before = Gedcomx.describe(old);
			PersonView.NameView current = Gedcomx.name(old);
			merged = new Name((merged.type() != null) ? merged.type() : Gedcomx.text(old.path("type")),
					(name.given() != null) ? name.given() : current.given(),
					(name.surname() != null) ? name.surname() : current.surname(),
					(name.preferred() != null) ? name.preferred() : Boolean.valueOf(current.preferred()));
		}
		requireName(merged.given(), merged.surname());
		GedcomxDocument.Name body = GedcomxDocument.Name.of(nameId, merged, attribution);
		if (nameId == null) {
			List<String> same = ids(person.read().apply(subject).path("names"),
					(node) -> Gedcomx.alreadySays(node, body));
			if (!same.isEmpty()) {
				return new Result("Nothing added, the same name is there already", same.getFirst(), null);
			}
		}
		Written written = person.change().apply(subject, GedcomxDocument.of(Person.change(personId, body)));
		if (nameId != null) {
			return new Result("Name changed", nameId, before);
		}
		String id = (written.id() != null) ? written.id()
				: findAdded(person, "names",(node) -> Gedcomx.matches(node, body));
		return new Result("Name added", id, null);
	}

	public Result setSex(String token, String personId, String sex, String reason) {
		Person body = Person.change(personId, new Gender(sexType(sex), attribution(reason)));
		person(token, personId).change().apply("sex of " + personId, GedcomxDocument.of(body));
		return new Result("Sex changed", personId, null);
	}

	public Result deleteConclusion(String token, String personId, String conclusionId, String reason) {
		requireReason(reason);
		requireInnerId(conclusionId);
		String subject = "fact or name " + conclusionId + " of " + personId;
		JsonNode person = person(token, personId).read().apply(subject);
		JsonNode old = conclusion(person, "facts", conclusionId);
		if (old == null) {
			old = conclusion(person, "names", conclusionId);
		}
		if (old == null) {
			throw FamilySearchHttp.notFound(subject);
		}
		this.http.write(subject,
				() -> this.api.deleteConclusion(bearer(token), encoded(reason), personId, conclusionId));
		return new Result("Deleted", conclusionId, Gedcomx.describe(old));
	}

	public Result linkParents(String token, String childId, String parent1Id, String parent1Type, String parent2Id,
			String parent2Type, String reason) {
		Attribution attribution = attribution(reason);
		if (parent1Id == null && parent2Id == null) {
			throw new IllegalArgumentException("Give at least one parent.");
		}
		ChildAndParents body = new ChildAndParents(parentReference(parent1Id), parentFacts(parent1Id, parent1Type),
				parentReference(parent2Id), parentFacts(parent2Id, parent2Type), reference(childId), attribution);
		Written written = this.http.write("linking parents of " + childId,
				() -> this.api.createRelationship(bearer(token), GedcomxDocument.of(body)));
		return new Result("Parents linked", written.id(), null);
	}

	public Result linkSpouses(String token, String person1Id, String person2Id, Fact marriage, String reason) {
		Attribution attribution = attribution(reason);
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

	public Result addSource(String token, String personId, Source source, String reason) {
		Attribution attribution = attribution(reason);
		Owner person = person(token, personId);
		if (!StringUtils.hasText(source.title())) {
			throw new IllegalArgumentException("Give the source title.");
		}
		GedcomxDocument description = GedcomxDocument.of(SourceDescription.of(null, source, attribution));
		Written created = this.http.write("creating a source",
				() -> this.api.createSource(bearer(token), description));
		if (created.id() == null) {
			throw new FamilySearchException(FamilySearchException.Reason.UPSTREAM,
					"FamilySearch created the source but gave no id, so it is not attached to the person.");
		}
		SourceReference reference = new SourceReference(SOURCE_ADDRESS + created.id(), attribution);
		try {
			person.change()
				.apply("source of " + personId, GedcomxDocument.of(Person.change(personId, reference)));
		}
		catch (FamilySearchException ex) {
			throw new FamilySearchException(ex.reason(),
					"Source " + created.id() + " was created but not attached. " + ex.getMessage());
		}
		return new Result("Source created and attached", created.id(), null);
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
		return new Result("Source changed", descriptionId, current.toString());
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
		return new Result("Source deleted", descriptionId, current.toString());
	}

	private Source readSource(String token, String descriptionId) {
		requireId(descriptionId);
		String subject = "source " + descriptionId;
		JsonNode source = this.http.read(subject, () -> this.api.source(bearer(token), descriptionId))
			.path("sourceDescriptions")
			.path(0);
		if (source.isMissingNode()) {
			throw FamilySearchHttp.notFound(subject);
		}
		return Gedcomx.source(source);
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
		String before = readNote(token, personId, noteId).toString();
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
		String before = readNote(token, personId, noteId).toString();
		this.http.write("note of " + personId,
				() -> this.api.deleteNote(bearer(token), encoded(reason), personId, noteId));
		return new Result("Note deleted", noteId, before);
	}

	private static Fact merge(JsonNode old, Fact change) {
		String date = (change.date() != null) ? change.date() : Gedcomx.text(old.path("date").path("original"));
		String formal = change.dateFormal();
		if (formal == null && change.date() == null) {
			// The date is unchanged, so its formal form still holds
			formal = Gedcomx.text(old.path("date").path("formal"));
		}
		return new Fact(null, date, formal,
				(change.place() != null) ? change.place() : Gedcomx.text(old.path("place").path("original")),
				(change.value() != null) ? change.value() : Gedcomx.text(old.path("value")));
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

	private static JsonNode conclusion(JsonNode owner, String field, String id) {
		for (JsonNode node : owner.path(field)) {
			if (id.equals(Gedcomx.text(node.path("id")))) {
				return node;
			}
		}
		return null;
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
