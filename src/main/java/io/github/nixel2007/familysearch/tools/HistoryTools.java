package io.github.nixel2007.familysearch.tools;

import io.github.nixel2007.familysearch.client.ChangesView;
import io.github.nixel2007.familysearch.client.EditView.Result;
import io.github.nixel2007.familysearch.client.FamilySearchHistory;
import io.github.nixel2007.familysearch.session.FamilySearchSession;

import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

@Component
class HistoryTools {

	private static final String SHARED = " The tree is shared worldwide, so others will see this edit.";

	private static final String REASON = "Why it is restored. Shown in the change history";

	private final FamilySearchHistory history;

	private final FamilySearchSession session;

	HistoryTools(FamilySearchHistory history, FamilySearchSession session) {
		this.history = history;
		this.session = session;
	}

	@McpTool(generateOutputSchema = true, name ="get_changes", title = "Get change history",
			description = "Who changed a person, when and why, newest first, with what was there before and after: a "
					+ "name, a fact, sex, a child with parents, a couple with its facts, or an attached source. A "
					+ "source comes by id and tags only, without its title.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	ChangesView getChanges(@McpToolParam(description = "Person id, e.g. KWCB-XXX", required = true) String personId,
			@McpToolParam(description = "The next value of the previous answer, to read older changes",
					required = false) String from) {
		return this.history.changes(this.session.token(), personId, from);
	}

	@McpTool(generateOutputSchema = true, name ="restore_change", title = "Restore change",
			description = "Brings back a deleted name or fact as it is in the after field of a change: pass the earlier "
					+ "change that holds the right value, not the deletion itself. The name or fact is added as a new "
					+ "one, so if it still exists and was only edited, do not use this: call save_fact or save_name with "
					+ "its id and the values from the before field, otherwise both versions stay. Only changes marked "
					+ "restorable can be restored; a merge cannot, use undo_merge for it." + SHARED)
	Result restoreChange(@McpToolParam(description = "Change id from get_changes", required = true) String changeId,
			@McpToolParam(description = "Why it is restored. FamilySearch shows the reason of the restored change "
					+ "instead", required = true) String reason) {
		return this.history.restoreChange(this.session.token(), changeId, reason);
	}

	@McpTool(generateOutputSchema = true, name ="restore_person", title = "Restore person",
			description = "Brings back a person who was deleted or merged into another one, under the same id. After a "
					+ "merge their facts and relationships come back too, but the copies stay with the survivor: find "
					+ "them with get_changes and get_relatives of the survivor and delete them." + SHARED)
	Result restorePerson(
			@McpToolParam(description = "Id of the deleted or merged person", required = true) String personId,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.history.restorePerson(this.session.token(), personId, reason);
	}

}
