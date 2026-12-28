package io.github.nixel2007.familysearch.client;

import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;
import org.springframework.web.service.annotation.PutExchange;

/**
 * The website's own services. They are not documented and are used only for what the API
 * cannot do.
 */
@HttpExchange(url = "https://www.familysearch.org/service", accept = MediaType.APPLICATION_JSON_VALUE)
interface FamilySearchSite {

	record Undo(String reason) {
	}

	record NameFields(String title, String firstName, String lastName, String suffix) {
	}

	record TransliterationRequest(NameFields original, String requestedTransliteration) {
	}

	record Transliteration(Data data) {

		static final Transliteration NONE = new Transliteration(null);

		record Data(NameFields generated) {
		}

	}

	/**
	 * What the site's own form calls to fill in a name in Latin letters.
	 */
	@PostExchange(url = "/tree/tree-data/authorities/transliteration", contentType = MediaType.APPLICATION_JSON_VALUE)
	Transliteration transliterate(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@RequestBody TransliterationRequest body);

	@GetExchange("/search/hr/v2/personas")
	GedcomxFeed searchRecords(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@RequestParam Map<String, Object> conditions);

	@PutExchange(url = "/tree/tree-data/merge/person/{duplicateId}/changes/{mergeId}/undomerge",
			contentType = MediaType.APPLICATION_JSON_VALUE)
	ResponseEntity<Void> undoMerge(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@PathVariable String duplicateId, @PathVariable String mergeId, @RequestBody Undo body);

}
