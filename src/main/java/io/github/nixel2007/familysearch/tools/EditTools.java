package io.github.nixel2007.familysearch.tools;

import java.util.List;

import io.github.nixel2007.familysearch.client.CreationView;
import io.github.nixel2007.familysearch.client.EditView;
import io.github.nixel2007.familysearch.client.EditView.Result;
import io.github.nixel2007.familysearch.client.FamilySearchEditor;
import io.github.nixel2007.familysearch.session.FamilySearchSession;

import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

@Component
class EditTools {

	private static final String SHARED = " The tree is shared worldwide, so others will see this edit.";

	private static final String KEEP = " When changing, omitted fields stay as they were and an empty string clears a field.";

	private static final String LANGUAGE = "Language the name is written in, e.g. ru, uk, en, or ru-Latn for a Russian "
			+ "name in Latin letters; und if it is unknown. FamilySearch reports a data problem when the letters do not fit it";

	private static final String LATIN = "The same in Latin letters, only for a name written in other letters. For ru, "
			+ "uk and mn leave it out: FamilySearch itself makes it. Give it for other languages, or if the source "
			+ "or the family spells it its own way";

	private static final String PERSON_ID = "Person id, e.g. KWCB-XXX";

	private static final String REASON = "Why the edit is made, citing the source. Shown in the change history";

	private static final String DATE = "Date as written in the source, in its own language";

	private static final String FORMAL = "The same date in GEDCOM X format: +1910-02-06, +1910, A+1910 (about)";

	private static final String PLACE = "Place as written in the source";

	private static final String PLACE_ID = "Id of the same place from search_places. Without it FamilySearch does not "
			+ "know which place the text means";

	private static final String TAGS = "Name (the birth name), Gender, Birth, Christening, Death, Burial, Cremation, "
			+ "Stillbirth or BarMitzvah. For any other fact or name give its id from get_person";

	private final FamilySearchEditor editor;

	private final FamilySearchSession session;

	EditTools(FamilySearchEditor editor, FamilySearchSession session) {
		this.editor = editor;
		this.session = session;
	}

	@McpTool(generateOutputSchema = true, name ="create_person", title = "Create person",
			description = "Creates a person in the tree. If FamilySearch already knows someone like this, nobody "
					+ "is created and possibleDuplicates lists them: check each, then use the existing person or call "
					+ "again with differentPerson. Look them up with search_tree first too. "
					+ "Living people are visible only to whoever created them." + SHARED,
			annotations = @McpTool.McpAnnotations(destructiveHint = false))
	CreationView createPerson(@McpToolParam(description = LANGUAGE, required = true) String nameLanguage,
			@McpToolParam(description = "Given name, with patronymic if any", required = false) String given,
			@McpToolParam(description = "Birth surname", required = false) String surname,
			@McpToolParam(description = "Given name. " + LATIN, required = false) String givenLatin,
			@McpToolParam(description = "Surname. " + LATIN, required = false) String surnameLatin,
			@McpToolParam(description = "Male, Female or Unknown", required = true) String sex,
			@McpToolParam(description = "Whether the person is living", required = true) boolean living,
			@McpToolParam(description = "Birth. " + DATE, required = false) String birthDate,
			@McpToolParam(description = "Birth. " + FORMAL, required = false) String birthDateFormal,
			@McpToolParam(description = "Birth. " + PLACE, required = false) String birthPlace,
			@McpToolParam(description = "Birth. " + PLACE_ID, required = false) String birthPlaceId,
			@McpToolParam(description = "Death. " + DATE, required = false) String deathDate,
			@McpToolParam(description = "Death. " + FORMAL, required = false) String deathDateFormal,
			@McpToolParam(description = "Death. " + PLACE, required = false) String deathPlace,
			@McpToolParam(description = "Death. " + PLACE_ID, required = false) String deathPlaceId,
			@McpToolParam(description = "Set to true only after checking that none of possibleDuplicates is this "
					+ "person. Default false", required = false) Boolean differentPerson,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.createPerson(this.session.token(),
				new EditView.NewPerson(nameLanguage, given, surname, givenLatin, surnameLatin, sex, living,
						event(birthDate, birthDateFormal, birthPlace, birthPlaceId),
						event(deathDate, deathDateFormal, deathPlace, deathPlaceId)),
				Boolean.TRUE.equals(differentPerson), reason);
	}

