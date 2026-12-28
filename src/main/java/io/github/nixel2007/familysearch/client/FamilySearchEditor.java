package io.github.nixel2007.familysearch.client;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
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
import io.github.nixel2007.familysearch.client.GedcomxDocument.NameForm;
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

	private static final GedcomxDocument.Name NO_NAME = new GedcomxDocument.Name(null, null, null, null);

	private final FamilySearchHttp http;

	private final FamilySearchApi api;

	private final LatinForms latinForms;

	public FamilySearchEditor(RestClient restClient) {
		this.http = new FamilySearchHttp(restClient);
		this.api = this.http.api();
		this.latinForms = new LatinForms(this.http);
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
		requireLatinFormToMakeSense(person.nameLanguage(), person.givenLatin(), person.surnameLatin());
		GedcomxDocument.Name name = newName(GEDCOMX + "BirthName", new Name(null, person.nameLanguage(),
				person.given(), person.surname(), person.givenLatin(), person.surnameLatin(), true), null);
		requireKnownPlace(token, person.birth());
		requireKnownPlace(token, person.death());
		List<GedcomxDocument.Fact> facts = new ArrayList<>();
		if (person.birth() != null) {
			facts.add(GedcomxDocument.Fact.of(GEDCOMX + "Birth", person.birth(), null));
		}
		if (person.death() != null) {
			facts.add(GedcomxDocument.Fact.of(GEDCOMX + "Death", person.death(), null));
		}
		Gender gender = new Gender(null, sexType(person.sex()), null);
		// Other people's living relatives are hidden, so there is nobody to compare with
		if (!person.living() && !differentPerson) {
			List<Duplicate> known = peopleLike(token, Person.create(false, gender, name, facts, null));
			if (!known.isEmpty()) {
				return new CreationView("Nobody was created: the tree already has people like this. If one of them is "
						+ "this person, use them. If none is, call again with differentPerson.", null, known);
			}
		}
		GedcomxDocument.Name saved = withLatinForm(token, name);
		Person body = Person.create(person.living(), gender, saved, facts, attribution);
		Written written = this.http.write("creating a person",
				() -> this.api.createPerson(bearer(token), GedcomxDocument.of(body)));
		return new CreationView("Person created" + aboutForms(NO_NAME, saved), written.id(), List.of());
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
		String type = (fact.type() != null) ? factType(fact.type()) : null;
		if (factId != null) {
			GedcomxDocument.Fact old = byId(owner.facts().apply(subject), factId)
				.orElseThrow(() -> FamilySearchHttp.notFound("fact " + factId + " of " + owner.id()));
			GedcomxDocument.Fact changed = requireContent(old.changed(type, fact, attribution));
			owner.change().apply(subject, document.apply(changed));
			return new Result("Fact changed", factId, Gedcomx.content(old));
		}
		if (type == null) {
			throw new IllegalArgumentException("Give the fact type, such as Birth, Residence or a custom name.");
		}
		GedcomxDocument.Fact body = requireContent(GedcomxDocument.Fact.of(type, fact, attribution));
		Optional<GedcomxDocument.Fact> same = owner.facts()
			.apply(subject)
			.stream()
			.filter((found) -> Gedcomx.alreadySays(found, body))
			.findFirst();
		if (same.isPresent()) {
			boolean linked = body.placeId() == null || body.placeId().equals(same.get().placeId());
			return new Result("Nothing added, the same fact is there already"
					+ (linked ? "" : ". To link its place, call again with its factId and placeId"), same.get().id(),
					null);
		}
		Written written = owner.change().apply(subject, document.apply(body));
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
		requireLatinFormToMakeSense(name.language(), name.givenLatin(), name.surnameLatin());
		String subject = "name of " + personId;
		String type = nameType(name.type());
		List<GedcomxDocument.Name> names = readPerson(token, personId, subject).names();
		if (nameId != null) {
			GedcomxDocument.Name old = byId(names, nameId)
				.orElseThrow(() -> FamilySearchHttp.notFound("name " + nameId + " of " + personId));
			List<NameForm> forms = changedForms(token, old, name);
			GedcomxDocument.Name body = old.changed(type, name.preferred(), forms, attribution);
			changePerson(token, personId, GedcomxDocument.of(Person.change(personId, body)), subject);
			return new Result("Name changed" + aboutForms(old, body) + aboutLostForms(token, personId, body), nameId,
					Gedcomx.content(old));
		}
		GedcomxDocument.Name plain = newName(type, name, attribution);
		Optional<GedcomxDocument.Name> same = names.stream()
			.filter((found) -> Gedcomx.alreadySays(found, plain))
			.findFirst();
		if (same.isPresent()) {
			boolean sameForms = plain.nameForms()
				.stream()
				.allMatch((form) -> same.get().nameForms().stream().anyMatch(form::saysSameAs));
			return new Result("Nothing added, the same name is there already"
					+ (sameForms ? "" : ". To save its Latin form, call again with its nameId"), same.get().id(), null);
		}
		GedcomxDocument.Name body = withLatinForm(token, plain);
		Written written = changePerson(token, personId, GedcomxDocument.of(Person.change(personId, body)), subject);
		String id = (written.id() != null) ? written.id()
				: findAdded(() -> readPerson(token, personId, "what was added").names(),
						(found) -> Gedcomx.matches(found, body));
		return new Result("Name added" + aboutForms(NO_NAME, body), id, null);
	}

	private static GedcomxDocument.Name newName(String type, Name name, Attribution attribution) {
		requireName(name.given(), name.surname());
		NameForm main = NameForm.of(name.language(), name.given(), name.surname());
		NameForm latin = hasLatinForm(name)
				? NameForm.of(NameLanguage.inLatinLetters(name.language()), name.givenLatin(), name.surnameLatin())
				: NameForm.EMPTY;
		return new GedcomxDocument.Name(type, name.preferred(), withoutEmpty(Stream.of(main, latin)), attribution);
	}

	private GedcomxDocument.Name withLatinForm(String token, GedcomxDocument.Name name) {
		if (name.latinForm().isPresent() || !LatinForms.isPossible(name.language())) {
			return name;
		}
		NameForm latin = this.latinForms.of(token, name.mainForm()).orElse(NameForm.EMPTY);
		return name.withForms(withoutEmpty(Stream.of(name.mainForm(), latin)));
	}

	private List<NameForm> changedForms(String token, GedcomxDocument.Name old, Name change) {
		NameForm main = old.mainForm().changed(change.language(), change.given(), change.surname());
		boolean sameText = main.saysSameAs(old.mainForm());
		if (!sameText) {
			requireName(main.part("Given"), main.part("Surname"));
		}
		// The language may be what is being corrected
		NameForm oldLatin = old.latinForm(main.lang()).or(old::latinForm).orElse(NameForm.EMPTY);
		NameForm latin = changedLatinForm(token, oldLatin, main, sameText, change);
		Stream<NameForm> others = old.otherForms().stream().map((form) -> (form == oldLatin) ? latin : form);
		return withoutEmpty(Stream.of(Stream.of(main), others, Stream.of(latin).filter((form) -> oldLatin == NameForm.EMPTY))
			.flatMap(Function.identity()));
	}

	private NameForm changedLatinForm(String token, NameForm old, NameForm main, boolean sameText, Name change) {
		if (NameLanguage.usesLatinLetters(main.lang())) {
			return old;
		}
		String language = NameLanguage.inLatinLetters(main.lang());
		if (hasLatinForm(change)) {
			return old.changed(language, change.givenLatin(), change.surnameLatin());
		}
		Optional<NameForm> made = (!sameText && LatinForms.isPossible(main.lang())) ? this.latinForms.of(token, main)
				: Optional.empty();
		if (made.isEmpty()) {
			return old.changed(language, null, null);
		}
		if (old == NameForm.EMPTY) {
			return made.get();
		}
		// Whoever wrote the rest in Latin letters may have had a reason for the spelling
		return old.changed(language, (change.given() != null) ? textOf(made.get().part("Given")) : null,
				(change.surname() != null) ? textOf(made.get().part("Surname")) : null);
	}

	private static String textOf(String part) {
		return (part != null) ? part : "";
	}

	private static boolean hasLatinForm(Name name) {
		return name.givenLatin() != null || name.surnameLatin() != null;
	}

	private static List<NameForm> withoutEmpty(Stream<NameForm> forms) {
		return forms.filter((form) -> StringUtils.hasText(form.fullText())).toList();
	}

	/**
	 * What became of the forms in other languages or letters after the text has changed.
	 */
	private static String aboutForms(GedcomxDocument.Name old, GedcomxDocument.Name saved) {
		if (saved.mainForm().saysSameAs(old.mainForm())) {
			return "";
		}
		StringBuilder about = new StringBuilder();
		Predicate<NameForm> isOld = (form) -> old.otherForms().stream().anyMatch(form::saysSameAs);
		saved.latinForm()
			.filter(isOld.negate())
			.ifPresent((latin) -> about.append(". In Latin letters: ").append(latin.described()));
		if (saved.latinForm().isEmpty() && LatinForms.isPossible(saved.language())) {
			about.append(". It has no Latin form, the site could not make one. If it needs one, give givenLatin and "
					+ "surnameLatin");
		}
		String unchanged = described(saved.otherForms().stream().filter(isOld));
		if (!unchanged.isEmpty()) {
			about.append(". These forms are as before: ")
				.append(unchanged)
				.append(". If the Latin one no longer agrees, give givenLatin and surnameLatin");
		}
		return about.toString();
	}

	/**
	 * The edit itself has gone through by now, so failing to check it is not an error.
	 */
	private String aboutLostForms(String token, String personId, GedcomxDocument.Name sent) {
		try {
			List<NameForm> kept = byId(readPerson(token, personId, "what was changed").names(), sent.id())
				.map(GedcomxDocument.Name::nameForms)
				.orElse(List.of());
			String lost = described(sent.nameForms()
				.stream()
				.filter((form) -> kept.stream()
					.noneMatch((found) -> found.saysSameAs(form) && NameLanguage.same(found.lang(), form.lang()))));
			return lost.isEmpty() ? "" : ". But FamilySearch did not keep this as sent, look at the name again: " + lost;
		}
		catch (FamilySearchException ex) {
			return "";
		}
	}

	private static String described(Stream<NameForm> forms) {
		return forms.map(NameForm::described).collect(Collectors.joining(", "));
	}

	private static void requireLatinFormToMakeSense(String language, String givenLatin, String surnameLatin) {
		if ((StringUtils.hasText(givenLatin) || StringUtils.hasText(surnameLatin))
				&& NameLanguage.usesLatinLetters(language)) {
			throw new IllegalArgumentException("A name in the language " + language + " is in Latin letters already. "
					+ "givenLatin and surnameLatin are for names in other letters.");
		}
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
				reference(childId), null, attribution);
		Written written = this.http.write("linking parents of " + childId,
				() -> this.api.createRelationship(bearer(token), GedcomxDocument.of(body)));
		return new Result("Parents linked", written.id(), null);
	}

	public Result linkSpouses(String token, String person1Id, String person2Id, Fact marriage, String reason) {
		Attribution attribution = attribution(reason);
		requireKnownPlace(token, marriage);
		List<GedcomxDocument.Fact> facts = (marriage != null)
				? List.of(GedcomxDocument.Fact.of(GEDCOMX + "Marriage", marriage, null)) : List.of();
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

	private static GedcomxDocument.Fact requireContent(GedcomxDocument.Fact fact) {
		if (fact.saysNothing()) {
			throw new IllegalArgumentException("A fact needs a date, a place or a value.");
		}
		return fact;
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
