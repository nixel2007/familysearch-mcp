package io.github.nixel2007.familysearch.client;

import java.util.Map;

import tools.jackson.databind.JsonNode;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PutExchange;

/**
 * The website's own services. They are not documented and are used only for what the API
 * cannot do.
 */
@HttpExchange(url = "https://www.familysearch.org/service", accept = MediaType.APPLICATION_JSON_VALUE)
interface FamilySearchSite {

	record Undo(String reason) {
	}

	@GetExchange("/search/hr/v2/personas")
	JsonNode searchRecords(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@RequestParam Map<String, Object> conditions);

	@PutExchange(url = "/tree/tree-data/merge/person/{duplicateId}/changes/{mergeId}/undomerge",
			contentType = MediaType.APPLICATION_JSON_VALUE)
	ResponseEntity<Void> undoMerge(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@PathVariable String duplicateId, @PathVariable String mergeId, @RequestBody Undo body);

}
