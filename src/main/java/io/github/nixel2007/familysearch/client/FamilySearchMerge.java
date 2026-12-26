package io.github.nixel2007.familysearch.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.nixel2007.familysearch.client.ChangesView.Change;
import io.github.nixel2007.familysearch.client.DifferentPeopleView.Mark;
import io.github.nixel2007.familysearch.client.EditView.Result;
import io.github.nixel2007.familysearch.client.FamilySearchException.Reason;
import io.github.nixel2007.familysearch.client.FamilySearchHttp.Permission;
import io.github.nixel2007.familysearch.client.FamilySearchSite.Undo;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Attribution;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Conclusion;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Merge;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Person;
import io.github.nixel2007.familysearch.client.GedcomxDocument.ResourceReference;
import io.github.nixel2007.familysearch.client.MergeAnalyses.MergeAnalysis;
import io.github.nixel2007.familysearch.client.MergeView.Choices;
import io.github.nixel2007.familysearch.client.MergeView.Conflict;
import io.github.nixel2007.familysearch.client.MergeView.Item;
import io.github.nixel2007.familysearch.client.NotAMatchList.Declaration;

import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import static io.github.nixel2007.familysearch.client.FamilySearchHttp.bearer;
import static io.github.nixel2007.familysearch.client.FamilySearchHttp.encoded;

/**
 * Merges duplicates in the FamilySearch tree.
 */
public class FamilySearchMerge {

	private final FamilySearchHttp http;

	private final FamilySearchApi api;

	private final FamilySearchHistory history;

	public FamilySearchMerge(RestClient restClient) {
		this.http = new FamilySearchHttp(restClient);
		this.api = this.http.api();
		this.history = new FamilySearchHistory(restClient);
	}

	/**
	 * FamilySearch's own analysis. Every resource is an address that goes back into the
	 * merge exactly as it came.
	 */
	private record Analysis(List<String> onlyInSurvivor, List<String> onlyInDuplicate, List<Pair> conflicts) {
	}

	private record Pair(String survivor, String duplicate) {
	}

	public MergeView compare(String token, String survivorId, String duplicateId) {
		requireDifferent(survivorId, duplicateId);
		Permission permission = permission(token, survivorId, duplicateId);
		if (!permission.granted()) {
			return new MergeView(survivorId, duplicateId, false, permission.warning(), List.of(), List.of(),
					List.of());
		}
		Analysis analysis = analyse(token, survivorId, duplicateId);
		Map<String, Content> contents = new HashMap<>();
		contents.putAll(conclusions(token, survivorId));
		contents.putAll(conclusions(token, duplicateId));
		return new MergeView(survivorId, duplicateId, true, null, items(analysis.onlyInSurvivor(), contents),
				items(analysis.onlyInDuplicate(), contents),
				analysis.conflicts()
					.stream()
					.map((pair) -> new Conflict(item(pair.survivor(), contents), item(pair.duplicate(), contents)))
					.toList());
	}

	public Result merge(String token, String survivorId, String duplicateId, Choices choices, String reason) {
		FamilySearchHttp.requireReason(reason);
		requireDifferent(survivorId, duplicateId);
		String subject = subject(survivorId, duplicateId);
		Permission permission = permission(token, survivorId, duplicateId);
		if (!permission.granted()) {
			throw new FamilySearchException(Reason.REJECTED,
					"FamilySearch does not allow " + subject + ". " + permission.warning());
		}
		GedcomxDocument document = GedcomxDocument.of(plan(analyse(token, survivorId, duplicateId), choices));
		this.http.write(subject,
				() -> this.api.merge(bearer(token), encoded(reason), survivorId, duplicateId, document));
		return new Result("Merged, " + duplicateId + " now leads to " + survivorId, survivorId, null);
	}

	private Permission permission(String token, String survivorId, String duplicateId) {
		return this.http.permission(subject(survivorId, duplicateId),
				() -> this.api.mergePermission(bearer(token), survivorId, duplicateId));
	}

