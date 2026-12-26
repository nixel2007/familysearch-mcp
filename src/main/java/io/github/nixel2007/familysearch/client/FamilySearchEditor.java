package io.github.nixel2007.familysearch.client;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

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

import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import static io.github.nixel2007.familysearch.client.FamilySearchHttp.requireReason;
import static io.github.nixel2007.familysearch.client.GedcomxDocument.GEDCOMX;

/**
 * Edits the FamilySearch tree. Every edit has a reason, which goes into the change
 * history of the profile.
 */
public class FamilySearchEditor {

	private static final String API = "https://api.familysearch.org";

	private static final String TREE = "/platform/tree";

	private static final String SOURCES = "/platform/sources/descriptions";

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

	public FamilySearchEditor(RestClient restClient) {
		this.http = new FamilySearchHttp(restClient);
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
		Written written = this.http.post(token, TREE + "/persons", GedcomxDocument.of(body), "creating a person");
		return new Result("Person created", written.id(), null);
	}

	public Result deletePerson(String token, String personId, String reason) {
		requireReason(reason);
		this.http.delete(token, person(personId), reason, "deleting " + personId);
		return new Result("Person deleted from the tree", personId, null);
	}

	public Result saveFact(String token, String personId, String factId, Fact fact, String reason) {
		return saveFact(token, person(personId), "persons", personId, factId, fact, reason,
				(body) -> GedcomxDocument.of(Person.change(personId, body)));
	}

	public Result saveCoupleFact(String token, String relationshipId, String factId, Fact fact, String reason) {
		return saveFact(token, relationship("couple", relationshipId), "relationships", relationshipId, factId, fact,
				reason, (body) -> GedcomxDocument.of(Couple.change(relationshipId, body)));
	}

