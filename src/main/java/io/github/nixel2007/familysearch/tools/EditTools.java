package io.github.nixel2007.familysearch.tools;

import io.github.nixel2007.familysearch.client.EditView;
import io.github.nixel2007.familysearch.client.EditView.Result;
import io.github.nixel2007.familysearch.client.FamilySearchEditor;
import io.github.nixel2007.familysearch.session.FamilySearchSession;

import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

@Component
class EditTools {

	private static final String SHARED = " Дерево общее для всего мира, правку увидят другие.";

	private static final String KEEP = " При изменении не указанные поля остаются как были, пустая строка очищает поле.";

	private static final String PERSON_ID = "Id человека, например KWCB-XXX";

	private static final String REASON = "Почему вносится правка, со ссылкой на источник. Попадает в историю изменений";

	private static final String DATE = "Дата как в источнике, например «6 февраля 1910»";

	private static final String FORMAL = "Та же дата в формате GEDCOM X: +1910-02-06, +1910, A+1910 (около)";

	private static final String PLACE = "Место как в источнике; полное название можно взять из search_places";

	private final FamilySearchEditor editor;

	private final FamilySearchSession session;

	EditTools(FamilySearchEditor editor, FamilySearchSession session) {
		this.editor = editor;
		this.session = session;
	}

	@McpTool(name = "create_person", title = "Создать человека",
			description = "Создаёт человека в дереве. Сначала поищите его через search_tree, чтобы не завести "
					+ "дубль. Живых людей видит только тот, кто их создал." + SHARED,
			annotations = @McpTool.McpAnnotations(destructiveHint = false))
	Result createPerson(@McpToolParam(description = "Имя и отчество", required = false) String given,
			@McpToolParam(description = "Фамилия при рождении", required = false) String surname,
			@McpToolParam(description = "Male, Female или Unknown", required = true) String sex,
			@McpToolParam(description = "Жив ли человек", required = true) boolean living,
			@McpToolParam(description = "Рождение. " + DATE, required = false) String birthDate,
			@McpToolParam(description = "Рождение. " + FORMAL, required = false) String birthDateFormal,
			@McpToolParam(description = "Рождение. " + PLACE, required = false) String birthPlace,
			@McpToolParam(description = "Смерть. " + DATE, required = false) String deathDate,
			@McpToolParam(description = "Смерть. " + FORMAL, required = false) String deathDateFormal,
			@McpToolParam(description = "Смерть. " + PLACE, required = false) String deathPlace,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.createPerson(this.session.token(),
				new EditView.NewPerson(given, surname, sex, living, event(birthDate, birthDateFormal, birthPlace),
						event(deathDate, deathDateFormal, deathPlace)),
				reason);
	}

	@McpTool(name = "delete_person", title = "Удалить человека",
			description = "Удаляет человека из дерева. Только для карточек, созданных по ошибке: чужих дублей "
					+ "FamilySearch просит объединять, а не удалять." + SHARED)
	Result deletePerson(@McpToolParam(description = PERSON_ID, required = true) String personId,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.deletePerson(this.session.token(), personId, reason);
	}

	@McpTool(name = "save_fact", title = "Добавить или изменить факт",
			description = "Добавляет факт человеку, а если указан factId — меняет существующий. Биография — тип "
					+ "LifeSketch, её текст идёт в value." + KEEP + SHARED)
	Result saveFact(@McpToolParam(description = PERSON_ID, required = true) String personId,
			@McpToolParam(description = "Id факта из get_person, если его нужно изменить", required = false) String factId,
			@McpToolParam(description = "Birth, Death, Burial, Christening, Residence, Occupation, MilitaryService, "
					+ "Religion, Education, LifeSketch и другие типы GEDCOM X или своё название, например «Сословие». "
					+ "Для нового факта обязателен", required = false) String type,
			@McpToolParam(description = DATE, required = false) String date,
			@McpToolParam(description = FORMAL, required = false) String dateFormal,
			@McpToolParam(description = PLACE, required = false) String place,
			@McpToolParam(description = "Значение: профессия, звание, адрес, текст биографии",
					required = false) String value,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.saveFact(this.session.token(), personId, factId,
				new EditView.Fact(type, date, dateFormal, place, value), reason);
	}

