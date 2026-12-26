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

	@McpTool(name = "get_changes", title = "Get change history",
			description = "Who changed a person, when and why, newest first, with what was there before and after.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	ChangesView getChanges(@McpToolParam(description = "Person id, e.g. KWCB-XXX", required = true) String personId,
			@McpToolParam(description = "The next value of the previous answer, to read older changes",
					required = false) String from) {
		return this.history.changes(this.session.token(), personId, from);
	}

	@McpTool(name = "restore_change", title = "Restore change",
			description = "Returns what a change from get_changes was about to the state recorded in that change. Only "
					+ "changes marked restorable can be restored." + SHARED)
	Result restoreChange(@McpToolParam(description = "Change id from get_changes", required = true) String changeId,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.history.restoreChange(this.session.token(), changeId, reason);
	}

	@McpTool(name = "restore_person", title = "Restore person",
			description = "Brings back a person who was deleted or merged into another one, under the same id. After a "
					+ "merge, whatever was copied to the survivor stays there and has to be removed separately."
					+ SHARED)
	Result restorePerson(
			@McpToolParam(description = "Id of the deleted or merged person", required = true) String personId,
			@McpToolParam(description = REASON, required = true) String reason) {
		return this.history.restorePerson(this.session.token(), personId, reason);
	}

}
