package io.github.nixel2007.familysearch.client;

import org.springframework.web.client.RestClient;

public class FamilySearchEditor {

	public FamilySearchEditor(RestClient restClient) {
	}

	public EditView.Result createPerson(String token, EditView.NewPerson person, String reason) {
		return null;
	}

	public EditView.Result deletePerson(String token, String personId, String reason) {
		return null;
	}

	public EditView.Result saveFact(String token, String personId, String factId, EditView.Fact fact, String reason) {
		return null;
	}

	public EditView.Result saveName(String token, String personId, String nameId, EditView.Name name, String reason) {
		return null;
	}

	public EditView.Result setSex(String token, String personId, String sex, String reason) {
		return null;
	}

	public EditView.Result deleteConclusion(String token, String personId, String conclusionId, String reason) {
		return null;
	}

	public EditView.Result linkParents(String token, String childId, String parent1Id, String parent1Type,
			String parent2Id, String parent2Type, String reason) {
		return null;
	}

	public EditView.Result linkSpouses(String token, String person1Id, String person2Id, EditView.Fact marriage,
			String reason) {
		return null;
	}

	public EditView.Result saveCoupleFact(String token, String relationshipId, String factId, EditView.Fact fact,
			String reason) {
		return null;
	}

	public EditView.Result deleteRelationship(String token, String kind, String relationshipId, String reason) {
		return null;
	}

	public EditView.Result addSource(String token, String personId, EditView.Source source, String reason) {
		return null;
	}

	public EditView.Result saveSource(String token, String descriptionId, EditView.Source source, String reason) {
		return null;
	}

	public EditView.Result detachSource(String token, String personId, String referenceId, String reason) {
		return null;
	}

	public EditView.Result saveNote(String token, String personId, String noteId, String subject, String text,
			String reason) {
		return null;
	}

	public EditView.Result deleteNote(String token, String personId, String noteId, String reason) {
		return null;
	}

}
