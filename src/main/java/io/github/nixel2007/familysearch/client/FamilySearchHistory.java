package io.github.nixel2007.familysearch.client;

import java.util.Map;

import io.github.nixel2007.familysearch.client.EditView.Result;

import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

/**
 * Reads the change history of people in the FamilySearch tree and undoes changes.
 */
public class FamilySearchHistory {

	private static final String ATOM_JSON = "application/x-gedcomx-atom+json";

	private static final String TREE = "/platform/tree";

	private final FamilySearchHttp http;

	public FamilySearchHistory(RestClient restClient) {
		this.http = new FamilySearchHttp(restClient);
	}

	public ChangesView changes(String token, String personId, String from) {
		Map<String, Object> parameters = StringUtils.hasText(from) ? Map.of("from", from) : Map.of();
		return Gedcomx.changes(personId, this.http.get(token, personPath(personId) + "/changes", parameters, ATOM_JSON,
				"change history of " + personId));
	}

	public Result restoreChange(String token, String changeId, String reason) {
		FamilySearchHttp.requireReason(reason);
		this.http.post(token, TREE + "/changes/" + FamilySearchHttp.requireInnerId(changeId) + "/restore", reason,
				"restoring change " + changeId);
		return new Result("Change restored", changeId, null);
	}

	public Result restorePerson(String token, String personId, String reason) {
		FamilySearchHttp.requireReason(reason);
		this.http.post(token, personPath(personId) + "/restore", reason, "restoring " + personId);
		return new Result("Person restored", personId, null);
	}

	private static String personPath(String personId) {
		return TREE + "/persons/" + FamilySearchHttp.requireId(personId);
	}

}