	private Result saveFact(String token, String path, String kind, String ownerId, String factId, Fact fact,
			String reason, Function<GedcomxDocument.Fact, GedcomxDocument> document) {
		Attribution attribution = attribution(reason);
		String subject = "fact of " + ownerId;
		String before = null;
		String type = (fact.type() != null) ? factType(fact.type()) : null;
		Fact merged = fact;
		if (factId != null) {
			JsonNode old = conclusion(this.http.get(token, path, subject).path(kind).path(0), "facts", factId);
			if (old == null) {
				throw FamilySearchHttp.notFound("fact " + factId + " of " + ownerId);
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
			List<String> same = ids(this.http.get(token, path, subject).path(kind).path(0).path("facts"),
					(node) -> Gedcomx.alreadySays(node, body));
			if (!same.isEmpty()) {
				return new Result("Nothing added, the same fact is there already", same.getFirst(), null);
			}
		}
		Written written = this.http.post(token, path, document.apply(body), subject);
		if (factId != null) {
			return new Result("Fact changed", factId, before);
		}
		String id = (written.id() != null) ? written.id()
				: findAdded(token, path, kind, "facts", (node) -> Gedcomx.matches(node, body));
		return new Result("Fact added", id, null);
	}

	/**
	 * FamilySearch does not name the id of a new fact or name, so it is found by content.
	 * The edit itself has gone through by now, so not finding the id is not an error.
	 */
	private String findAdded(String token, String path, String kind, String field, Predicate<JsonNode> added) {
		try {
			List<String> ids = ids(this.http.get(token, path, "what was added").path(kind).path(0).path(field), added);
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
		String path = person(personId);
		String subject = "name of " + personId;
		String before = null;
		Name merged = new Name(nameType(name.type()), name.given(), name.surname(), name.preferred());
		if (nameId != null) {
			JsonNode old = conclusion(this.http.get(token, path, subject).path("persons").path(0), "names", nameId);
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
			List<String> same = ids(this.http.get(token, path, subject).path("persons").path(0).path("names"),
					(node) -> Gedcomx.alreadySays(node, body));
			if (!same.isEmpty()) {
				return new Result("Nothing added, the same name is there already", same.getFirst(), null);
			}
		}
		Written written = this.http.post(token, path, GedcomxDocument.of(Person.change(personId, body)), subject);
		if (nameId != null) {
			return new Result("Name changed", nameId, before);
		}
		String id = (written.id() != null) ? written.id()
				: findAdded(token, path, "persons", "names", (node) -> Gedcomx.matches(node, body));
		return new Result("Name added", id, null);
	}

	public Result setSex(String token, String personId, String sex, String reason) {
		Person body = Person.change(personId, new Gender(sexType(sex), attribution(reason)));
		this.http.post(token, person(personId), GedcomxDocument.of(body), "sex of " + personId);
		return new Result("Sex changed", personId, null);
	}

	public Result deleteConclusion(String token, String personId, String conclusionId, String reason) {
		requireReason(reason);
		String path = person(personId);
		String subject = "fact or name " + conclusionId + " of " + personId;
		JsonNode person = this.http.get(token, path, subject).path("persons").path(0);
		JsonNode old = conclusion(person, "facts", conclusionId);
		if (old == null) {
			old = conclusion(person, "names", conclusionId);
		}
		if (old == null) {
			throw FamilySearchHttp.notFound(subject);
		}
		this.http.delete(token, path + "/conclusions/" + FamilySearchHttp.requireInnerId(conclusionId), reason,
				subject);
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
		Written written = this.http.post(token, TREE + "/relationships", GedcomxDocument.of(body),
				"linking parents of " + childId);
		return new Result("Parents linked", written.id(), null);
	}

	public Result linkSpouses(String token, String person1Id, String person2Id, Fact marriage, String reason) {
		Attribution attribution = attribution(reason);
		List<GedcomxDocument.Fact> facts = (marriage != null)
				? List.of(GedcomxDocument.Fact.of(null, GEDCOMX + "Marriage", marriage, null)) : List.of();
		Couple body = Couple.create(reference(person1Id), reference(person2Id), facts, attribution);
		Written written = this.http.post(token, TREE + "/relationships", GedcomxDocument.of(body),
				"linking spouses " + person1Id + " and " + person2Id);
		return new Result("Spouses linked", written.id(), null);
	}

	public Result deleteRelationship(String token, String kind, String relationshipId, String reason) {
		requireReason(reason);
		this.http.delete(token, relationship(kind, relationshipId), reason, "relationship " + relationshipId);
		return new Result("Relationship deleted, the people stay", relationshipId, null);
	}

	public Result addSource(String token, String personId, Source source, String reason) {
		Attribution attribution = attribution(reason);
		String path = person(personId);
		if (!StringUtils.hasText(source.title())) {
			throw new IllegalArgumentException("Give the source title.");
		}
		Written created = this.http.post(token, SOURCES,
				GedcomxDocument.of(SourceDescription.of(null, source, attribution)), "creating a source");
		if (created.id() == null) {
			throw new FamilySearchException(FamilySearchException.Reason.UPSTREAM,
					"FamilySearch created the source but gave no id, so it is not attached to the person.");
		}
		SourceReference reference = new SourceReference(API + SOURCES + "/" + created.id(), attribution);
		try {
			this.http.post(token, path, GedcomxDocument.of(Person.change(personId, reference)),
					"source of " + personId);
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
		this.http.post(token, sourcePath(descriptionId),
				GedcomxDocument.of(SourceDescription.of(descriptionId, merged, attribution)),
				"source " + descriptionId);
		return new Result("Source changed", descriptionId, current.toString());
	}

	public Result detachSource(String token, String personId, String referenceId, String reason) {
		requireReason(reason);
		this.http.delete(token,
				person(personId) + "/source-references/" + FamilySearchHttp.requireInnerId(referenceId), reason,
				"source of " + personId);
		return new Result("Source detached but not deleted", referenceId, null);
	}

	public Result deleteSource(String token, String descriptionId, String reason) {
		requireReason(reason);
		Source current = readSource(token, descriptionId);
		this.http.delete(token, sourcePath(descriptionId), reason, "source " + descriptionId);
		return new Result("Source deleted", descriptionId, current.toString());
	}

	private Source readSource(String token, String descriptionId) {
		String subject = "source " + descriptionId;
		JsonNode source = this.http.get(token, sourcePath(descriptionId), subject)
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
		if (noteId == null) {
			Written written = this.http.post(token, notesPath(personId), body, "note of " + personId);
			return new Result("Note added", written.id(), null);
		}
		String path = notePath(personId, noteId);
		String before = readNote(token, personId, noteId).toString();
		this.http.post(token, path, body, "note of " + personId);
		return new Result("Note changed", noteId, before);
	}

	private NoteView readNote(String token, String personId, String noteId) {
		return Gedcomx.notes(this.http.get(token, notesPath(personId), "notes of " + personId))
			.stream()
			.filter((note) -> noteId.equals(note.id()))
			.findFirst()
			.orElseThrow(() -> FamilySearchHttp.notFound("note " + noteId + " of " + personId));
	}

	public Result deleteNote(String token, String personId, String noteId, String reason) {
		requireReason(reason);
		String path = notePath(personId, noteId);
		String before = readNote(token, personId, noteId).toString();
		this.http.delete(token, path, reason, "note of " + personId);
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
		return new ResourceReference(API + person(personId), personId);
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

	private static String person(String personId) {
		return TREE + "/persons/" + FamilySearchHttp.requireId(personId);
	}

	private static String notesPath(String personId) {
		return person(personId) + "/notes";
	}

	private static String notePath(String personId, String noteId) {
		return notesPath(personId) + "/" + FamilySearchHttp.requireInnerId(noteId);
	}

	private static String sourcePath(String descriptionId) {
		return SOURCES + "/" + FamilySearchHttp.requireId(descriptionId);
	}

	private static String relationship(String kind, String id) {
		String path = switch (String.valueOf(kind)) {
			case "couple" -> "/couple-relationships/";
			case "parents" -> "/child-and-parents-relationships/";
			default -> throw new IllegalArgumentException(
					"Relationship kind must be couple (spouses) or parents (a child and parents).");
		};
		return TREE + path + FamilySearchHttp.requireId(id);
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
