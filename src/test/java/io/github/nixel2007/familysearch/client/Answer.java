package io.github.nixel2007.familysearch.client;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import tools.jackson.databind.json.JsonMapper;

/**
 * What an agent gets: the views as JSON.
 */
final class Answer {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private Answer() {
	}

	static DocumentContext of(Object view) {
		return JsonPath.parse(MAPPER.writeValueAsString(view));
	}

}
