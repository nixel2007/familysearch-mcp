package io.github.nixel2007.familysearch.client;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.nixel2007.familysearch.client.EditView.Fact;
import io.github.nixel2007.familysearch.client.EditView.Name;
import io.github.nixel2007.familysearch.client.EditView.NewPerson;
import io.github.nixel2007.familysearch.client.EditView.Result;
import io.github.nixel2007.familysearch.client.EditView.Source;
import io.github.nixel2007.familysearch.client.FamilySearchHttp.Written;
import tools.jackson.databind.JsonNode;

import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

/**
 * Правка дерева FamilySearch. У каждой правки есть причина: она попадает в историю
 * изменений карточки.
 */
public class FamilySearchEditor {

	private static final String API = "https://api.familysearch.org";

	private static final String TREE = "/platform/tree";

	private static final String SOURCES = "/platform/sources/descriptions";

	private static final String GEDCOMX = "http://gedcomx.org/";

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
		requireReason(reason);
		if (!StringUtils.hasText(person.given()) && !StringUtils.hasText(person.surname())) {
			throw new IllegalArgumentException("Укажите имя или фамилию.");
		}
		List<Object> facts = new ArrayList<>();
		if (person.birth() != null) {
			facts.add(fact(null, GEDCOMX + "Birth", person.birth()));
		}
		if (person.death() != null) {
			facts.add(fact(null, GEDCOMX + "Death", person.death()));
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("living", person.living());
		body.put("gender", Map.of("type", sexType(person.sex())));
		body.put("names", List.of(name(null, new Name(GEDCOMX + "BirthName", person.given(), person.surname(), true))));
		if (!facts.isEmpty()) {
			body.put("facts", facts);
		}
		body.put("attribution", attribution(reason));
		Written written = this.http.post(token, TREE + "/persons", Map.of("persons", List.of(body)),
				"создание человека");
		return new Result("Человек создан", written.id(), null);
	}

	public Result deletePerson(String token, String personId, String reason) {
		requireReason(reason);
		this.http.delete(token, person(personId), reason, "удаление " + personId);
		return new Result("Человек удалён из дерева", personId, null);
	}

	public Result saveFact(String token, String personId, String factId, Fact fact, String reason) {
		return saveFact(token, person(personId), "persons", personId, factId, fact, reason);
	}

	public Result saveCoupleFact(String token, String relationshipId, String factId, Fact fact, String reason) {
		return saveFact(token, relationship("couple", relationshipId), "relationships", relationshipId, factId, fact,
				reason);
	}

	private Result saveFact(String token, String path, String kind, String ownerId, String factId, Fact fact,
			String reason) {
		requireReason(reason);
		String subject = "факт у " + ownerId;
		String before = null;
		String type = (fact.type() != null) ? factType(fact.type()) : null;
		Fact merged = fact;
		if (factId != null) {
			JsonNode old = conclusion(this.http.get(token, path, subject).path(kind).path(0), "facts", factId);
			if (old == null) {
				throw FamilySearchHttp.notFound("факт " + factId + " у " + ownerId);
			}
			before = Gedcomx.describe(old);
			type = (type != null) ? type : old.path("type").asString();
			merged = merge(old, fact);
		}
		if (type == null) {
			throw new IllegalArgumentException("Укажите тип факта, например Birth, Residence или «Сословие».");
		}
		Map<String, Object> body = fact(factId, type, merged);
		if (body.size() == ((factId != null) ? 2 : 1)) {
			throw new IllegalArgumentException("У факта должны быть дата, место или значение.");
		}
		body.put("attribution", attribution(reason));
		Written written = this.http.post(token, path, owner(kind, ownerId, "facts", List.of(body)), subject);
		return (factId != null) ? new Result("Факт изменён", factId, before)
				: new Result("Факт добавлен", written.id(), null);
	}

	public Result saveName(String token, String personId, String nameId, Name name, String reason) {
		requireReason(reason);
		String path = person(personId);
		String subject = "имя у " + personId;
		String before = null;
		Name merged = new Name(nameType(name.type()), name.given(), name.surname(), name.preferred());
		if (nameId != null) {
			JsonNode old = conclusion(this.http.get(token, path, subject).path("persons").path(0), "names", nameId);
			if (old == null) {
				throw FamilySearchHttp.notFound("имя " + nameId + " у " + personId);
			}
			before = Gedcomx.describe(old);
			PersonView.NameView current = Gedcomx.name(old);
			merged = new Name((merged.type() != null) ? merged.type() : Gedcomx.text(old.path("type")),
					(name.given() != null) ? name.given() : current.given(),
					(name.surname() != null) ? name.surname() : current.surname(),
					(name.preferred() != null) ? name.preferred() : Boolean.valueOf(current.preferred()));
		}
		if (!StringUtils.hasText(merged.given()) && !StringUtils.hasText(merged.surname())) {
			throw new IllegalArgumentException("Укажите имя или фамилию.");
		}
		Map<String, Object> body = name(nameId, merged);
		body.put("attribution", attribution(reason));
		Written written = this.http.post(token, path, owner("persons", personId, "names", List.of(body)), subject);
		return (nameId != null) ? new Result("Имя изменено", nameId, before)
				: new Result("Имя добавлено", written.id(), null);
	}

