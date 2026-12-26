package io.github.nixel2007.familysearch.client;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import io.github.nixel2007.familysearch.client.AttachmentsView.MemoryView;
import io.github.nixel2007.familysearch.client.AttachmentsView.NoteView;
import io.github.nixel2007.familysearch.client.AttachmentsView.SourceView;
import io.github.nixel2007.familysearch.client.ChangesView.Change;
import io.github.nixel2007.familysearch.client.PersonView.FactView;
import io.github.nixel2007.familysearch.client.RelativesView.ParentsView;
import io.github.nixel2007.familysearch.client.RelativesView.RelativeView;
import io.github.nixel2007.familysearch.client.RelativesView.SpouseView;
import io.github.nixel2007.familysearch.client.SearchView.PersonHit;
import io.github.nixel2007.familysearch.client.SearchView.PlaceHit;
import io.github.nixel2007.familysearch.client.SearchView.RecordHit;
import io.github.nixel2007.familysearch.client.SearchView.RecordPerson;
import io.github.nixel2007.familysearch.client.SearchView.RecordView;
import tools.jackson.databind.JsonNode;

import org.springframework.web.util.UriComponentsBuilder;

/**
 * Turns FamilySearch answers (GEDCOM X) into a short form for the model.
 */
final class Gedcomx {

	private static final String SITE = "https://www.familysearch.org";

	private static final Pattern RESTORE_LINK = Pattern.compile("/changes/([^/?]+)/restore");

	private Gedcomx() {
	}

	static PersonView person(String personId, JsonNode person) {
		JsonNode display = person.path("display");
		List<PersonView.NameView> names = new ArrayList<>();
		for (JsonNode name : person.path("names")) {
			names.add(name(name));
		}
		String id = person.path("id").asString(personId);
		return new PersonView(id, text(display.path("name")), text(display.path("gender")),
				person.path("living").asBoolean(false), text(display.path("lifespan")), names,
				facts(person.path("facts")), personUrl(id));
	}

	static RelativesView relatives(String personId, JsonNode document) {
		Map<String, RelativeView> people = new HashMap<>();
		for (JsonNode person : document.path("persons")) {
			JsonNode display = person.path("display");
			String id = text(person.path("id"));
			people.put(id, new RelativeView(id, text(display.path("name")), text(display.path("gender")),
					text(display.path("lifespan")), person.path("living").asBoolean(false)));
		}
		List<ParentsView> parents = new ArrayList<>();
		List<ParentsView> children = new ArrayList<>();
		List<ParentsView> others = new ArrayList<>();
		for (JsonNode link : document.path("childAndParentsRelationships")) {
			ParentsView view = new ParentsView(text(link.path("id")), relative(people, link.path("child")),
					relative(people, link.path("parent1")), parentType(link.path("parent1Facts")),
					relative(people, link.path("parent2")), parentType(link.path("parent2Facts")));
			if (refersTo(link.path("child"), personId)) {
				parents.add(view);
			}
			else if (refersTo(link.path("parent1"), personId) || refersTo(link.path("parent2"), personId)) {
				children.add(view);
			}
			else {
				others.add(view);
			}
		}
		// The answer includes grandparents too, so siblings are only children of the same parents
		Set<String> parentIds = parents.stream()
			.flatMap((view) -> Stream.of(view.parent1(), view.parent2()))
			.filter(Objects::nonNull)
			.map(RelativeView::id)
			.collect(Collectors.toSet());
		List<ParentsView> siblings = others.stream()
			.filter((view) -> Stream.of(view.parent1(), view.parent2())
				.anyMatch((parent) -> parent != null && parentIds.contains(parent.id())))
			.toList();
		List<SpouseView> spouses = new ArrayList<>();
		for (JsonNode couple : document.path("relationships")) {
			JsonNode spouse = null;
			if (refersTo(couple.path("person1"), personId)) {
				spouse = couple.path("person2");
			}
			else if (refersTo(couple.path("person2"), personId)) {
				spouse = couple.path("person1");
			}
			if (spouse != null && "Couple".equals(shortType(text(couple.path("type"))))) {
				spouses.add(new SpouseView(text(couple.path("id")), relative(people, spouse),
						facts(couple.path("facts"))));
			}
		}
		return new RelativesView(personId, parents, spouses, children, siblings);
	}

