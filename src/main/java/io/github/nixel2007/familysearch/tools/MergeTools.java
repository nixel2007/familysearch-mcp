package io.github.nixel2007.familysearch.tools;

import java.util.List;

import io.github.nixel2007.familysearch.client.EditView.Result;
import io.github.nixel2007.familysearch.client.FamilySearchMerge;
import io.github.nixel2007.familysearch.client.MergeView;
import io.github.nixel2007.familysearch.session.FamilySearchSession;

import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

@Component
class MergeTools {

	private static final String SURVIVOR = "Id of the person who stays";

	private static final String DUPLICATE = "Id of the duplicate, which goes away";

	private final FamilySearchMerge merge;

	private final FamilySearchSession session;

	MergeTools(FamilySearchMerge merge, FamilySearchSession session) {
		this.merge = merge;
		this.session = session;
	}

	@McpTool(name = "compare_people", title = "Compare two people",
			description = "Shows whether two people can be merged as duplicates and what the merge would do: what only "
					+ "one of them has and where they conflict. Changes nothing. For relationships and "
					+ "sources only the id is given; look it up with get_relatives or get_sources. Notes are not "
					+ "listed: FamilySearch moves them to the survivor by itself.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
	MergeView comparePeople(@McpToolParam(description = SURVIVOR, required = true) String survivorId,
			@McpToolParam(description = DUPLICATE, required = true) String duplicateId) {
		return this.merge.compare(this.session.token(), survivorId, duplicateId);
	}

	@McpTool(name = "merge_people", title = "Merge duplicates",
			description = "Merges a duplicate into another person. Everything only the duplicate has is copied and in "
					+ "conflicts the survivor's version stays, unless told otherwise. Run compare_people first and "
					+ "make sure by the sources that this is one person: undo_merge works only until the survivor is changed. The tree is shared "
					+ "worldwide, so others will see this edit.")
	Result mergePeople(@McpToolParam(description = SURVIVOR, required = true) String survivorId,
			@McpToolParam(description = DUPLICATE, required = true) String duplicateId,
			@McpToolParam(description = "Ids from the duplicate's side of conflicts whose version should replace the "
					+ "survivor's", required = false) List<String> takeFromDuplicate,
			@McpToolParam(description = "Ids from onlyInDuplicate that should not be copied",
					required = false) List<String> leaveOut,
			@McpToolParam(description = "Why this is one person, citing the sources. Shown in the change history",
					required = true) String reason) {
		return this.merge.merge(this.session.token(), survivorId, duplicateId,
				new MergeView.Choices(takeFromDuplicate, leaveOut), reason);
	}

	@McpTool(name = "undo_merge", title = "Undo merge",
			description = "Undoes a merge completely: the duplicate comes back and everything copied leaves the "
					+ "survivor. Works only until the survivor is changed after the merge. If it is refused, use "
					+ "restore_person and delete the copies. The tree is shared worldwide, so others will see this "
					+ "edit.")
	Result undoMerge(@McpToolParam(description = "Id of the person who stayed", required = true) String survivorId,
			@McpToolParam(description = "Id of the duplicate, which was merged", required = true) String duplicateId,
			@McpToolParam(description = "Also mark the two as different people, so that they are not offered as "
					+ "duplicates again. Default false", required = false) Boolean notAMatch,
			@McpToolParam(description = "Why these are different people, citing the sources. Shown in the change "
					+ "history", required = true) String reason) {
		return this.merge.undo(this.session.token(), survivorId, duplicateId, Boolean.TRUE.equals(notAMatch), reason);
	}

}