	public Result setSex(String token, String personId, String sex, String reason) {
		requireReason(reason);
		this.http.post(token, person(personId), owner("persons", personId, "gender",
				Map.of("type", sexType(sex), "attribution", attribution(reason))), "пол у " + personId);
		return new Result("Пол изменён", personId, null);
	}

	public Result deleteConclusion(String token, String personId, String conclusionId, String reason) {
		requireReason(reason);
		String path = person(personId);
		String subject = "факт или имя " + conclusionId + " у " + personId;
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
		return new Result("Удалено", conclusionId, Gedcomx.describe(old));
	}

	public Result linkParents(String token, String childId, String parent1Id, String parent1Type, String parent2Id,
			String parent2Type, String reason) {
		requireReason(reason);
		if (parent1Id == null && parent2Id == null) {
			throw new IllegalArgumentException("Укажите хотя бы одного родителя.");
		}
		Map<String, Object> body = new LinkedHashMap<>();
		putParent(body, "parent1", parent1Id, parent1Type);
		putParent(body, "parent2", parent2Id, parent2Type);
		body.put("child", reference(childId));
		body.put("attribution", attribution(reason));
		Written written = this.http.post(token, TREE + "/relationships",
				Map.of("childAndParentsRelationships", List.of(body)), "связь с родителями у " + childId);
		return new Result("Родители привязаны", written.id(), null);
	}

	public Result linkSpouses(String token, String person1Id, String person2Id, Fact marriage, String reason) {
		requireReason(reason);
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("type", GEDCOMX + "Couple");
		body.put("person1", reference(person1Id));
		body.put("person2", reference(person2Id));
		if (marriage != null) {
			body.put("facts", List.of(fact(null, GEDCOMX + "Marriage", marriage)));
		}
		body.put("attribution", attribution(reason));
		Written written = this.http.post(token, TREE + "/relationships", Map.of("relationships", List.of(body)),
				"брак " + person1Id + " и " + person2Id);
		return new Result("Супруги связаны", written.id(), null);
	}

	public Result deleteRelationship(String token, String kind, String relationshipId, String reason) {
		requireReason(reason);
		this.http.delete(token, relationship(kind, relationshipId), reason, "связь " + relationshipId);
		return new Result("Связь удалена, сами люди остались", relationshipId, null);
	}

	public Result addSource(String token, String personId, Source source, String reason) {
		requireReason(reason);
		String path = person(personId);
		if (!StringUtils.hasText(source.title())) {
			throw new IllegalArgumentException("Укажите название источника.");
		}
		Written created = this.http.post(token, SOURCES,
				Map.of("sourceDescriptions", List.of(source(null, source, reason))), "создание источника");
		if (created.id() == null) {
			throw new FamilySearchException(FamilySearchException.Reason.UPSTREAM,
					"FamilySearch создал источник, но не назвал его id, поэтому к человеку он не прикреплён.");
		}
		try {
			this.http.post(token, path, owner("persons", personId, "sources",
					List.of(Map.of("description", API + SOURCES + "/" + created.id(), "attribution",
							attribution(reason)))),
					"источник у " + personId);
		}
		catch (FamilySearchException ex) {
			throw new FamilySearchException(ex.reason(),
					"Источник " + created.id() + " создан, но не прикреплён. " + ex.getMessage());
		}
		return new Result("Источник создан и прикреплён", created.id(), null);
	}

	public Result saveSource(String token, String descriptionId, Source source, String reason) {
		requireReason(reason);
		String path = SOURCES + "/" + FamilySearchHttp.requireId(descriptionId);
		String subject = "источник " + descriptionId;
		JsonNode old = this.http.get(token, path, subject).path("sourceDescriptions").path(0);
		if (old.isMissingNode()) {
			throw FamilySearchHttp.notFound(subject);
		}
		Source current = Gedcomx.source(old);
		Source merged = new Source((source.title() != null) ? source.title() : current.title(),
				(source.url() != null) ? source.url() : current.url(),
				(source.citation() != null) ? source.citation() : current.citation(),
				(source.note() != null) ? source.note() : current.note());
		this.http.post(token, path, Map.of("sourceDescriptions", List.of(source(descriptionId, merged, reason))),
				subject);
		return new Result("Источник изменён", descriptionId, current.toString());
	}

	public Result detachSource(String token, String personId, String referenceId, String reason) {
		requireReason(reason);
		this.http.delete(token,
				person(personId) + "/source-references/" + FamilySearchHttp.requireInnerId(referenceId), reason,
				"источник у " + personId);
		return new Result("Источник откреплён, но не удалён", referenceId, null);
	}

