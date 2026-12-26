package io.github.nixel2007.familysearch.tools;

import io.github.nixel2007.familysearch.client.FamilySearchClient;
import io.github.nixel2007.familysearch.client.SearchView;
import io.github.nixel2007.familysearch.session.FamilySearchSession;

import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

@Component
class SearchTools {

	private static final String RELATIVE = "«Имя Фамилия»; одно слово считается именем";

	private static final String LIMIT = "Сколько результатов вернуть, от 1 до 50 (по умолчанию 10)";

	private final FamilySearchClient client;

	private final FamilySearchSession session;

	SearchTools(FamilySearchClient client, FamilySearchSession session) {
		this.client = client;
		this.session = session;
	}

	@McpTool(name = "search_tree", title = "Поиск людей в дереве",
			description = "Ищет людей в общем дереве FamilySearch. Нужно хотя бы одно условие. Совпадение имени и "
					+ "года ещё не доказывает, что это тот же человек.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	SearchView.People searchTree(@McpToolParam(description = "Имя, можно с отчеством", required = false) String givenName,
			@McpToolParam(description = "Фамилия", required = false) String surname,
			@McpToolParam(description = "Male или Female", required = false) String sex,
			@McpToolParam(description = "Год рождения", required = false) Integer birthYear,
			@McpToolParam(description = "Место рождения", required = false) String birthPlace,
			@McpToolParam(description = "Год смерти", required = false) Integer deathYear,
			@McpToolParam(description = "Место смерти", required = false) String deathPlace,
			@McpToolParam(description = "Отец, " + RELATIVE, required = false) String father,
			@McpToolParam(description = "Мать, " + RELATIVE, required = false) String mother,
			@McpToolParam(description = "Супруг, " + RELATIVE, required = false) String spouse,
			@McpToolParam(description = LIMIT, required = false) Integer limit) {
		return this.client.searchTree(this.session.token(), new SearchView.Query(givenName, surname, sex, birthYear,
				birthPlace, deathYear, deathPlace, father, mother, spouse, null, limit));
	}

	@McpTool(name = "search_records", title = "Поиск исторических записей",
			description = "Ищет проиндексированные записи: метрики, переписи, ревизские сказки. Годы ищутся с запасом "
					+ "в 2 года. Индекс делали люди и программы, поэтому находку надо сверять со сканом "
					+ "(ссылка есть в get_record).",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	SearchView.Records searchRecords(
			@McpToolParam(description = "Имя, можно с отчеством", required = false) String givenName,
			@McpToolParam(description = "Фамилия", required = false) String surname,
			@McpToolParam(description = "Male или Female", required = false) String sex,
			@McpToolParam(description = "Год рождения", required = false) Integer birthYear,
			@McpToolParam(description = "Место рождения", required = false) String birthPlace,
			@McpToolParam(description = "Год смерти", required = false) Integer deathYear,
			@McpToolParam(description = "Место смерти", required = false) String deathPlace,
			@McpToolParam(description = "Отец, " + RELATIVE, required = false) String father,
			@McpToolParam(description = "Мать, " + RELATIVE, required = false) String mother,
			@McpToolParam(description = "Супруг, " + RELATIVE, required = false) String spouse,
			@McpToolParam(description = "Номер коллекции, чтобы искать только в ней", required = false) String collectionId,
			@McpToolParam(description = LIMIT, required = false) Integer limit) {
		return this.client.searchRecords(this.session.token(), new SearchView.Query(givenName, surname, sex, birthYear,
				birthPlace, deathYear, deathPlace, father, mother, spouse, collectionId, limit));
	}

	@McpTool(name = "get_record", title = "Историческая запись",
			description = "Читает запись целиком: коллекция, цитата, дата, место, все названные люди с фактами и "
					+ "ссылка на скан, если он есть.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	SearchView.RecordView getRecord(@McpToolParam(
			description = "Id записи из search_records или из ссылки ark:/61903/1:1:<id>",
			required = true) String recordId) {
		return this.client.record(this.session.token(), recordId);
	}

	@McpTool(name = "search_places", title = "Поиск мест",
			description = "Ищет места в справочнике FamilySearch: полное название, тип, координаты и id.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	SearchView.Places searchPlaces(@McpToolParam(description = "Название места", required = true) String name,
			@McpToolParam(description = LIMIT, required = false) Integer limit) {
		return this.client.searchPlaces(this.session.token(), name, limit);
	}

}