	static PersonView.NameView name(JsonNode name) {
		JsonNode form = name.path("nameForms").path(0);
		String given = null;
		String surname = null;
		for (JsonNode part : form.path("parts")) {
			String type = shortType(text(part.path("type")));
			if ("Given".equals(type)) {
				given = text(part.path("value"));
			}
			else if ("Surname".equals(type)) {
				surname = text(part.path("value"));
			}
		}
		return new PersonView.NameView(text(name.path("id")), shortType(text(name.path("type"))), given, surname,
				text(form.path("fullText")), name.path("preferred").asBoolean(false));
	}

	/**
	 * A fact or a name as one line, to tell what was there before an edit.
	 */
	static String describe(JsonNode conclusion) {
		return conclusion.has("nameForms") ? name(conclusion).toString()
				: facts(List.of(conclusion)).getFirst().toString();
	}

	/**
	 * Whether this is the fact that was sent. The formal date is not compared:
	 * FamilySearch may write it its own way.
	 */
	static boolean matches(JsonNode node, GedcomxDocument.Fact sent) {
		FactView fact = facts(List.of(node)).getFirst();
		return Objects.equals(fact.type(), shortType(sent.type())) && Objects.equals(fact.value(), sent.value())
				&& Objects.equals(fact.date(), (sent.date() != null) ? sent.date().original() : null)
				&& Objects.equals(fact.place(), (sent.place() != null) ? sent.place().original() : null);
	}

	static boolean matches(JsonNode node, GedcomxDocument.Name sent) {
		PersonView.NameView name = name(node);
		return Objects.equals(name.type(), shortType(sent.type()))
				&& Objects.equals(name.fullText(), sent.nameForms().getFirst().fullText())
				&& Objects.equals(name.given(), sent.part("Given"))
				&& Objects.equals(name.surname(), sent.part("Surname"));
	}

	/**
	 * Whether adding this fact would change nothing, so that a repeated request does not
	 * leave a second copy.
	 */
	static boolean alreadySays(JsonNode node, GedcomxDocument.Fact sent) {
		String formal = (sent.date() != null) ? sent.date().formal() : null;
		return matches(node, sent)
				&& (formal == null || formal.equals(text(node.path("date").path("formal"))));
	}

	static boolean alreadySays(JsonNode node, GedcomxDocument.Name sent) {
		return matches(node, sent)
				&& (sent.preferred() == null || sent.preferred() == node.path("preferred").asBoolean(false));
	}

	static EditView.Source source(JsonNode description) {
		return new EditView.Source(title(description), text(description.path("about")),
				text(description.path("citations").path(0).path("value")),
				text(description.path("notes").path(0).path("text")));
	}

	static List<SourceView> sources(JsonNode document) {
		List<SourceView> sources = new ArrayList<>();
		for (JsonNode reference : document.path("persons").path(0).path("sources")) {
			String descriptionId = text(reference.path("descriptionId"));
			JsonNode description = byId(document.path("sourceDescriptions"), descriptionId);
			sources.add(new SourceView(text(reference.path("id")), descriptionId, title(description),
					text(description.path("about")), citation(description),
					text(description.path("notes").path(0).path("text"))));
		}
		return sources;
	}

	static List<NoteView> notes(JsonNode document) {
		List<NoteView> notes = new ArrayList<>();
		for (JsonNode note : document.path("persons").path(0).path("notes")) {
			notes.add(new NoteView(text(note.path("id")), text(note.path("subject")), text(note.path("text"))));
		}
		return notes;
	}

