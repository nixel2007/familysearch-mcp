package io.github.nixel2007.familysearch.client;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.DeleteExchange;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

/**
 * The documented FamilySearch API.
 */
@HttpExchange(url = "/platform", accept = FamilySearchApi.FS_JSON)
interface FamilySearchApi {

	String FS_JSON = "application/x-fs-v1+json";

	String ATOM_JSON = "application/x-gedcomx-atom+json";

	String GEDCOMX_JSON = "application/x-gedcomx-v1+json";

	/**
	 * Goes into the change history when the document itself has no place for a reason.
	 */
	String REASON = "X-Reason";

	@GetExchange("/users/current")
	Users currentUser(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer);

	// People

	@GetExchange("/tree/persons")
	GedcomxDocument persons(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer, @RequestParam String pids);

	@GetExchange("/tree/persons/{personId}")
	GedcomxDocument person(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer, @PathVariable String personId);

	@PostExchange(url = "/tree/persons", contentType = FS_JSON)
	ResponseEntity<Void> createPerson(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@RequestBody GedcomxDocument document);

	@PostExchange(url = "/tree/persons/{personId}", contentType = FS_JSON)
	ResponseEntity<Void> changePerson(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@PathVariable String personId, @RequestBody GedcomxDocument document);

	@DeleteExchange(url = "/tree/persons/{personId}", contentType = FS_JSON)
	ResponseEntity<Void> deletePerson(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@RequestHeader(REASON) String reason, @PathVariable String personId);

	@PostExchange(url = "/tree/persons/{personId}/restore", contentType = FS_JSON)
	ResponseEntity<Void> restorePerson(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@RequestHeader(REASON) String reason, @PathVariable String personId);

	@DeleteExchange(url = "/tree/persons/{personId}/conclusions/{conclusionId}", contentType = FS_JSON)
	ResponseEntity<Void> deleteConclusion(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@RequestHeader(REASON) String reason, @PathVariable String personId, @PathVariable String conclusionId);

	@GetExchange(url = "/tree/search", accept = ATOM_JSON)
	GedcomxFeed searchTree(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@RequestParam Map<String, Object> conditions);

	@PostExchange(url = "/tree/matches", contentType = GEDCOMX_JSON, accept = ATOM_JSON)
	GedcomxFeed matches(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer, @RequestParam int count,
			@RequestParam int confidence, @RequestBody MatchExample example);

	@GetExchange(url = "/tree/persons/{personId}/matches", accept = ATOM_JSON)
	GedcomxFeed matches(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer, @PathVariable String personId,
			@RequestParam String collection, @RequestParam int count,
			@RequestParam(required = false) List<String> status);

	// Relationships

	@GetExchange("/tree/persons/{personId}/families")
	GedcomxDocument families(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer, @PathVariable String personId);

	@GetExchange("/tree/couple-relationships/{relationshipId}")
	GedcomxDocument couple(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer, @PathVariable String relationshipId);

	@PostExchange(url = "/tree/relationships", contentType = FS_JSON)
	ResponseEntity<Void> createRelationship(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@RequestBody GedcomxDocument document);

	@PostExchange(url = "/tree/couple-relationships/{relationshipId}", contentType = FS_JSON)
	ResponseEntity<Void> changeCouple(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@PathVariable String relationshipId, @RequestBody GedcomxDocument document);

	@DeleteExchange(url = "/tree/couple-relationships/{relationshipId}", contentType = FS_JSON)
	ResponseEntity<Void> deleteCouple(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@RequestHeader(REASON) String reason, @PathVariable String relationshipId);

	@DeleteExchange(url = "/tree/child-and-parents-relationships/{relationshipId}", contentType = FS_JSON)
	ResponseEntity<Void> deleteChildAndParents(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@RequestHeader(REASON) String reason, @PathVariable String relationshipId);

	// Sources

	@GetExchange("/tree/persons/{personId}/sources")
	GedcomxDocument sources(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer, @PathVariable String personId);

	@DeleteExchange(url = "/tree/persons/{personId}/source-references/{referenceId}", contentType = FS_JSON)
	ResponseEntity<Void> detachSource(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@RequestHeader(REASON) String reason, @PathVariable String personId, @PathVariable String referenceId);

	@GetExchange("/sources/descriptions/{sourceId}")
	GedcomxDocument source(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer, @PathVariable String sourceId);

	@PostExchange(url = "/sources/descriptions", contentType = FS_JSON)
	ResponseEntity<Void> createSource(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@RequestBody GedcomxDocument document);

