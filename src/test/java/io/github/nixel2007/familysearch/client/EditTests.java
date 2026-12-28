package io.github.nixel2007.familysearch.client;

import java.util.List;
import java.util.Map;

import io.github.nixel2007.familysearch.client.EditView.Fact;
import io.github.nixel2007.familysearch.client.EditView.Name;
import io.github.nixel2007.familysearch.client.EditView.NewPerson;
import io.github.nixel2007.familysearch.client.EditView.Result;
import io.github.nixel2007.familysearch.client.EditView.Source;
import io.github.nixel2007.familysearch.client.FamilySearchException.Reason;
import io.github.nixel2007.familysearch.client.MatchesView.Duplicate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseActions;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class EditTests {

	private static final String API = "https://api.familysearch.org/platform";

	private static final String PERSON = API + "/tree/persons/TEST-AAA";

	private static final String REASON = "Проверка сервера";

	/**
	 * The reason as FamilySearch wants it in a header.
	 */
	static final String ENCODED_REASON = "%D0%9F%D1%80%D0%BE%D0%B2%D0%B5%D1%80%D0%BA%D0%B0%20"
			+ "%D1%81%D0%B5%D1%80%D0%B2%D0%B5%D1%80%D0%B0";

	private static final NewPerson DECEASED = new NewPerson("ru", "Тест", "Проверкин", "Male", false,
			new Fact(null, "1900", "+1900", "Тула", null), null);

	private static final String CURRENT = """
			{"persons": [{"id": "TEST-AAA",
			  "names": [{"id": "n-1", "type": "http://gedcomx.org/BirthName", "preferred": true, "nameForms": [
			    {"lang": "ru", "fullText": "Тест Проверкин", "parts": [
			     {"type": "http://gedcomx.org/Given", "value": "Тест"},
			     {"type": "http://gedcomx.org/Surname", "value": "Проверкин"}]}]}],
			  "facts": [{"id": "f-1", "type": "http://gedcomx.org/Birth",
			    "date": {"original": "1900", "formal": "+1900"}, "place": {"original": "Тула"}}]}]}
			""";

	private static final String LINKED = """
			{"persons": [{"id": "TEST-AAA", "facts": [{"id": "f-1", "type": "http://gedcomx.org/Birth",
			  "place": {"original": "Тула", "description": "#77",
			    "normalized": [{"lang": "en", "value": "Tula, Russia"}]}}]}],
			 "places": [{"id": "77"}]}
			""";

	private static final String KNOWN_PLACE = """
			{"places": [{"id": "77", "display": {"fullName": "Tula, Russia"}}]}
			""";

	private MockRestServiceServer familySearch;

	private FamilySearchEditor editor;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder().baseUrl("https://api.familysearch.org");
		this.familySearch = MockRestServiceServer.bindTo(builder).build();
		this.editor = new FamilySearchEditor(builder.build());
	}

	@AfterEach
	void everyExpectedCallIsMade() {
		this.familySearch.verify();
	}

	@Test
	void createsPerson() {
		expectNoTransliteration();
		write(HttpMethod.POST, API + "/tree/persons", """
				{"persons": [{"living": true, "gender": {"type": "http://gedcomx.org/Male"},
				  "attribution": {"changeMessage": "Проверка сервера"},
				  "names": [{"type": "http://gedcomx.org/BirthName", "preferred": true, "nameForms": [
				    {"lang": "ru", "fullText": "Тест Проверкин", "parts": [
				     {"type": "http://gedcomx.org/Given", "value": "Тест"},
				     {"type": "http://gedcomx.org/Surname", "value": "Проверкин"}]}]}],
				  "facts": [{"type": "http://gedcomx.org/Birth", "date": {"original": "1900", "formal": "+1900"},
				    "place": {"original": "Тула"}}]}]}
				""", created("X-Entity-Id", "TEST-AAA"));

		CreationView result = this.editor.createPerson("token-1", new NewPerson("ru", "Тест", "Проверкин", "Male",
				true, new Fact(null, "1900", "+1900", "Тула", null), null), false, REASON);

		assertThat(result.id()).isEqualTo("TEST-AAA");
	}

	@Test
	void createsNobodyWhenFamilySearchKnowsSomeoneLikeThis() {
		expectMatchSearch().andExpect(header(HttpHeaders.CONTENT_TYPE, "application/x-gedcomx-v1+json"))
			.andExpect(header(HttpHeaders.ACCEPT, "application/x-gedcomx-atom+json"))
			.andExpect(content().json("""
					{"description": "#main", "sourceDescriptions": [{"id": "main", "about": "#example"}],
					 "persons": [{"id": "example", "gender": {"type": "http://gedcomx.org/Male"},
					  "names": [{"type": "http://gedcomx.org/BirthName", "preferred": true, "nameForms": [
					    {"lang": "ru", "fullText": "Тест Проверкин", "parts": [
					     {"type": "http://gedcomx.org/Given", "value": "Тест"},
					     {"type": "http://gedcomx.org/Surname", "value": "Проверкин"}]},
					    {"fullText": "Test Proverkin", "parts": [
					     {"type": "http://gedcomx.org/Given", "value": "Test"},
					     {"type": "http://gedcomx.org/Surname", "value": "Proverkin"}]}]}],
					  "facts": [{"type": "http://gedcomx.org/Birth", "date": {"original": "1900", "formal": "+1900"},
					    "place": {"original": "Тула"}}]}]}
					""", JsonCompareMode.STRICT))
			.andRespond(withSuccess("""
					{"entries": [{"id": "TEST-BBB", "score": 0.9, "confidence": 4, "content": {"gedcomx": {"persons": [
					  {"id": "TEST-BBB", "display": {"name": "Тест Проверкин", "birthDate": "1900"}}]}}}]}
					""", MediaType.APPLICATION_JSON));

		CreationView result = this.editor.createPerson("token-1", DECEASED, false, REASON);

		assertThat(result.id()).isNull();
		assertThat(result.done()).contains("Nobody was created");
		assertThat(result.possibleDuplicates()).extracting(Duplicate::id, Duplicate::name, Duplicate::confidence)
			.containsExactly(tuple("TEST-BBB", "Тест Проверкин", 4));
	}

	@Test
	void createsPersonWhomFamilySearchDoesNotKnow() {
		expectMatchSearch().andRespond(withNoContent());
		expectCreation();

		assertThat(this.editor.createPerson("token-1", DECEASED, false, REASON).id()).isEqualTo("TEST-AAA");
	}

	@Test
	void createsPersonWithoutLookingWhenTheyAreKnownToBeDifferent() {
		expectCreation();

		assertThat(this.editor.createPerson("token-1", DECEASED, true, REASON).id()).isEqualTo("TEST-AAA");
	}

	@Test
	void createsNobodyWhenItCannotLookForDuplicates() {
		expectMatchSearch().andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.editor.createPerson("token-1", DECEASED, false, REASON))
			.withMessageContaining("Nobody was created")
			.withMessageContaining("differentPerson")
			.satisfies(ex -> assertThat(ex.reason()).isEqualTo(Reason.THROTTLED));
	}

	private ResponseActions expectMatchSearch() {
		return this.familySearch.expect(requestTo(API + "/tree/matches?count=10&confidence=3"))
			.andExpect(method(HttpMethod.POST));
	}

	private void expectNoTransliteration() {
		this.familySearch
			.expect(requestTo("https://www.familysearch.org/service/tree/tree-data/authorities/transliteration"))
			.andRespond(withStatus(HttpStatus.BAD_REQUEST));
	}

	private void expectCreation() {
		expectNoTransliteration();
		this.familySearch.expect(requestTo(API + "/tree/persons"))
			.andExpect(method(HttpMethod.POST))
			.andRespond(created("X-Entity-Id", "TEST-AAA"));
	}

	@Test
	void repeatedFactIsNotAddedTwice() {
		readCurrent();
		readCurrent();

		Result repeated = this.editor.saveFact("token-1", "TEST-AAA", null,
				new Fact("Birth", "1900", "+1900", "Тула", null), REASON);
		Result withoutFormalDate = this.editor.saveFact("token-1", "TEST-AAA", null,
				new Fact("Birth", "1900", null, "Тула", null), REASON);

		assertThat(repeated.id()).isEqualTo("f-1");
		assertThat(repeated.done()).contains("already");
		assertThat(withoutFormalDate.id()).isEqualTo("f-1");
	}

	@Test
	void factThatSaysMoreIsAdded() {
		readCurrent();
		write(HttpMethod.POST, PERSON, """
				{"persons": [{"id": "TEST-AAA", "facts": [{"type": "http://gedcomx.org/Birth",
				  "date": {"original": "1900", "formal": "+1900-05"}, "place": {"original": "Тула"},
				  "attribution": {"changeMessage": "Проверка сервера"}}]}]}
				""", created(HttpHeaders.LOCATION, PERSON + "/conclusions/f-9"));

		assertThat(this.editor
			.saveFact("token-1", "TEST-AAA", null, new Fact("Birth", "1900", "+1900-05", "Тула", null), REASON)
			.id()).isEqualTo("f-9");
	}

	@Test
	void repeatedNameIsNotAddedTwice() {
		readCurrent();
		readCurrent();
		expectNoTransliteration();
		write(HttpMethod.POST, PERSON, """
				{"persons": [{"id": "TEST-AAA", "names": [{"type": "http://gedcomx.org/BirthName", "preferred": false,
				  "attribution": {"changeMessage": "Проверка сервера"}, "nameForms": [
				    {"lang": "ru", "fullText": "Тест Проверкин", "parts": [
				     {"type": "http://gedcomx.org/Given", "value": "Тест"},
				     {"type": "http://gedcomx.org/Surname", "value": "Проверкин"}]}]}]}]}
				""", created(HttpHeaders.LOCATION, PERSON + "/conclusions/n-9"));

		Result repeated = this.editor.saveName("token-1", "TEST-AAA", null,
				new Name("BirthName", "RU", "Тест", "Проверкин", null), REASON);
		Result notPreferred = this.editor.saveName("token-1", "TEST-AAA", null,
				new Name("BirthName", "ru", "Тест", "Проверкин", false), REASON);

		assertThat(repeated.id()).isEqualTo("n-1");
		assertThat(repeated.done()).contains("already");
		assertThat(notPreferred.id()).isEqualTo("n-9");
	}

	/**
	 * A Russian and a Serbian name may be spelled alike.
	 */
	@Test
	void sameSpellingInAnotherLanguageIsAnotherName() {
		readCurrent();
		write(HttpMethod.POST, PERSON, """
				{"persons": [{"id": "TEST-AAA", "names": [{"type": "http://gedcomx.org/BirthName",
				  "attribution": {"changeMessage": "Проверка сервера"}, "nameForms": [
				    {"lang": "sr", "fullText": "Тест Проверкин", "parts": [
				     {"type": "http://gedcomx.org/Given", "value": "Тест"},
				     {"type": "http://gedcomx.org/Surname", "value": "Проверкин"}]}]}]}]}
				""", withNoContent());
		read(PERSON, """
				{"persons": [{"id": "TEST-AAA", "names": [
				  {"id": "n-1", "type": "http://gedcomx.org/BirthName", "nameForms": [
				   {"lang": "ru", "fullText": "Тест Проверкин", "parts": [
				    {"type": "http://gedcomx.org/Given", "value": "Тест"},
				    {"type": "http://gedcomx.org/Surname", "value": "Проверкин"}]}]},
				  {"id": "n-2", "type": "http://gedcomx.org/BirthName", "nameForms": [
				   {"lang": "sr", "fullText": "Тест Проверкин", "parts": [
				    {"type": "http://gedcomx.org/Given", "value": "Тест"},
				    {"type": "http://gedcomx.org/Surname", "value": "Проверкин"}]}]}]}]}
				""");

		Result result = this.editor.saveName("token-1", "TEST-AAA", null,
				new Name("BirthName", "sr", "Тест", "Проверкин", null), REASON);

		assertThat(result.done()).isEqualTo("Name added");
		assertThat(result.id()).isEqualTo("n-2");
	}

	@Test
	void addsFactAndReturnsItsId() {
		readCurrent();
		write(HttpMethod.POST, PERSON, """
				{"persons": [{"id": "TEST-AAA", "facts": [{"type": "data:,%D0%A1%D0%BE%D1%81%D0%BB%D0%BE%D0%B2%D0%B8%D0%B5",
				  "value": "крестьянин", "attribution": {"changeMessage": "Проверка сервера"}}]}]}
				""", created(HttpHeaders.LOCATION, PERSON + "/conclusions/f-9"));

		Result result = this.editor.saveFact("token-1", "TEST-AAA", null,
				new Fact("Сословие", null, null, null, "крестьянин"), REASON);

		assertThat(result.id()).isEqualTo("f-9");
	}

	@Test
	void addsBiographyAsLifeSketch() {
		readCurrent();
		write(HttpMethod.POST, PERSON, """
				{"persons": [{"id": "TEST-AAA", "facts": [{"type": "http://familysearch.org/v1/LifeSketch",
				  "value": "Родился в Туле.", "attribution": {"changeMessage": "Проверка сервера"}}]}]}
				""", withNoContent());
		read(PERSON, """
				{"persons": [{"id": "TEST-AAA", "facts": [
				  {"id": "f-1", "type": "http://familysearch.org/v1/LifeSketch", "value": "Другая."},
				  {"id": "f-2", "type": "http://familysearch.org/v1/LifeSketch", "value": "Родился в Туле."}]}]}
				""");

		Result result = this.editor.saveFact("token-1", "TEST-AAA", null,
				new Fact("LifeSketch", null, null, null, "Родился в Туле."), REASON);

		assertThat(result.id()).isEqualTo("f-2");
	}

	@Test
	void addsNameAndFindsItsId() {
		readCurrent();
		expectNoTransliteration();
		write(HttpMethod.POST, PERSON, """
				{"persons": [{"id": "TEST-AAA", "names": [{"type": "http://gedcomx.org/MarriedName",
				  "attribution": {"changeMessage": "Проверка сервера"}, "nameForms": [{"lang": "ru", "fullText": "Проба",
				  "parts": [{"type": "http://gedcomx.org/Given", "value": "Проба"}]}]}]}]}
				""", withNoContent());
		read(PERSON, """
				{"persons": [{"id": "TEST-AAA", "names": [
				  {"id": "n-1", "type": "http://gedcomx.org/BirthName", "nameForms": [{"fullText": "Проба",
				   "parts": [{"type": "http://gedcomx.org/Given", "value": "Проба"}]}]},
				  {"id": "n-2", "type": "http://gedcomx.org/MarriedName", "nameForms": [{"lang": "ru", "fullText": "Проба",
				   "parts": [{"type": "http://gedcomx.org/Given", "value": "Проба"}]}]}]}]}
				""");

		Result result = this.editor.saveName("token-1", "TEST-AAA", null,
				new Name("MarriedName", "ru", "Проба", null, null), REASON);

		assertThat(result.id()).isEqualTo("n-2");
	}

	@Test
	void addedFactIsReportedEvenWhenItsIdCannotBeRead() {
		readCurrent();
		write(HttpMethod.POST, PERSON, """
				{"persons": [{"id": "TEST-AAA", "facts": [{"type": "http://gedcomx.org/Occupation",
				  "value": "токарь", "attribution": {"changeMessage": "Проверка сервера"}}]}]}
				""", withNoContent());
		this.familySearch.expect(requestTo(PERSON)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

		Result result = this.editor.saveFact("token-1", "TEST-AAA", null,
				new Fact("Occupation", null, null, null, "токарь"), REASON);

		assertThat(result.done()).isEqualTo("Fact added");
		assertThat(result.id()).isNull();
	}

	@Test
	void deletesSourceAndRemembersIt() {
		String description = API + "/sources/descriptions/SRC1-AAA";
		read(description, """
				{"sourceDescriptions": [{"id": "SRC1-AAA", "titles": [{"value": "Метрическая книга"}]}]}
				""");
		delete(description).andRespond(withNoContent());

		assertThat(
				Answer.of(this.editor.deleteSource("token-1", "SRC1-AAA", REASON)).<String>read("$.before.source.title"))
			.isEqualTo("Метрическая книга");
	}

	@Test
	void changesOnlyGivenFieldsOfFactAndRemembersTheOld() {
		readCurrent();
		write(HttpMethod.POST, PERSON, """
				{"persons": [{"id": "TEST-AAA", "facts": [{"id": "f-1", "type": "http://gedcomx.org/Birth",
				  "date": {"original": "1901", "formal": "+1901"}, "place": {"original": "Тула"},
				  "attribution": {"changeMessage": "Проверка сервера"}}]}]}
				""", withNoContent());

		Result result = this.editor.saveFact("token-1", "TEST-AAA", "f-1", new Fact(null, "1901", "+1901", null, null),
				REASON);

		assertThat(Answer.of(result).<Map<String, Object>>read("$.before")).containsOnlyKeys("fact");
		assertThat(Answer.of(result).<Map<String, Object>>read("$.before.fact")).containsEntry("type", "Birth")
			.containsEntry("date", "1900")
			.containsEntry("place", "Тула");
	}

	@Test
	void changedFactStaysLinkedToItsPlace() {
		read(PERSON, LINKED);
		write(HttpMethod.POST, PERSON, """
				{"persons": [{"id": "TEST-AAA", "facts": [{"id": "f-1", "type": "http://gedcomx.org/Birth",
				  "date": {"original": "1901"}, "place": {"original": "Тула", "description": "#77",
				    "normalized": [{"lang": "en", "value": "Tula, Russia"}]},
				  "attribution": {"changeMessage": "Проверка сервера"}}]}]}
				""", withNoContent());

		Result result = this.editor.saveFact("token-1", "TEST-AAA", "f-1", new Fact(null, "1901", null, null, null),
				REASON);

		assertThat(Answer.of(result).<Map<String, Object>>read("$.before.fact")).containsEntry("placeId", "77")
			.containsEntry("placeStandard", "Tula, Russia");
	}

	@Test
	void factWithAnotherPlaceIsNoLongerLinkedToTheOldOne() {
		read(PERSON, LINKED);
		write(HttpMethod.POST, PERSON, """
				{"persons": [{"id": "TEST-AAA", "facts": [{"id": "f-1", "type": "http://gedcomx.org/Birth",
				  "place": {"original": "Рязань"}, "attribution": {"changeMessage": "Проверка сервера"}}]}]}
				""", withNoContent());

		this.editor.saveFact("token-1", "TEST-AAA", "f-1", new Fact(null, null, null, "Рязань", null), REASON);
	}

	@Test
	void emptyPlaceIdRemovesTheLinkAndKeepsTheText() {
		read(PERSON, LINKED);
		write(HttpMethod.POST, PERSON, """
				{"persons": [{"id": "TEST-AAA", "facts": [{"id": "f-1", "type": "http://gedcomx.org/Birth",
				  "place": {"original": "Тула"}, "attribution": {"changeMessage": "Проверка сервера"}}]}]}
				""", withNoContent());

		this.editor.saveFact("token-1", "TEST-AAA", "f-1", new Fact(null, null, null, null, "", null), REASON);
	}

	@Test
	void linksPlaceOfExistingFactKeepingItsText() {
		read(API + "/places/description/77", KNOWN_PLACE);
		readCurrent();
		write(HttpMethod.POST, PERSON, """
				{"persons": [{"id": "TEST-AAA", "facts": [{"id": "f-1", "type": "http://gedcomx.org/Birth",
				  "date": {"original": "1900", "formal": "+1900"},
				  "place": {"original": "Тула", "description": "#77"},
				  "attribution": {"changeMessage": "Проверка сервера"}}]}]}
				""", withNoContent());

		this.editor.saveFact("token-1", "TEST-AAA", "f-1", new Fact(null, null, null, null, "77", null), REASON);
	}

	@Test
	void sameFactWithPlaceLinkIsNotAddedButPointsToTheExistingOne() {
		read(API + "/places/description/77", KNOWN_PLACE);
		readCurrent();

		Result result = this.editor.saveFact("token-1", "TEST-AAA", null,
				new Fact("Birth", "1900", "+1900", "Тула", "77", null), REASON);

		assertThat(result.id()).isEqualTo("f-1");
		assertThat(result.done()).contains("Nothing added").contains("placeId");
	}

	@Test
	void linksPlacesWhenCreatingPersonAndCouple() {
		read(API + "/places/description/77", KNOWN_PLACE);
		expectNoTransliteration();
		write(HttpMethod.POST, API + "/tree/persons", """
				{"persons": [{"living": true, "gender": {"type": "http://gedcomx.org/Male"},
				  "attribution": {"changeMessage": "Проверка сервера"},
				  "names": [{"type": "http://gedcomx.org/BirthName", "preferred": true, "nameForms": [
				    {"lang": "ru", "fullText": "Тест", "parts": [{"type": "http://gedcomx.org/Given", "value": "Тест"}]}]}],
				  "facts": [{"type": "http://gedcomx.org/Birth",
				    "place": {"original": "Тула", "description": "#77"}}]}]}
				""", created("X-Entity-Id", "TEST-AAA"));
		read(API + "/places/description/77", KNOWN_PLACE);
		write(HttpMethod.POST, API + "/tree/relationships", """
				{"relationships": [{"type": "http://gedcomx.org/Couple",
				  "person1": {"resource": "https://api.familysearch.org/platform/tree/persons/TEST-AAA", "resourceId": "TEST-AAA"},
				  "person2": {"resource": "https://api.familysearch.org/platform/tree/persons/TEST-BBB", "resourceId": "TEST-BBB"},
				  "facts": [{"type": "http://gedcomx.org/Marriage",
				    "place": {"original": "Тула", "description": "#77"}}],
				  "attribution": {"changeMessage": "Проверка сервера"}}]}
				""", created("X-Entity-Id", "CPL1-AAA"));
		Fact inTula = new Fact(null, null, null, "Тула", "77", null);

		this.editor.createPerson("token-1", new NewPerson("ru", "Тест", null, "Male", true, inTula, null), false,
				REASON);
		this.editor.linkSpouses("token-1", "TEST-AAA", "TEST-BBB", inTula, REASON);
	}

	@Test
	void refusesUnknownPlaceBecauseFamilySearchWouldDropItSilently() {
		this.familySearch.expect(requestTo(API + "/places/description/99"))
			.andRespond(withStatus(HttpStatus.NOT_FOUND));

		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.editor.saveFact("token-1", "TEST-AAA", null,
					new Fact("Residence", null, null, "Тула", "99", null), REASON))
			.withMessageContaining("place 99")
			.satisfies((ex) -> assertThat(ex.reason()).isEqualTo(Reason.NOT_FOUND));
	}

	@Test
	void refusesPlaceIdWithoutPlaceText() {
		read(API + "/places/description/77", KNOWN_PLACE);

		assertThatIllegalArgumentException()
			.isThrownBy(() -> this.editor.saveFact("token-1", "TEST-AAA", null,
					new Fact("Residence", "1900", null, null, "77", null), REASON))
			.withMessageContaining("placeId");
	}

	@Test
	void changedDateDropsStaleFormalDateAndEmptyTextClearsField() {
		readCurrent();
		write(HttpMethod.POST, PERSON, """
				{"persons": [{"id": "TEST-AAA", "facts": [{"id": "f-1", "type": "http://gedcomx.org/Birth",
				  "date": {"original": "около 1901"}, "attribution": {"changeMessage": "Проверка сервера"}}]}]}
				""", withNoContent());

		this.editor.saveFact("token-1", "TEST-AAA", "f-1", new Fact(null, "около 1901", null, "", null), REASON);
	}

	@Test
	void changesNameKeepingItsOtherPart() {
		readCurrent();
		expectNoTransliteration();
		write(HttpMethod.POST, PERSON, """
				{"persons": [{"id": "TEST-AAA", "names": [{"id": "n-1", "type": "http://gedcomx.org/BirthName",
				  "preferred": true, "attribution": {"changeMessage": "Проверка сервера"}, "nameForms": [
				    {"lang": "ru", "fullText": "Тест Иванович Проверкин", "parts": [
				     {"type": "http://gedcomx.org/Given", "value": "Тест Иванович"},
				     {"type": "http://gedcomx.org/Surname", "value": "Проверкин"}]}]}]}]}
				""", withNoContent());
		this.familySearch.expect(requestTo(PERSON)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

		Result result = this.editor.saveName("token-1", "TEST-AAA", "n-1",
				new Name(null, "ru", "Тест Иванович", null, null), REASON);

		assertThat(Answer.of(result).<String>read("$.before.name.fullText")).isEqualTo("Тест Проверкин");
	}

	@Test
	void changedNameKeepsItsOtherFormsAndTellsAboutThem() {
		String forms = """
				{"persons": [{"id": "TEST-AAA", "names": [{"id": "n-1", "type": "http://gedcomx.org/BirthName",
				  "preferred": true, %s "nameForms": [
				    {"lang": "sr", "fullText": "%2$s", "parts": [
				     {"type": "http://gedcomx.org/Given", "value": "%2$s"}]},
				    {"lang": "sr-Latn", "fullText": "Test", "parts": [
				     {"type": "http://gedcomx.org/Given", "value": "Test"}]}, {"fullText": "Teste"}]}]}]}
				""".replace("%s", "%1$s");
		read(PERSON, forms.formatted("", "Тест"));
		write(HttpMethod.POST, PERSON,
				forms.formatted("\"attribution\": {\"changeMessage\": \"Проверка сервера\"},", "Проба"),
				withNoContent());
		read(PERSON, forms.formatted("", "Проба"));

		Result result = this.editor.saveName("token-1", "TEST-AAA", "n-1",
				new Name(null, "sr", "Проба", null, null), REASON);

		assertThat(result.done()).startsWith("Name changed").contains("Test (sr-Latn), Teste.");
	}

	@Test
	void changesOnlyTheLanguageOfName() {
		readCurrent();
		write(HttpMethod.POST, PERSON, """
				{"persons": [{"id": "TEST-AAA", "names": [{"id": "n-1", "type": "http://gedcomx.org/BirthName",
				  "preferred": true, "attribution": {"changeMessage": "Проверка сервера"}, "nameForms": [
				    {"lang": "sr", "fullText": "Тест Проверкин", "parts": [
				     {"type": "http://gedcomx.org/Given", "value": "Тест"},
				     {"type": "http://gedcomx.org/Surname", "value": "Проверкин"}]}]}]}]}
				""", withNoContent());
		read(PERSON, CURRENT.replace("\"ru\"", "\"sr\""));

		Result result = this.editor.saveName("token-1", "TEST-AAA", "n-1", new Name(null, "sr", null, null, null),
				REASON);

		assertThat(result.done()).isEqualTo("Name changed");
		assertThat(Answer.of(result).<String>read("$.before.name.language")).isEqualTo("ru");
	}

	@Test
	void setsSex() {
		write(HttpMethod.POST, PERSON, """
				{"persons": [{"id": "TEST-AAA", "gender": {"type": "http://gedcomx.org/Female",
				  "attribution": {"changeMessage": "Проверка сервера"}}}]}
				""", withNoContent());

		this.editor.setSex("token-1", "TEST-AAA", "Female", REASON);
	}

	@Test
	void deletesFactWithEncodedReasonAndRemembersIt() {
		readCurrent();
		delete(PERSON + "/conclusions/f-1").andRespond(withNoContent());

		assertThat(Answer.of(this.editor.deleteConclusion("token-1", "TEST-AAA", "f-1", REASON))
			.<Map<String, Object>>read("$.before.fact")).containsEntry("type", "Birth").containsEntry("date", "1900");
	}

	@Test
	void refusesToDeleteUnknownConclusion() {
		readCurrent();

		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.editor.deleteConclusion("token-1", "TEST-AAA", "f-404", REASON))
			.satisfies(ex -> assertThat(ex.reason()).isEqualTo(Reason.NOT_FOUND));
	}

	@Test
	void linksParentsWithKindOfRelation() {
		write(HttpMethod.POST, API + "/tree/relationships", """
				{"childAndParentsRelationships": [{
				  "parent1": {"resource": "https://api.familysearch.org/platform/tree/persons/TEST-BBB", "resourceId": "TEST-BBB"},
				  "parent1Facts": [{"type": "http://gedcomx.org/AdoptiveParent"}],
				  "child": {"resource": "https://api.familysearch.org/platform/tree/persons/TEST-AAA", "resourceId": "TEST-AAA"},
				  "attribution": {"changeMessage": "Проверка сервера"}}]}
				""", created("X-Entity-Id", "REL1-AAA"));

		assertThat(
				this.editor.linkParents("token-1", "TEST-AAA", "TEST-BBB", "AdoptiveParent", null, null, REASON).id())
			.isEqualTo("REL1-AAA");
		assertThatIllegalArgumentException()
			.isThrownBy(() -> this.editor.linkParents("token-1", "TEST-AAA", null, null, null, null, REASON));
	}

	@Test
	void linksSpousesAndEditsMarriage() {
		write(HttpMethod.POST, API + "/tree/relationships", """
				{"relationships": [{"type": "http://gedcomx.org/Couple",
				  "person1": {"resource": "https://api.familysearch.org/platform/tree/persons/TEST-AAA", "resourceId": "TEST-AAA"},
				  "person2": {"resource": "https://api.familysearch.org/platform/tree/persons/TEST-BBB", "resourceId": "TEST-BBB"},
				  "facts": [{"type": "http://gedcomx.org/Marriage", "date": {"original": "1935"}}],
				  "attribution": {"changeMessage": "Проверка сервера"}}]}
				""", created("X-Entity-Id", "CPL1-AAA"));
		read(API + "/tree/couple-relationships/CPL1-AAA", """
				{"relationships": [{"id": "CPL1-AAA", "facts": [
				  {"id": "m-1", "type": "http://gedcomx.org/Marriage", "date": {"original": "1935"}}]}]}
				""");
		write(HttpMethod.POST, API + "/tree/couple-relationships/CPL1-AAA", """
				{"relationships": [{"id": "CPL1-AAA", "facts": [{"id": "m-1", "type": "http://gedcomx.org/Marriage",
				  "date": {"original": "1935"}, "place": {"original": "Тула"},
				  "attribution": {"changeMessage": "Проверка сервера"}}]}]}
				""", withNoContent());

		this.editor.linkSpouses("token-1", "TEST-AAA", "TEST-BBB", new Fact(null, "1935", null, null, null), REASON);
		this.editor.saveCoupleFact("token-1", "CPL1-AAA", "m-1", new Fact(null, null, null, "Тула", null), REASON);
	}

	@Test
	void deletesRelationshipsAndPerson() {
		delete(API + "/tree/child-and-parents-relationships/REL1-AAA").andRespond(withNoContent());
		delete(API + "/tree/couple-relationships/CPL1-AAA").andRespond(withNoContent());
		delete(PERSON).andRespond(withNoContent());

		this.editor.deleteRelationship("token-1", "parents", "REL1-AAA", REASON);
		this.editor.deleteRelationship("token-1", "couple", "CPL1-AAA", REASON);
		this.editor.deletePerson("token-1", "TEST-AAA", REASON);
		assertThatIllegalArgumentException()
			.isThrownBy(() -> this.editor.deleteRelationship("token-1", "friends", "CPL1-AAA", REASON));
	}

	private void readSources() {
		read(PERSON + "/sources", """
				{"persons": [{"id": "TEST-AAA", "sources": [
				  {"id": "ref-1", "description": "#SRC1-AAA", "descriptionId": "SRC1-AAA",
				   "tags": [{"resource": "http://gedcomx.org/Name"}, {"conclusionId": "f-3"}]}]}],
				 "sourceDescriptions": [{"id": "SRC1-AAA", "about": "https://example.org/1",
				   "titles": [{"value": "Метрическая книга"}]}]}
				""");
	}

	@Test
	void replacesTagsOfAttachedSourceAndRemembersTheOld() {
		readSources();
		write(HttpMethod.POST, PERSON, """
				{"persons": [{"id": "TEST-AAA", "sources": [{"id": "ref-1",
				  "description": "https://api.familysearch.org/platform/sources/descriptions/SRC1-AAA",
				  "tags": [{"resource": "http://gedcomx.org/Birth"}, {"conclusionId": "f-2"}],
				  "attribution": {"changeMessage": "Проверка сервера"}}]}]}
				""", withNoContent());

		Result result = this.editor.tagSource("token-1", "TEST-AAA", "ref-1", List.of("Birth", "f-2"), REASON);

		assertThat(result.id()).isEqualTo("ref-1");
		assertThat(Answer.of(result).<List<String>>read("$.before.tags")).containsExactly("Name", "f-3");
	}

	@Test
	void refusesToTagSourceThatIsNotAttached() {
		readSources();

		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.editor.tagSource("token-1", "TEST-AAA", "ref-9", List.of("Birth"), REASON))
			.satisfies((ex) -> assertThat(ex.reason()).isEqualTo(Reason.NOT_FOUND));
	}

	@Test
	void namesPossibleTagsInsteadOfSendingUnknownOne() {
		Source source = new Source("Метрическая книга", null, null, null);

		assertThatIllegalArgumentException()
			.isThrownBy(() -> this.editor.tagSource("token-1", "TEST-AAA", "ref-1", List.of("Marriage"), REASON))
			.withMessageContaining("Marriage")
			.withMessageContaining("Christening");
		assertThatIllegalArgumentException()
			.isThrownBy(() -> this.editor.addSource("token-1", "TEST-AAA", source, List.of("Marriage"), REASON));
	}

	@Test
	void repeatedSourceIsNotAddedTwice() {
		readSources();

		Result result = this.editor.addSource("token-1", "TEST-AAA",
				new Source("Метрическая книга", "https://example.org/1", null, null), null, REASON);

		assertThat(result.id()).isEqualTo("SRC1-AAA");
		assertThat(result.done()).contains("Nothing added");
	}

	@Test
	void warnsThatAnotherSourceHasTheSameLink() {
		readSources();
		write(HttpMethod.POST, API + "/sources/descriptions", """
				{"sourceDescriptions": [{"titles": [{"value": "Другая запись"}], "about": "https://example.org/1",
				  "attribution": {"changeMessage": "Проверка сервера"}}]}
				""", created(HttpHeaders.LOCATION, API + "/sources/descriptions/SRC2-AAA"));
		write(HttpMethod.POST, PERSON, """
				{"persons": [{"id": "TEST-AAA", "sources": [
				  {"description": "https://api.familysearch.org/platform/sources/descriptions/SRC2-AAA",
				   "attribution": {"changeMessage": "Проверка сервера"}}]}]}
				""", withNoContent());

		Result result = this.editor.addSource("token-1", "TEST-AAA",
				new Source("Другая запись", "https://example.org/1", null, null), null, REASON);

		assertThat(result.id()).isEqualTo("SRC2-AAA");
		assertThat(result.done()).contains("SRC1-AAA").contains("same link");
	}

	@Test
	void createsSourceThenAttachesIt() {
		String description = API + "/sources/descriptions/SRC1-AAA";
		this.familySearch.expect(requestTo(PERSON + "/sources")).andRespond(withNoContent());
		write(HttpMethod.POST, API + "/sources/descriptions", """
				{"sourceDescriptions": [{"titles": [{"value": "Метрическая книга"}], "about": "https://example.org/1",
				  "citations": [{"value": "ГАТО ф. 3"}], "notes": [{"text": "запись 12"}],
				  "attribution": {"changeMessage": "Проверка сервера"}}]}
				""", created(HttpHeaders.LOCATION, description + "?flag=fsh"));
		write(HttpMethod.POST, PERSON, """
				{"persons": [{"id": "TEST-AAA", "sources": [
				  {"description": "https://api.familysearch.org/platform/sources/descriptions/SRC1-AAA",
				   "tags": [{"resource": "http://gedcomx.org/Name"}, {"resource": "http://gedcomx.org/Birth"}],
				   "attribution": {"changeMessage": "Проверка сервера"}}]}]}
				""", withNoContent());

		Result result = this.editor.addSource("token-1", "TEST-AAA",
				new Source("Метрическая книга", "https://example.org/1", "ГАТО ф. 3", "запись 12"),
				List.of("Name", "Birth"), REASON);

		assertThat(result.id()).isEqualTo("SRC1-AAA");
		assertThat(result.done()).isEqualTo("Source created and attached");
	}

	@Test
	void changesSourceKeepingOtherFieldsAndDetachesIt() {
		read(API + "/sources/descriptions/SRC1-AAA", """
				{"sourceDescriptions": [{"id": "SRC1-AAA", "about": "https://example.org/1",
				  "titles": [{"value": "Старое"}], "citations": [{"value": "ГАТО ф. 3"}]}]}
				""");
		write(HttpMethod.POST, API + "/sources/descriptions/SRC1-AAA", """
				{"sourceDescriptions": [{"id": "SRC1-AAA", "about": "https://example.org/1",
				  "titles": [{"value": "Новое"}], "citations": [{"value": "ГАТО ф. 3"}],
				  "attribution": {"changeMessage": "Проверка сервера"}}]}
				""", withNoContent());
		delete(PERSON + "/source-references/ref-1").andRespond(withNoContent());

		assertThat(Answer
			.of(this.editor.saveSource("token-1", "SRC1-AAA", new Source("Новое", null, null, null), REASON))
			.<String>read("$.before.source.title")).isEqualTo("Старое");
		this.editor.detachSource("token-1", "TEST-AAA", "ref-1", REASON);
	}

	@Test
	void addsChangesAndDeletesNotes() {
		String body = """
				{"persons": [{"id": "TEST-AAA", "notes": [{%s"subject": "Тема", "text": "Текст",
				  "attribution": {"changeMessage": "Проверка сервера"}}]}]}
				""";
		write(HttpMethod.POST, PERSON + "/notes", body.formatted(""),
				created(HttpHeaders.LOCATION, PERSON + "/notes/note-1"));
		readNote("Старый текст");
		write(HttpMethod.POST, PERSON + "/notes/note-1", body.formatted("\"id\": \"note-1\", "), withNoContent());
		readNote("Текст");
		delete(PERSON + "/notes/note-1").andRespond(withNoContent());

		assertThat(this.editor.saveNote("token-1", "TEST-AAA", null, "Тема", "Текст", REASON).id())
			.isEqualTo("note-1");
		assertThat(Answer.of(this.editor.saveNote("token-1", "TEST-AAA", "note-1", "Тема", "Текст", REASON))
			.<String>read("$.before.note.text")).isEqualTo("Старый текст");
		assertThat(Answer.of(this.editor.deleteNote("token-1", "TEST-AAA", "note-1", REASON))
			.<String>read("$.before.note.text")).isEqualTo("Текст");
	}

	@Test
	void refusesToTouchUnknownNote() {
		readNote("Текст");

		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.editor.deleteNote("token-1", "TEST-AAA", "note-404", REASON))
			.satisfies(ex -> assertThat(ex.reason()).isEqualTo(Reason.NOT_FOUND));
	}

	private void readNote(String text) {
		read(PERSON + "/notes", """
				{"persons": [{"id": "TEST-AAA", "notes": [{"id": "note-1", "subject": "Тема", "text": "%s"}]}]}
				""".formatted(text));
	}

	@Test
	void passesOnWhyFamilySearchRejectedTheChange() {
		this.familySearch.expect(requestTo(PERSON))
			.andRespond(withStatus(HttpStatus.BAD_REQUEST).header("Warning", "199 FamilySearch \"Invalid date\""));

		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.editor.setSex("token-1", "TEST-AAA", "Male", REASON))
			.withMessageContaining("Invalid date")
			.satisfies(ex -> assertThat(ex.reason()).isEqualTo(Reason.REJECTED));
	}

	@Test
	void nothingIsWrittenWithoutReasonOrWithDangerousId() {
		assertThatIllegalArgumentException()
			.isThrownBy(() -> this.editor.deletePerson("token-1", "TEST-AAA", " "));
		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.editor.deleteNote("token-1", "TEST-AAA", "../../TEST-BBB", REASON));
	}

	@Test
	void linksOnlyPeopleWithIds() {
		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.editor.linkParents("token-1", null, "TEST-BBB", null, null, null, REASON))
			.satisfies(ex -> assertThat(ex.reason()).isEqualTo(Reason.NOT_FOUND));
		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.editor.linkSpouses("token-1", "TEST-AAA", null, null, REASON))
			.satisfies(ex -> assertThat(ex.reason()).isEqualTo(Reason.NOT_FOUND));
	}

	private void readCurrent() {
		read(PERSON, CURRENT);
	}

	private void read(String url, String body) {
		this.familySearch.expect(requestTo(url))
			.andExpect(method(HttpMethod.GET))
			.andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
	}

	private void write(HttpMethod method, String url, String body, ResponseCreator response) {
		this.familySearch.expect(requestTo(url))
			.andExpect(method(method))
			.andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer token-1"))
			.andExpect(header(HttpHeaders.CONTENT_TYPE, "application/x-fs-v1+json"))
			.andExpect(content().json(body, org.springframework.test.json.JsonCompareMode.STRICT))
			.andRespond(response);
	}

	private ResponseActions delete(String url) {
		return this.familySearch.expect(requestTo(url))
			.andExpect(method(HttpMethod.DELETE))
			.andExpect(header("X-Reason", ENCODED_REASON));
	}

	private static ResponseCreator created(String header, String value) {
		return withStatus(HttpStatus.CREATED).header(header, value);
	}

}