	static ChangesView changes(String personId, JsonNode feed) {
		List<Change> changes = new ArrayList<>();
		for (JsonNode entry : feed.path("entries")) {
			JsonNode info = entry.path("changeInfo").path(0);
			JsonNode people = entry.path("content").path("gedcomx").path("persons");
			JsonNode before = info.has("original") ? info.path("original") : info.path("removed");
			String restoreId = restoreId(entry);
			changes.add(new Change((restoreId != null) ? restoreId : text(entry.path("id")), text(entry.path("title")),
					Instant.ofEpochMilli(entry.path("updated").asLong(0)),
					text(entry.path("contributors").path(0).path("name")), text(info.path("reason")),
					conclusions(byId(people, text(before.path("resourceId")))),
					conclusions(byId(people, text(info.path("resulting").path("resourceId")))),
					restoreId != null));
		}
		String next = text(feed.path("links").path("next").path("href"));
		return new ChangesView(personId, changes, (next != null)
				? UriComponentsBuilder.fromUriString(next).build().getQueryParams().getFirst("from") : null);
	}

	/**
	 * Restoring takes the id from the link, which is not the id of the history entry.
	 */
	private static String restoreId(JsonNode entry) {
		Matcher link = RESTORE_LINK.matcher(entry.path("links").path("restore").path("href").asString(""));
		return link.find() ? link.group(1) : null;
	}

	/**
	 * Everything the history says about a person at one moment, or {@code null}.
	 */
	private static String conclusions(JsonNode person) {
		String sex = shortType(text(person.path("gender").path("type")));
		String conclusions = Stream
			.concat(Stream.of("names", "facts")
				.flatMap((field) -> person.path(field).valueStream())
				.map(Gedcomx::describe), Stream.ofNullable(sex))
			.collect(Collectors.joining("; "));
		return conclusions.isEmpty() ? null : conclusions;
	}

	static List<MemoryView> memories(JsonNode document) {
		List<MemoryView> memories = new ArrayList<>();
		for (JsonNode memory : document.path("sourceDescriptions")) {
			memories.add(new MemoryView(text(memory.path("id")), title(memory), text(memory.path("mediaType")),
					text(memory.path("about"))));
		}
		return memories;
	}

	static List<PersonHit> people(JsonNode feed) {
		List<PersonHit> hits = new ArrayList<>();
		for (JsonNode entry : feed.path("entries")) {
			String id = text(entry.path("id"));
			JsonNode display = byId(entry.path("content").path("gedcomx").path("persons"), id).path("display");
			hits.add(new PersonHit(id, text(display.path("name")), text(display.path("gender")),
					text(display.path("birthDate")), text(display.path("birthPlace")),
					text(display.path("deathDate")), text(display.path("deathPlace")), personUrl(id)));
		}
		return hits;
	}

	static List<PlaceHit> places(JsonNode feed) {
		List<PlaceHit> hits = new ArrayList<>();
		for (JsonNode entry : feed.path("entries")) {
			// The place itself comes first, followed by the places that contain it
			JsonNode place = entry.path("content").path("gedcomx").path("places").path(0);
			hits.add(new PlaceHit(text(place.path("id")), text(place.path("display").path("fullName")),
					text(place.path("display").path("type")), number(place.path("latitude")),
					number(place.path("longitude"))));
		}
		return hits;
	}

	static List<RecordHit> records(JsonNode feed) {
		List<RecordHit> hits = new ArrayList<>();
		for (JsonNode entry : feed.path("entries")) {
			JsonNode document = entry.path("content").path("gedcomx");
			String id = text(entry.path("id"));
			String principal = null;
			List<String> others = new ArrayList<>();
			for (JsonNode person : document.path("persons")) {
				String name = displayName(person);
				if (principal == null && person.path("principal").asBoolean(false)) {
					principal = name;
				}
				else if (name != null) {
					others.add(name);
				}
			}
			JsonNode record = ofType(document, "Record");
			JsonNode coverage = record.path("coverage").path(0);
			hits.add(new RecordHit(id, principal, title(record), collection(document, record),
					text(coverage.path("temporal").path("original")),
					text(coverage.path("spatial").path("original")), others, recordUrl(id)));
		}
		return hits;
	}