	/**
	 * The documented API cannot undo a merge, so this is the request that the website
	 * sends itself.
	 */
	public Result undo(String token, String survivorId, String duplicateId, boolean notAMatch, String reason) {
		FamilySearchHttp.requireReason(reason);
		String mergeId = findMerge(token, survivorId, duplicateId);
		try {
			this.http.write("undoing the merge of " + duplicateId + " into " + survivorId,
					() -> this.http.site().undoMerge(bearer(token), duplicateId, mergeId, new Undo(reason)));
		}
		catch (FamilySearchException ex) {
			if (ex.reason() != Reason.REJECTED) {
				throw ex;
			}
			throw new FamilySearchException(Reason.REJECTED, ex.getMessage()
					+ " It can be undone only until the survivor is changed. Otherwise bring the duplicate back with "
					+ "restore_person and delete the copies.");
		}
		return new Result("Merge undone" + (notAMatch ? markAsDifferent(token, survivorId, duplicateId, reason) : ""),
				duplicateId, null);
	}

	public DifferentPeopleView different(String token, String personId) {
		return new DifferentPeopleView(personId,
				declarations(token, personId).map((mark) -> new Mark(mark.id(), mark.reason())).toList());
	}

	private Stream<Declaration> declarations(String token, String personId) {
		FamilySearchHttp.requireId(personId);
		return this.http
			.read("people marked as different from " + personId, NotAMatchList.EMPTY,
					() -> this.api.notAMatch(bearer(token), personId))
			.persons()
			.stream();
	}

	public Result markDifferent(String token, String personId, String otherId, String reason) {
		FamilySearchHttp.requireReason(reason);
		requireDifferent(personId, otherId);
		GedcomxDocument document = GedcomxDocument.of(Person.mention(otherId, new Attribution(reason)));
		this.http.write("marking " + personId + " and " + otherId + " as different people",
				() -> this.api.markNotAMatch(bearer(token), personId, document));
		return new Result("Marked as different people", otherId, null);
	}

	public Result unmarkDifferent(String token, String personId, String otherId, String reason) {
		FamilySearchHttp.requireReason(reason);
		requireDifferent(personId, otherId);
		String subject = "mark that " + personId + " and " + otherId + " are different people";
		String markId = declarations(token, personId).filter((mark) -> otherId.equals(mark.id()))
			.findFirst()
			.flatMap(Declaration::markId)
			.orElseThrow(() -> FamilySearchHttp.notFound(subject));
		this.http.write(subject + " (" + markId + ")",
				() -> this.api.unmarkNotAMatch(bearer(token), encoded(reason), personId, markId));
		return new Result("The two are no longer marked as different people", otherId, null);
	}

	/**
	 * One merge has the same id in both histories, up to the number of the entry.
	 */
	private String findMerge(String token, String survivorId, String duplicateId) {
		Set<String> removals = changes(token, duplicateId).filter((change) -> "Person Removed".equals(change.title()))
			.map((change) -> transaction(change.id()))
			.collect(Collectors.toSet());
		return changes(token, survivorId).filter((change) -> "Person Merged".equals(change.title()))
			.map(Change::id)
			.filter((id) -> removals.contains(transaction(id)))
			.findFirst()
			.map(FamilySearchHttp::requireInnerId)
			.orElseThrow(() -> FamilySearchHttp.notFound("merge of " + duplicateId + " into " + survivorId));
	}

	private Stream<Change> changes(String token, String personId) {
		return this.history.changes(token, personId, null).changes().stream();
	}

	private static String transaction(String changeId) {
		return changeId.replaceFirst("(_\\d+){2}$", "");
	}

	/**
	 * The merge is already undone here, so a failure is only mentioned.
	 */
	private String markAsDifferent(String token, String survivorId, String duplicateId, String reason) {
		try {
			markDifferent(token, survivorId, duplicateId, reason);
			return ", the two are marked as different people";
		}
		catch (FamilySearchException ex) {
			return ", but the two are not marked as different people. " + ex.getMessage();
		}
	}