	@PostExchange(url = "/sources/descriptions/{sourceId}", contentType = FS_JSON)
	ResponseEntity<Void> changeSource(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@PathVariable String sourceId, @RequestBody GedcomxDocument document);

	@DeleteExchange(url = "/sources/descriptions/{sourceId}", contentType = FS_JSON)
	ResponseEntity<Void> deleteSource(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@RequestHeader(REASON) String reason, @PathVariable String sourceId);

	// Notes

	@GetExchange("/tree/persons/{personId}/notes")
	GedcomxDocument notes(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer, @PathVariable String personId);

	@PostExchange(url = "/tree/persons/{personId}/notes", contentType = FS_JSON)
	ResponseEntity<Void> createNote(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@PathVariable String personId, @RequestBody GedcomxDocument document);

	@PostExchange(url = "/tree/persons/{personId}/notes/{noteId}", contentType = FS_JSON)
	ResponseEntity<Void> changeNote(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@PathVariable String personId, @PathVariable String noteId, @RequestBody GedcomxDocument document);

	@DeleteExchange(url = "/tree/persons/{personId}/notes/{noteId}", contentType = FS_JSON)
	ResponseEntity<Void> deleteNote(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@RequestHeader(REASON) String reason, @PathVariable String personId, @PathVariable String noteId);

	// Memories

	@GetExchange("/tree/persons/{personId}/memories")
	GedcomxDocument memories(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer, @PathVariable String personId);

	@PostExchange("/tree/persons/{personId}/memories")
	ResponseEntity<Void> uploadMemory(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@PathVariable String personId, @RequestHeader(HttpHeaders.CONTENT_TYPE) String mediaType,
			@RequestHeader(HttpHeaders.CONTENT_DISPOSITION) String disposition,
			@RequestParam Map<String, Object> description, @RequestBody byte[] content);

	@GetExchange("/memories/memories/{memoryId}")
	GedcomxDocument memory(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer, @PathVariable String memoryId);

	@DeleteExchange(url = "/memories/memories/{memoryId}", contentType = FS_JSON)
	ResponseEntity<Void> deleteMemory(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@RequestHeader(REASON) String reason, @PathVariable String memoryId);

	// Merging

	/**
	 * Whether the merge is possible: the answer is in the {@code Allow} header.
	 */
	@HttpExchange(method = "OPTIONS", url = "/tree/persons/{survivorId}/merges/{duplicateId}")
	ResponseEntity<Void> mergePermission(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@PathVariable String survivorId, @PathVariable String duplicateId);

	@GetExchange("/tree/persons/{survivorId}/merges/{duplicateId}")
	MergeAnalyses mergeAnalysis(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer, @PathVariable String survivorId,
			@PathVariable String duplicateId);

	@PostExchange(url = "/tree/persons/{survivorId}/merges/{duplicateId}", contentType = FS_JSON)
	ResponseEntity<Void> merge(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@RequestHeader(REASON) String reason, @PathVariable String survivorId, @PathVariable String duplicateId,
			@RequestBody GedcomxDocument document);

	@GetExchange("/tree/persons/{personId}/not-a-match")
	NotAMatchList notAMatch(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer, @PathVariable String personId);

	@DeleteExchange(url = "/tree/persons/{personId}/not-a-match", contentType = FS_JSON)
	ResponseEntity<Void> unmarkNotAMatch(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@RequestHeader(REASON) String reason, @PathVariable String personId, @RequestParam("id") String markId);

	@PostExchange(url = "/tree/persons/{personId}/not-a-match", contentType = FS_JSON)
	ResponseEntity<Void> markNotAMatch(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@PathVariable String personId, @RequestBody GedcomxDocument document);

	// History

	@GetExchange(url = "/tree/persons/{personId}/changes", accept = ATOM_JSON)
	GedcomxFeed changes(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer, @PathVariable String personId,
			@RequestParam(required = false) String from);

	@PostExchange(url = "/tree/changes/{changeId}/restore", contentType = FS_JSON)
	ResponseEntity<Void> restoreChange(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer,
			@RequestHeader(REASON) String reason, @PathVariable String changeId);

	// Places and records

	@GetExchange(url = "/places/search", accept = ATOM_JSON)
	GedcomxFeed searchPlaces(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer, @RequestParam String q,
			@RequestParam int count);

	@GetExchange("/places/description/{placeId}")
	GedcomxDocument place(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer, @PathVariable String placeId);

	@GetExchange("/records/personas/{recordId}")
	GedcomxDocument record(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearer, @PathVariable String recordId);

}