	@McpTool(generateOutputSchema = true, name ="delete_person", title = "Delete person",
			description = "Deletes a person from the tree. Only for profiles created by mistake: FamilySearch asks to "
					+ "merge duplicates rather than delete them." + SHARED)
	Result deletePerson(@McpToolParam(description = PERSON_ID, required = true) String personId,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.deletePerson(this.session.token(), personId, reason);
	}

	@McpTool(generateOutputSchema = true, name ="save_fact", title = "Add or change fact",
			description = "Adds a fact to a person, or changes an existing one when factId is given. The biography is "
					+ "the LifeSketch type, with its text in value." + KEEP + SHARED)
	Result saveFact(@McpToolParam(description = PERSON_ID, required = true) String personId,
			@McpToolParam(description = "Fact id from get_person, to change that fact", required = false) String factId,
			@McpToolParam(description = "Birth, Death, Burial, Christening, Residence, Occupation, MilitaryService, "
					+ "Religion, Education, LifeSketch, other GEDCOM X types, or a custom name in any language. "
					+ "Required for a new fact", required = false) String type,
			@McpToolParam(description = DATE, required = false) String date,
			@McpToolParam(description = FORMAL, required = false) String dateFormal,
			@McpToolParam(description = PLACE, required = false) String place,
			@McpToolParam(description = PLACE_ID + ". Changing place alone removes the old link",
					required = false) String placeId,
			@McpToolParam(description = "Value: occupation, rank, address, biography text",
					required = false) String value,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.saveFact(this.session.token(), personId, factId,
				new EditView.Fact(type, date, dateFormal, place, placeId, value), reason);
	}

	@McpTool(generateOutputSchema = true, name ="save_name", title = "Add or change name",
			description = "Adds a name to a person, or changes an existing one when nameId is given." + KEEP
					+ " A title, a suffix and forms in other languages always stay. When a ru, uk or mn name changes, "
					+ "its Latin form changes with it." + SHARED)
	Result saveName(@McpToolParam(description = PERSON_ID, required = true) String personId,
			@McpToolParam(description = "Name id from get_person, to change that name", required = false) String nameId,
			@McpToolParam(description = "BirthName, MarriedName, AlsoKnownAs or Nickname", required = false) String type,
			@McpToolParam(description = LANGUAGE, required = true) String language,
			@McpToolParam(description = "Given name, with patronymic if any", required = false) String given,
			@McpToolParam(description = "Surname", required = false) String surname,
			@McpToolParam(description = "Given name. " + LATIN, required = false) String givenLatin,
			@McpToolParam(description = "Surname. " + LATIN, required = false) String surnameLatin,
			@McpToolParam(description = "Whether this is the preferred name", required = false) Boolean preferred,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.saveName(this.session.token(), personId, nameId,
				new EditView.Name(type, language, given, surname, givenLatin, surnameLatin, preferred), reason);
	}

	@McpTool(generateOutputSchema = true, name ="set_sex", title = "Set sex", description = "Changes a person's sex." + SHARED)
	Result setSex(@McpToolParam(description = PERSON_ID, required = true) String personId,
			@McpToolParam(description = "Male, Female or Unknown", required = true) String sex,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.setSex(this.session.token(), personId, sex, reason);
	}

	@McpTool(generateOutputSchema = true, name ="delete_fact_or_name", title = "Delete fact or name",
			description = "Deletes a fact or a name of a person and returns what was deleted." + SHARED)
	Result deleteFactOrName(@McpToolParam(description = PERSON_ID, required = true) String personId,
			@McpToolParam(description = "Fact or name id from get_person", required = true) String id,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.deleteConclusion(this.session.token(), personId, id, reason);
	}