	private static Merge plan(Analysis analysis, Choices choices) {
		List<Pair> taken = choices.takeFromDuplicate()
			.stream()
			.map((id) -> analysis.conflicts()
				.stream()
				.filter((pair) -> id.equals(id(pair.duplicate())))
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException(
						"The duplicate has no conflict " + id + ". See compare_people.")))
			.distinct()
			.toList();
		for (String id : choices.leaveOut()) {
			if (analysis.onlyInDuplicate().stream().noneMatch((resource) -> id.equals(id(resource)))) {
				throw new IllegalArgumentException(
						"Nothing that only the duplicate has is called " + id + ". See compare_people.");
			}
		}
		Stream<String> copied = analysis.onlyInDuplicate()
			.stream()
			.filter((resource) -> !choices.leaveOut().contains(id(resource)));
		return new Merge(references(Stream.concat(copied, taken.stream().map(Pair::duplicate))),
				references(taken.stream().map(Pair::survivor)));
	}

	private Analysis analyse(String token, String survivorId, String duplicateId) {
		String subject = subject(survivorId, duplicateId);
		MergeAnalysis analysis = this.http
			.read(subject, MergeAnalyses.EMPTY,
					() -> this.api.mergeAnalysis(bearer(token), survivorId, duplicateId))
			.mergeAnalyses()
			.stream()
			.findFirst()
			.orElseThrow(() -> new FamilySearchException(Reason.UPSTREAM,
					"FamilySearch gave no merge analysis: " + subject + "."));
		return new Analysis(resources(analysis.survivorResources()), resources(analysis.duplicateResources()),
				analysis.conflictingResources()
					.stream()
					.map((pair) -> new Pair(resource(pair.survivorResource()), resource(pair.duplicateResource())))
					.toList());
	}

	/**
	 * Names, facts and the sex of a person by id.
	 */
	private Map<String, Content> conclusions(String token, String personId) {
		Map<String, Content> conclusions = new HashMap<>();
		this.http.read("person " + personId, () -> this.api.person(bearer(token), personId))
			.person()
			.ifPresent((person) -> {
				Stream.<Conclusion>concat(person.names().stream(), person.facts().stream())
					.forEach((conclusion) -> conclusions.put(conclusion.id(), Gedcomx.content(conclusion)));
				if (person.gender() != null) {
					conclusions.put(person.gender().id(), Content.ofSex(Gedcomx.shortType(person.gender().type())));
				}
			});
		return conclusions;
	}

	private static List<Item> items(List<String> resources, Map<String, Content> contents) {
		return resources.stream().map((resource) -> item(resource, contents)).toList();
	}

	private static Item item(String resource, Map<String, Content> contents) {
		String id = id(resource);
		String[] segments = resource.split("/");
		return new Item(id, (segments.length > 1) ? segments[segments.length - 2] : null, contents.get(id));
	}

	private static List<String> resources(List<ResourceReference> references) {
		return references.stream().map(FamilySearchMerge::resource).toList();
	}

	private static String resource(ResourceReference reference) {
		return (reference != null && reference.resource() != null) ? reference.resource() : "";
	}

	private static List<ResourceReference> references(Stream<String> resources) {
		return resources.filter(StringUtils::hasText)
			.map((resource) -> new ResourceReference(resource, null))
			.toList();
	}

	private static String id(String resource) {
		String path = resource.replaceFirst("[?#].*", "");
		return path.substring(path.lastIndexOf('/') + 1);
	}

	private static void requireDifferent(String survivorId, String duplicateId) {
		FamilySearchHttp.requireId(survivorId);
		FamilySearchHttp.requireId(duplicateId);
		if (survivorId.equals(duplicateId)) {
			throw new IllegalArgumentException("These must be two people, but the ids are the same.");
		}
	}

	private static String subject(String survivorId, String duplicateId) {
		return "merging " + duplicateId + " into " + survivorId;
	}

}