	@McpTool(name = "save_name", title = "Добавить или изменить имя",
			description = "Добавляет имя человеку, а если указан nameId — меняет существующее." + KEEP + SHARED)
	Result saveName(@McpToolParam(description = PERSON_ID, required = true) String personId,
			@McpToolParam(description = "Id имени из get_person, если его нужно изменить", required = false) String nameId,
			@McpToolParam(description = "BirthName, MarriedName, AlsoKnownAs или Nickname", required = false) String type,
			@McpToolParam(description = "Имя и отчество", required = false) String given,
			@McpToolParam(description = "Фамилия", required = false) String surname,
			@McpToolParam(description = "Основное ли это имя", required = false) Boolean preferred,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.saveName(this.session.token(), personId, nameId,
				new EditView.Name(type, given, surname, preferred), reason);
	}

	@McpTool(name = "set_sex", title = "Изменить пол", description = "Меняет пол человека." + SHARED)
	Result setSex(@McpToolParam(description = PERSON_ID, required = true) String personId,
			@McpToolParam(description = "Male, Female или Unknown", required = true) String sex,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.setSex(this.session.token(), personId, sex, reason);
	}

	@McpTool(name = "delete_fact_or_name", title = "Удалить факт или имя",
			description = "Удаляет факт или имя человека и возвращает, что было удалено." + SHARED)
	Result deleteFactOrName(@McpToolParam(description = PERSON_ID, required = true) String personId,
			@McpToolParam(description = "Id факта или имени из get_person", required = true) String id,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.deleteConclusion(this.session.token(), personId, id, reason);
	}

	@McpTool(name = "link_parents", title = "Привязать родителей",
			description = "Связывает ребёнка с одним или двумя родителями. Если связь с одним родителем уже есть, "
					+ "сначала посмотрите get_relatives, чтобы не создать вторую." + SHARED,
			annotations = @McpTool.McpAnnotations(destructiveHint = false))
	Result linkParents(@McpToolParam(description = "Id ребёнка", required = true) String childId,
			@McpToolParam(description = "Id отца", required = false) String parent1Id,
			@McpToolParam(description = "BiologicalParent, AdoptiveParent, StepParent, FosterParent или "
					+ "GuardianParent", required = false) String parent1Type,
			@McpToolParam(description = "Id матери", required = false) String parent2Id,
			@McpToolParam(description = "Вид родства с матерью, как у отца", required = false) String parent2Type,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.linkParents(this.session.token(), childId, parent1Id, parent1Type, parent2Id, parent2Type,
				reason);
	}

	@McpTool(name = "link_spouses", title = "Связать супругов",
			description = "Связывает двух людей как супругов, при желании сразу с датой и местом брака." + SHARED,
			annotations = @McpTool.McpAnnotations(destructiveHint = false))
	Result linkSpouses(@McpToolParam(description = "Id первого супруга", required = true) String person1Id,
			@McpToolParam(description = "Id второго супруга", required = true) String person2Id,
			@McpToolParam(description = "Брак. " + DATE, required = false) String marriageDate,
			@McpToolParam(description = "Брак. " + FORMAL, required = false) String marriageDateFormal,
			@McpToolParam(description = "Брак. " + PLACE, required = false) String marriagePlace,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.linkSpouses(this.session.token(), person1Id, person2Id,
				event(marriageDate, marriageDateFormal, marriagePlace), reason);
	}