	@McpTool(generateOutputSchema = true, name ="link_parents", title = "Link parents",
			description = "Links a child to one or two parents. Check get_relatives first: if the child is already "
					+ "linked to one of them, this creates a second relationship." + SHARED,
			annotations = @McpTool.McpAnnotations(destructiveHint = false))
	Result linkParents(@McpToolParam(description = "Child id", required = true) String childId,
			@McpToolParam(description = "Father id", required = false) String parent1Id,
			@McpToolParam(description = "BiologicalParent, AdoptiveParent, StepParent, FosterParent or "
					+ "GuardianParent", required = false) String parent1Type,
			@McpToolParam(description = "Mother id", required = false) String parent2Id,
			@McpToolParam(description = "Relationship to the mother, same values as for the father",
					required = false) String parent2Type,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.linkParents(this.session.token(), childId, parent1Id, parent1Type, parent2Id, parent2Type,
				reason);
	}

	@McpTool(generateOutputSchema = true, name ="link_spouses", title = "Link spouses",
			description = "Links two people as a couple, optionally with the marriage date and place." + SHARED,
			annotations = @McpTool.McpAnnotations(destructiveHint = false))
	Result linkSpouses(@McpToolParam(description = "First spouse id", required = true) String person1Id,
			@McpToolParam(description = "Second spouse id", required = true) String person2Id,
			@McpToolParam(description = "Marriage. " + DATE, required = false) String marriageDate,
			@McpToolParam(description = "Marriage. " + FORMAL, required = false) String marriageDateFormal,
			@McpToolParam(description = "Marriage. " + PLACE, required = false) String marriagePlace,
			@McpToolParam(description = "Marriage. " + PLACE_ID, required = false) String marriagePlaceId,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.linkSpouses(this.session.token(), person1Id, person2Id,
				event(marriageDate, marriageDateFormal, marriagePlace, marriagePlaceId), reason);
	}

	@McpTool(generateOutputSchema = true, name ="save_couple_fact", title = "Add or change couple fact",
			description = "Adds or changes a marriage, divorce or another fact of a couple." + KEEP + SHARED)
	Result saveCoupleFact(
			@McpToolParam(description = "Couple relationship id from get_relatives",
					required = true) String relationshipId,
			@McpToolParam(description = "Fact id, to change that fact", required = false) String factId,
			@McpToolParam(description = "Marriage, Divorce, Annulment, CommonLawMarriage. Required for a new fact",
					required = false) String type,
			@McpToolParam(description = DATE, required = false) String date,
			@McpToolParam(description = FORMAL, required = false) String dateFormal,
			@McpToolParam(description = PLACE, required = false) String place,
			@McpToolParam(description = PLACE_ID + ". Changing place alone removes the old link",
					required = false) String placeId,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.saveCoupleFact(this.session.token(), relationshipId, factId,
				new EditView.Fact(type, date, dateFormal, place, placeId, null), reason);
	}

	@McpTool(generateOutputSchema = true, name ="delete_relationship", title = "Delete relationship",
			description = "Deletes a couple or a child-and-parents relationship. The people themselves stay." + SHARED)
	Result deleteRelationship(
			@McpToolParam(description = "couple for spouses, parents for a child and parents",
					required = true) String kind,
			@McpToolParam(description = "Relationship id from get_relatives", required = true) String relationshipId,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.deleteRelationship(this.session.token(), kind, relationshipId, reason);
	}

