package io.github.nixel2007.familysearch.config;

import io.modelcontextprotocol.server.McpServer.StatelessSyncSpecification;
import io.modelcontextprotocol.spec.McpSchema.Implementation;

import org.springframework.ai.mcp.customizer.McpServerCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Как сервер представляется клиенту: название, описание и подсказка модели.
 */
@Configuration(proxyBeanMethods = false)
class ServerInfoConfiguration {

	private static final String DESCRIPTION = "Генеалогия на FamilySearch: чтение и правка общего дерева, "
			+ "источники, заметки, поиск людей, мест и метрических записей.";

	private static final String INSTRUCTIONS = """
			Сервер работает с FamilySearch от имени владельца сессии.

			Поиск. search_tree ищет людей в общем дереве, search_records — проиндексированные записи (метрики, \
			переписи, ревизские сказки), search_places — места. Чем меньше условий, тем шире поиск; если ничего не \
			нашлось, уберите место или год и попробуйте другое написание имени. В метриках ребёнок обычно записан \
			без фамилии, поэтому ищите и по отцу.

			Чтение. get_person отдаёт имена и факты с id, get_relatives — семью с id связей, get_sources, get_notes и \
			get_memories — прикреплённое. get_record читает запись целиком и даёт ссылку на скан. Индекс бывает \
			ошибочным, вывод делайте по скану.

			Правка. Дерево общее, и правки видны другим. Перед созданием человека проверьте search_tree, перед \
			новой связью — get_relatives. Чтобы изменить факт, имя или заметку, передайте их id, иначе появится \
			второй экземпляр. В reason пишите, на каком источнике основана правка. Ответ на изменение и удаление \
			факта, имени или источника содержит before — прежнее содержимое, по нему правку можно вернуть.

			Если сессия истекла, владельцу нужно открыть FamilySearch в браузере или страницу /session сервера.
			""";

	@Bean
	McpServerCustomizer<StatelessSyncSpecification> serverInfo(@Value("${spring.ai.mcp.server.name}") String name,
			@Value("${spring.ai.mcp.server.version:1.0.0}") String version) {
		return (server) -> server
			.serverInfo(Implementation.builder(name, version)
				.title("FamilySearch")
				.description(DESCRIPTION)
				.websiteUrl("https://github.com/nixel2007/familysearch-mcp")
				.build())
			.instructions(INSTRUCTIONS);
	}

}