	static RecordView record(String recordId, JsonNode document) {
		JsonNode record = ofType(document, "Record");
		JsonNode coverage = record.path("coverage").path(0);
		List<RecordPerson> people = new ArrayList<>();
		for (JsonNode person : document.path("persons")) {
			String gender = text(person.path("display").path("gender"));
			people.add(new RecordPerson(displayName(person),
					(gender != null) ? gender : shortType(text(person.path("gender").path("type"))),
					facts(person.path("facts"))));
		}
		return new RecordView(recordId, title(record), collection(document, record), citation(record),
				text(coverage.path("temporal").path("original")), text(coverage.path("spatial").path("original")),
				people, text(ofType(document, "DigitalArtifact").path("about")), recordUrl(recordId));
	}

	private static List<FactView> facts(Iterable<JsonNode> nodes) {
		List<FactView> facts = new ArrayList<>();
		for (JsonNode fact : nodes) {
			facts.add(new FactView(text(fact.path("id")), shortType(text(fact.path("type"))),
					text(fact.path("value")), text(fact.path("date").path("original")),
					text(fact.path("date").path("formal")), text(fact.path("place").path("original"))));
		}
		return facts;
	}

	private static RelativeView relative(Map<String, RelativeView> people, JsonNode reference) {
		String id = text(reference.path("resourceId"));
		return (id != null) ? people.getOrDefault(id, new RelativeView(id, null, null, null, false)) : null;
	}

	private static boolean refersTo(JsonNode reference, String personId) {
		return personId.equals(text(reference.path("resourceId")));
	}

	private static String parentType(JsonNode facts) {
		return shortType(text(facts.path(0).path("type")));
	}

	private static JsonNode byId(JsonNode nodes, String id) {
		return StreamSupport.stream(nodes.spliterator(), false)
			.filter((node) -> id != null && id.equals(text(node.path("id"))))
			.findFirst()
			.orElseGet(() -> nodes.path(-1));
	}

	private static JsonNode ofType(JsonNode document, String type) {
		JsonNode descriptions = document.path("sourceDescriptions");
		return StreamSupport.stream(descriptions.spliterator(), false)
			.filter((node) -> type.equals(shortType(text(node.path("resourceType")))))
			.findFirst()
			.orElseGet(() -> descriptions.path(-1));
	}

	private static String collection(JsonNode document, JsonNode record) {
		return title(byId(document.path("sourceDescriptions"),
				text(record.path("componentOf").path("descriptionId"))));
	}

	private static String title(JsonNode description) {
		return text(description.path("titles").path(0).path("value"));
	}

	private static String citation(JsonNode description) {
		String value = text(description.path("citations").path(0).path("value"));
		return (value != null) ? value.replaceAll("</?[a-zA-Z]+>", "") : null;
	}

	private static String displayName(JsonNode person) {
		String displayed = text(person.path("display").path("name"));
		return (displayed != null) ? displayed : fullText(person.path("names").path(0));
	}

	private static String fullText(JsonNode name) {
		return text(name.path("nameForms").path(0).path("fullText"));
	}

	private static String personUrl(String id) {
		return SITE + "/tree/person/details/" + id;
	}

	private static String recordUrl(String id) {
		return SITE + "/ark:/61903/1:1:" + id;
	}

	private static Double number(JsonNode node) {
		return node.isNumber() ? node.asDouble() : null;
	}

	static String text(JsonNode node) {
		return node.isMissingNode() || node.isNull() ? null : node.asString();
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