	public Result saveNote(String token, String personId, String noteId, String subject, String text, String reason) {
		requireReason(reason);
		String path = person(personId) + "/notes";
		Map<String, Object> note = new LinkedHashMap<>();
		if (noteId != null) {
			path += "/" + FamilySearchHttp.requireInnerId(noteId);
			note.put("id", noteId);
		}
		note.put("subject", subject);
		note.put("text", text);
		note.put("attribution", attribution(reason));
		Written written = this.http.post(token, path, owner("persons", personId, "notes", List.of(note)),
				"заметка у " + personId);
		return (noteId != null) ? new Result("Заметка изменена", noteId, null)
				: new Result("Заметка добавлена", written.id(), null);
	}

	public Result deleteNote(String token, String personId, String noteId, String reason) {
		requireReason(reason);
		this.http.delete(token, person(personId) + "/notes/" + FamilySearchHttp.requireInnerId(noteId), reason,
				"заметка у " + personId);
		return new Result("Заметка удалена", noteId, null);
	}

	private static Fact merge(JsonNode old, Fact change) {
		String date = (change.date() != null) ? change.date() : Gedcomx.text(old.path("date").path("original"));
		String formal = change.dateFormal();
		if (formal == null && change.date() == null) {
			// Дату не меняли, значит, и её формальная запись остаётся верной
			formal = Gedcomx.text(old.path("date").path("formal"));
		}
		return new Fact(null, date, formal,
				(change.place() != null) ? change.place() : Gedcomx.text(old.path("place").path("original")),
				(change.value() != null) ? change.value() : Gedcomx.text(old.path("value")));
	}

	private static Map<String, Object> fact(String id, String type, Fact fact) {
		Map<String, Object> body = new LinkedHashMap<>();
		putText(body, "id", id);
		body.put("type", type);
		Map<String, Object> date = new LinkedHashMap<>();
		putText(date, "original", fact.date());
		putText(date, "formal", fact.dateFormal());
		if (!date.isEmpty()) {
			body.put("date", date);
		}
		if (StringUtils.hasText(fact.place())) {
			body.put("place", Map.of("original", fact.place()));
		}
		putText(body, "value", fact.value());
		return body;
	}

	private static Map<String, Object> name(String id, Name name) {
		List<Object> parts = new ArrayList<>();
		List<String> words = new ArrayList<>();
		if (StringUtils.hasText(name.given())) {
			parts.add(Map.of("type", GEDCOMX + "Given", "value", name.given()));
			words.add(name.given());
		}
		if (StringUtils.hasText(name.surname())) {
			parts.add(Map.of("type", GEDCOMX + "Surname", "value", name.surname()));
			words.add(name.surname());
		}
		Map<String, Object> body = new LinkedHashMap<>();
		putText(body, "id", id);
		putText(body, "type", name.type());
		if (name.preferred() != null) {
			body.put("preferred", name.preferred());
		}
		body.put("nameForms", List.of(Map.of("fullText", String.join(" ", words), "parts", parts)));
		return body;
	}

	private static Map<String, Object> source(String id, Source source, String reason) {
		Map<String, Object> body = new LinkedHashMap<>();
		putText(body, "id", id);
		putText(body, "about", source.url());
		if (StringUtils.hasText(source.title())) {
			body.put("titles", List.of(Map.of("value", source.title())));
		}
		if (StringUtils.hasText(source.citation())) {
			body.put("citations", List.of(Map.of("value", source.citation())));
		}
		if (StringUtils.hasText(source.note())) {
			body.put("notes", List.of(Map.of("text", source.note())));
		}
		body.put("attribution", attribution(reason));
		return body;
	}

	private static void putParent(Map<String, Object> body, String role, String parentId, String type) {
		if (parentId != null) {
			body.put(role, reference(parentId));
			if (StringUtils.hasText(type)) {
				body.put(role + "Facts", List.of(Map.of("type", GEDCOMX + type)));
			}
		}
	}

	private static Map<String, Object> owner(String kind, String id, String field, Object value) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("id", id);
		body.put(field, value);
		return Map.of(kind, List.of(body));
	}

	private static Map<String, Object> reference(String personId) {
		return Map.of("resource", API + person(personId), "resourceId", personId);
	}

	private static Map<String, Object> attribution(String reason) {
		return Map.of("changeMessage", reason);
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

	private static String relationship(String kind, String id) {
		String path = switch (String.valueOf(kind)) {
			case "couple" -> "/couple-relationships/";
			case "parents" -> "/child-and-parents-relationships/";
			default -> throw new IllegalArgumentException(
					"Вид связи: couple (супруги) или parents (ребёнок и родители).");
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
			default -> throw new IllegalArgumentException("Пол: Male, Female или Unknown.");
		};
	}

	private static void putText(Map<String, Object> body, String field, String value) {
		if (StringUtils.hasText(value)) {
			body.put(field, value);
		}
	}

	private static void requireReason(String reason) {
		if (!StringUtils.hasText(reason)) {
			throw new IllegalArgumentException("Укажите причину: она попадёт в историю изменений FamilySearch.");
		}
	}

}