	@McpTool(name = "save_couple_fact", title = "Добавить или изменить факт пары",
			description = "Добавляет или меняет брак, развод и другие факты пары." + KEEP + SHARED)
	Result saveCoupleFact(
			@McpToolParam(description = "Id связи супругов из get_relatives", required = true) String relationshipId,
			@McpToolParam(description = "Id факта, если его нужно изменить", required = false) String factId,
			@McpToolParam(description = "Marriage, Divorce, Annulment, CommonLawMarriage. Для нового факта обязателен",
					required = false) String type,
			@McpToolParam(description = DATE, required = false) String date,
			@McpToolParam(description = FORMAL, required = false) String dateFormal,
			@McpToolParam(description = PLACE, required = false) String place,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.saveCoupleFact(this.session.token(), relationshipId, factId,
				new EditView.Fact(type, date, dateFormal, place, null), reason);
	}

	@McpTool(name = "delete_relationship", title = "Удалить связь",
			description = "Удаляет связь супругов или ребёнка с родителями. Сами люди остаются." + SHARED)
	Result deleteRelationship(
			@McpToolParam(description = "couple — супруги, parents — ребёнок и родители", required = true) String kind,
			@McpToolParam(description = "Id связи из get_relatives", required = true) String relationshipId,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.deleteRelationship(this.session.token(), kind, relationshipId, reason);
	}

	@McpTool(name = "add_source", title = "Добавить источник",
			description = "Создаёт источник и прикрепляет его к человеку." + SHARED,
			annotations = @McpTool.McpAnnotations(destructiveHint = false))
	Result addSource(@McpToolParam(description = PERSON_ID, required = true) String personId,
			@McpToolParam(description = "Название источника", required = true) String title,
			@McpToolParam(description = "Ссылка на скан или страницу", required = false) String url,
			@McpToolParam(description = "Архивный шифр или библиографическая ссылка", required = false) String citation,
			@McpToolParam(description = "Что сказано в источнике", required = false) String note,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.addSource(this.session.token(), personId, new EditView.Source(title, url, citation, note),
				reason);
	}

	@McpTool(name = "save_source", title = "Изменить источник",
			description = "Меняет название, ссылку, цитату или примечание источника." + KEEP + SHARED)
	Result saveSource(
			@McpToolParam(description = "descriptionId источника из get_sources", required = true) String descriptionId,
			@McpToolParam(description = "Название источника", required = false) String title,
			@McpToolParam(description = "Ссылка на скан или страницу", required = false) String url,
			@McpToolParam(description = "Архивный шифр или библиографическая ссылка", required = false) String citation,
			@McpToolParam(description = "Что сказано в источнике", required = false) String note,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.saveSource(this.session.token(), descriptionId,
				new EditView.Source(title, url, citation, note), reason);
	}

	@McpTool(name = "detach_source", title = "Открепить источник",
			description = "Открепляет источник от человека. Сам источник не удаляется." + SHARED)
	Result detachSource(@McpToolParam(description = PERSON_ID, required = true) String personId,
			@McpToolParam(description = "referenceId из get_sources", required = true) String referenceId,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.detachSource(this.session.token(), personId, referenceId, reason);
	}

	@McpTool(name = "save_note", title = "Добавить или изменить заметку",
			description = "Добавляет заметку к человеку, а если указан noteId — заменяет существующую." + SHARED)
	Result saveNote(@McpToolParam(description = PERSON_ID, required = true) String personId,
			@McpToolParam(description = "Id заметки из get_notes, если её нужно изменить", required = false) String noteId,
			@McpToolParam(description = "Заголовок", required = true) String subject,
			@McpToolParam(description = "Текст", required = true) String text,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.saveNote(this.session.token(), personId, noteId, subject, text, reason);
	}

	@McpTool(name = "delete_note", title = "Удалить заметку", description = "Удаляет заметку о человеке." + SHARED)
	Result deleteNote(@McpToolParam(description = PERSON_ID, required = true) String personId,
			@McpToolParam(description = "Id заметки из get_notes", required = true) String noteId,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.editor.deleteNote(this.session.token(), personId, noteId, reason);
	}

	private static EditView.Fact event(String date, String formal, String place) {
		return (date != null || formal != null || place != null) ? new EditView.Fact(null, date, formal, place, null)
				: null;
	}

}
