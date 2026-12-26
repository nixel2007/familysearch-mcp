package io.github.nixel2007.familysearch.client;

import io.github.nixel2007.familysearch.client.EditView.Result;

import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import static io.github.nixel2007.familysearch.client.FamilySearchHttp.bearer;
import static io.github.nixel2007.familysearch.client.FamilySearchHttp.encoded;
import static io.github.nixel2007.familysearch.client.FamilySearchHttp.requireId;
import static io.github.nixel2007.familysearch.client.FamilySearchHttp.requireInnerId;
import static io.github.nixel2007.familysearch.client.FamilySearchHttp.requireReason;

/**
 * Reads the change history of people in the FamilySearch tree and undoes changes.
 */
public class FamilySearchHistory {

	private final FamilySearchHttp http;

	private final FamilySearchApi api;

	public FamilySearchHistory(RestClient restClient) {
		this.http = new FamilySearchHttp(restClient);
		this.api = this.http.api();
	}

	public ChangesView changes(String token, String personId, String from) {
		requireId(personId);
		return Gedcomx.changes(personId, this.http.read("change history of " + personId, GedcomxFeed.EMPTY,
				() -> this.api.changes(bearer(token), personId, StringUtils.hasText(from) ? from : null)));
	}

	public Result restoreChange(String token, String changeId, String reason) {
		requireReason(reason);
		requireInnerId(changeId);
		this.http.write("restoring change " + changeId,
				() -> this.api.restoreChange(bearer(token), encoded(reason), changeId));
		return new Result("Change restored", changeId, null);
	}

	public Result restorePerson(String token, String personId, String reason) {
		requireReason(reason);
		requireId(personId);
		this.http.write("restoring " + personId,
				() -> this.api.restorePerson(bearer(token), encoded(reason), personId));
		return new Result("Person restored", personId, null);
	}

}