	@McpTool(generateOutputSchema = true, name ="add_source", title = "Add source",
			description = "Creates a source and attaches it to a person. Adds nothing if the person already has a "
					+ "source with this title and url." + SHARED,
			annotations = @McpTool.McpAnnotations(destructiveHint = false))
	Result addSource(@McpToolParam(description = PERSON_ID, required = true) String personId,
			@McpToolParam(description = "Source title", required = true) String title,
			@McpToolParam(description = "Link to the scan or page", required = false) String url,
			@McpToolParam(description = "Archive reference or bibliographic citation",
					required = false) String citation,
			@McpToolParam(description = "What the source says", required = false) String note,
			@McpToolParam(description = "What about the person the source supports. " + TAGS,
					required = false) List<String> tags,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.addSource(this.session.token(), personId, new EditView.Source(title, url, citation, note),
				tags, reason);
	}

	@McpTool(generateOutputSchema = true, name ="tag_source", title = "Tag source",
			description = "Sets what about a person an attached source supports. Replaces all its tags, so give the "
					+ "old ones too if they still hold; an empty list removes them." + SHARED)
	Result tagSource(@McpToolParam(description = PERSON_ID, required = true) String personId,
			@McpToolParam(description = "referenceId from get_sources", required = true) String referenceId,
			@McpToolParam(description = TAGS, required = true) List<String> tags,
			@McpToolParam(description = "Why the source belongs to this person. Replaces the reason given when it was "
					+ "attached", required = true) String reason) {
		return this.editor.tagSource(this.session.token(), personId, referenceId, tags, reason);
	}

	@McpTool(generateOutputSchema = true, name ="save_source", title = "Change source",
			description = "Changes the title, link, citation or note of a source." + KEEP + SHARED)
	Result saveSource(
			@McpToolParam(description = "Source descriptionId from get_sources", required = true) String descriptionId,
			@McpToolParam(description = "Source title", required = false) String title,
			@McpToolParam(description = "Link to the scan or page", required = false) String url,
			@McpToolParam(description = "Archive reference or bibliographic citation",
					required = false) String citation,
			@McpToolParam(description = "What the source says", required = false) String note,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.saveSource(this.session.token(), descriptionId,
				new EditView.Source(title, url, citation, note), reason);
	}

	@McpTool(generateOutputSchema = true, name ="detach_source", title = "Detach source",
			description = "Detaches a source from a person. The source itself is not deleted." + SHARED)
	Result detachSource(@McpToolParam(description = PERSON_ID, required = true) String personId,
			@McpToolParam(description = "referenceId from get_sources", required = true) String referenceId,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.detachSource(this.session.token(), personId, referenceId, reason);
	}

	@McpTool(generateOutputSchema = true, name ="delete_source", title = "Delete source",
			description = "Deletes a source for good and returns what it said. Only for a source created by mistake; "
					+ "detach it from every person first. To take a source off one person, use detach_source." + SHARED)
	Result deleteSource(
			@McpToolParam(description = "Source descriptionId from get_sources", required = true) String descriptionId,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.deleteSource(this.session.token(), descriptionId, reason);
	}

	@McpTool(generateOutputSchema = true, name ="save_note", title = "Add or change note",
			description = "Adds a note to a person, or replaces an existing one when noteId is given." + SHARED)
	Result saveNote(@McpToolParam(description = PERSON_ID, required = true) String personId,
			@McpToolParam(description = "Note id from get_notes, to change that note", required = false) String noteId,
			@McpToolParam(description = "Subject", required = true) String subject,
			@McpToolParam(description = "Text", required = true) String text,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.saveNote(this.session.token(), personId, noteId, subject, text, reason);
	}

	@McpTool(generateOutputSchema = true, name ="delete_note", title = "Delete note", description = "Deletes a note about a person." + SHARED)
	Result deleteNote(@McpToolParam(description = PERSON_ID, required = true) String personId,
			@McpToolParam(description = "Note id from get_notes", required = true) String noteId,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.deleteNote(this.session.token(), personId, noteId, reason);
	}

	private static EditView.Fact event(String date, String formal, String place, String placeId) {
		return (date != null || formal != null || place != null || placeId != null)
				? new EditView.Fact(null, date, formal, place, placeId, null) : null;
	}

}
