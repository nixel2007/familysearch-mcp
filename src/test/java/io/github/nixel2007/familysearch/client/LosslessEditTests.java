package io.github.nixel2007.familysearch.client;

import io.github.nixel2007.familysearch.client.EditView.Fact;
import io.github.nixel2007.familysearch.client.EditView.Name;
import io.github.nixel2007.familysearch.client.EditView.NewPerson;
import io.github.nixel2007.familysearch.client.EditView.Result;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * FamilySearch replaces a changed name or fact as a whole, so an edit has to send back
 * everything that was there.
 */
class LosslessEditTests {

	private static final String TOKEN = "token-1";

	private static final String ID = "TEST-AAA";

	private static final String REASON = "r";

	private static final String PERSON = "https://api.familysearch.org/platform/tree/persons/" + ID;

	private static final String TRANSLITERATION = "https://www.familysearch.org/service/tree/tree-data/authorities/transliteration";

	private static final String COUNT = """
			{"lang": "ru", "fullText": "Граф Тест %1$s младший", "parts": [
			  {"type": "http://gedcomx.org/Prefix", "value": "Граф"},
			  {"type": "http://gedcomx.org/Given", "value": "Тест", "fields": [{"values": ["x"]}]},
			  {"type": "http://gedcomx.org/Surname", "value": "%1$s"},
			  {"type": "http://gedcomx.org/Suffix", "value": "младший"}],
			 "nameFormInfo": [{"order": "http://familysearch.org/v1/Eurotypic"}]}""";

	private static final String COUNT_IN_LATIN = """
			{"lang": "%2$s", "fullText": "Count Test %1$s Jr", "parts": [
			  {"type": "http://gedcomx.org/Prefix", "value": "Count"},
			  {"type": "http://gedcomx.org/Given", "value": "Test"},
			  {"type": "http://gedcomx.org/Surname", "value": "%1$s"},
			  {"type": "http://gedcomx.org/Suffix", "value": "Jr"}],
			 "nameFormInfo": [{"order": "http://familysearch.org/v1/Eurotypic"}]}""";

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
	void changedSurnameLeavesTheRestOfTheNameAndUpdatesItsLatinForm() {
		read(count("Старый", "Staryy"));
		transliterate("Тест", "Новый", "Граф", "младший", "Test", "Novyy");
		writeName(count("Новый", "Novyy"));
		read(count("Новый", "Novyy"));

		Result result = this.editor.saveName(TOKEN, ID, "n-1", new Name(null, "ru", null, "Новый", null), REASON);

		assertThat(result.done()).startsWith("Name changed").contains("Count Test Novyy Jr").doesNotContain("stay");
		assertThat(Answer.of(result).<String>read("$.before.name.surnameLatin")).isEqualTo("Staryy");
		assertThat(Answer.of(result).<String>read("$.before.name.givenLatin")).isEqualTo("Test");
	}

	@Test
	void latinFormGivenByTheCallerIsNotMadeUp() {
		read(count("Старый", "Staryy"));
		writeName(count("Новый", "Nowy"));
		read(count("Новый", "Nowy"));

		this.editor.saveName(TOKEN, ID, "n-1", new Name(null, "ru", null, "Новый", null, "Nowy", null), REASON);
	}

	@Test
	void addsLatinFormToExistingNameWithoutTouchingTheName() {
		String before = simple("sr", "Тест", "Проверић");
		String after = before + ", " + simple("sr-Latn", "Test", "Proverić");
		read(before);
		writeName(after);
		read(after);

		Result result = this.editor.saveName(TOKEN, ID, "n-1",
				new Name(null, "sr", null, null, "Test", "Proverić", null), REASON);

		assertThat(result.done()).startsWith("Name changed");
	}

	@Test
	void emptyTextRemovesTheLatinForm() {
		String before = simple("ru", "Тест", "Проверкин");
		read(before + ", " + simple("ru-Latn", "Test", "Proverkin"));
		writeName(before);
		read(before);

		this.editor.saveName(TOKEN, ID, "n-1", new Name(null, "ru", null, null, "", "", null), REASON);
	}

	@Test
	void latinFormFollowsTheLanguageOfTheName() {
		read(simple("en", "Тест", "Проверкин") + ", " + simple("en-Latn", "Test", "Proverkin"));
		String after = simple("ru", "Тест", "Проверкин") + ", " + simple("ru-Latn", "Test", "Proverkin");
		writeName(after);
		read(after);

		assertThat(this.editor.saveName(TOKEN, ID, "n-1", new Name(null, "ru", null, null, null), REASON).done())
			.isEqualTo("Name changed");
	}

	/**
	 * The site has a Latin form of its own for every language.
	 */
	@Test
	void latinFormOfAnotherLanguageIsNotTouched() {
		String english = simple("en-Latn", "Testy", "Oldman");
		read(simple("ru", "Тест", "Старый") + ", " + english + ", " + simple("ru-Latn", "Test", "Staryy"));
		transliterate("Тест", "Новый", null, null, "Test", "Novyy");
		String after = simple("ru", "Тест", "Новый") + ", " + english + ", " + simple("ru-Latn", "Test", "Novyy");
		writeName(after);
		read(after);

		Result result = this.editor.saveName(TOKEN, ID, "n-1", new Name(null, "ru", null, "Новый", null), REASON);

		assertThat(result.done()).contains("In Latin letters: Test Novyy (ru-Latn)").contains("Testy Oldman (en-Latn)");
		assertThat(Answer.of(result).<String>read("$.before.name.surnameLatin")).isEqualTo("Staryy");
	}

	@Test
	void correctedLanguageFindsTheLatinFormThatIsAlreadyThere() {
		String latin = simple("ru-Latn", "Test", "Proverkin");
		read(simple("en", "Тест", "Проверкин") + ", " + latin);
		writeName(simple("ru", "Тест", "Проверкин") + ", " + latin.replace("Proverkin", "Proverkine"));
		read(simple("ru", "Тест", "Проверкин") + ", " + latin.replace("Proverkin", "Proverkine"));

		this.editor.saveName(TOKEN, ID, "n-1", new Name(null, "ru", null, null, null, "Proverkine", null), REASON);
	}

	@Test
	void repeatedNameWithNewLatinFormSaysHowToSaveIt() {
		read(simple("ru", "Тест", "Проверкин"));
		read(simple("ru", "Тест", "Проверкин") + ", " + simple("ru-Latn", "Test", "Proverkin"));
		Name withLatin = new Name("BirthName", "ru", "Тест", "Проверкин", "Test", "Proverkin", null);

		Result notSaved = this.editor.saveName(TOKEN, ID, null, withLatin, REASON);
		Result sameAsThere = this.editor.saveName(TOKEN, ID, null, withLatin, REASON);

		assertThat(notSaved.id()).isEqualTo("n-1");
		assertThat(notSaved.done()).contains("Nothing added").contains("nameId");
		assertThat(sameAsThere.done()).isEqualTo("Nothing added, the same name is there already");
	}

	@Test
	void tellsThatFamilySearchDidNotKeepTheLanguage() {
		read(simple("ru", "Тест", "Проверкин"));
		writeName(simple("sr", "Тест", "Проверкин"));
		read(simple("ru", "Тест", "Проверкин"));

		assertThat(this.editor.saveName(TOKEN, ID, "n-1", new Name(null, "sr", null, null, null), REASON).done())
			.contains("did not keep")
			.contains("(sr)");
	}

	@ParameterizedTest
	@CsvSource({ "ru, ru-Latn", "ru-RU, ru-Latn", "und-Cyrl, und-Latn" })
	void latinFormHasTheLanguageOfTheName(String language, String latin) {
		assertThat(NameLanguage.inLatinLetters(language)).isEqualTo(latin);
	}

	@Test
	void latinFormIsLeftAloneAndNamedWhenThereIsNothingToMakeItWith() {
		read(simple("sr", "Тест", "Стари") + ", " + simple("sr-Latn", "Test", "Stari"));
		String after = simple("sr", "Тест", "Нови") + ", " + simple("sr-Latn", "Test", "Stari");
		writeName(after);
		read(after);

		Result result = this.editor.saveName(TOKEN, ID, "n-1", new Name(null, "sr", null, "Нови", null), REASON);

		assertThat(result.done()).contains("Test Stari (sr-Latn)").contains("surnameLatin");
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			200 | {"data": {"generated": {"firstName": "Test", "lastName": "Novѣ"}}}
			200 | {"data": {"generated": null}}
			400 | {}
			500 | {}
			""")
	void nameIsSavedEvenIfTheSiteCannotTransliterateIt(int status, String response) {
		read(simple("ru", "Тест", "Старый"));
		this.familySearch.expect(requestTo(TRANSLITERATION))
			.andRespond(withStatus(HttpStatus.valueOf(status)).contentType(MediaType.APPLICATION_JSON).body(response));
		writeName(simple("ru", "Тест", "Новѣ"));
		read(simple("ru", "Тест", "Новѣ"));

		Result result = this.editor.saveName(TOKEN, ID, "n-1", new Name(null, "ru", null, "Новѣ", null), REASON);

		assertThat(result.done()).startsWith("Name changed").contains("no Latin form");
	}

	@Test
	void newNameAndNewPersonGetLatinFormLikeOnTheSite() {
		String forms = simple("ru", "Тест", "Проверкин") + ", " + simple("ru-Latn", "Test", "Proverkin");
		read("");
		transliterate("Тест", "Проверкин", null, null, "Test", "Proverkin");
		write(PERSON, """
				{"persons": [{"id": "TEST-AAA", "names": [{"type": "http://gedcomx.org/BirthName",
				  "attribution": {"changeMessage": "r"}, "nameForms": [%s]}]}]}
				""".formatted(forms), created());
		transliterate("Тест", "Проверкин", null, null, "Test", "Proverkin");
		write("https://api.familysearch.org/platform/tree/persons", """
				{"persons": [{"living": true, "gender": {"type": "http://gedcomx.org/Male"},
				  "attribution": {"changeMessage": "r"},
				  "names": [{"type": "http://gedcomx.org/BirthName", "preferred": true, "nameForms": [%s]}]}]}
				""".formatted(forms), created());

		assertThat(this.editor
			.saveName(TOKEN, ID, null, new Name("BirthName", "ru", "Тест", "Проверкин", null), REASON)
			.done()).startsWith("Name added").contains("Test Proverkin");
		assertThat(this.editor
			.createPerson(TOKEN, new NewPerson("ru", "Тест", "Проверкин", "Male", true, null, null), false, REASON)
			.done()).startsWith("Person created").contains("Test Proverkin");
	}

	@Test
	void refusesLatinFormOfNameThatIsInLatinLettersItself() {
		assertThatIllegalArgumentException()
			.isThrownBy(() -> this.editor.saveName(TOKEN, ID, null,
					new Name("BirthName", "en", "John", "Miller", "John", null, null), REASON))
			.withMessageContaining("en");
	}

	@Test
	void tellsWhatFamilySearchDidNotKeep() {
		read(simple("sr", "Тест", "Стари"));
		writeName(simple("sr", "Тест", "Нови"));
		read(simple("sr", "Тест", "Стари"));

		Result result = this.editor.saveName(TOKEN, ID, "n-1", new Name(null, "sr", null, "Нови", null), REASON);

		assertThat(result.done()).contains("did not keep").contains("Тест Нови");
	}

	/**
	 * Without the qualifier FamilySearch takes a custom fact, such as an estate, for an
	 * event.
	 */
	@Test
	void changedFactKeepsWhatThisServerDoesNotKnow() {
		String fact = """
				{"id": "f-1", "type": "data:,X", "value": "%s", %s
				 "date": {"original": "1900", "formal": "+1900", "normalized": [{"lang": "ru", "value": "1900 г."}]},
				 "place": {"original": "Тула", "description": "#77", "normalized": [{"lang": "ru", "value": "Тула, Россия"}]},
				 "qualifiers": [{"name": "http://familysearch.org/v1/Event", "value": "false"}]}""";
		readPerson("\"facts\": [" + fact.formatted("крестьяне", "") + "]");
		write(PERSON, "{\"persons\": [{\"id\": \"TEST-AAA\", \"facts\": ["
				+ fact.formatted("мещане", "\"attribution\": {\"changeMessage\": \"r\"},") + "]}]}", withNoContent());

		this.editor.saveFact(TOKEN, ID, "f-1", new Fact(null, null, null, null, "мещане"), REASON);
	}

	private static String count(String surname, String latin) {
		return COUNT.formatted(surname) + ", " + COUNT_IN_LATIN.formatted(latin, "ru-Latn");
	}

	private static String simple(String language, String given, String surname) {
		return """
				{"lang": "%s", "fullText": "%2$s %3$s", "parts": [
				  {"type": "http://gedcomx.org/Given", "value": "%2$s"},
				  {"type": "http://gedcomx.org/Surname", "value": "%3$s"}]}""".replace("%s", "%1$s")
			.formatted(language, given, surname);
	}

	private void read(String nameForms) {
		readPerson("""
				"names": [{"id": "n-1", "type": "http://gedcomx.org/BirthName", "preferred": true,
				  "attribution": {"contributor": {"resourceId": "someone"}}, "nameForms": [%s]}]""".formatted(nameForms));
	}

	private void readPerson(String fields) {
		this.familySearch.expect(requestTo(PERSON))
			.andExpect(method(HttpMethod.GET))
			.andRespond(withSuccess("{\"persons\": [{\"id\": \"TEST-AAA\", " + fields + "}]}",
					MediaType.APPLICATION_JSON));
	}

	private void writeName(String nameForms) {
		write(PERSON, """
				{"persons": [{"id": "TEST-AAA", "names": [{"id": "n-1", "type": "http://gedcomx.org/BirthName",
				  "preferred": true, "attribution": {"changeMessage": "r"}, "nameForms": [%s]}]}]}
				""".formatted(nameForms), withNoContent());
	}

	private void write(String address, String body, ResponseCreator response) {
		this.familySearch.expect(requestTo(address))
			.andExpect(method(HttpMethod.POST))
			.andExpect(content().json(body, JsonCompareMode.STRICT))
			.andRespond(response);
	}

	private static ResponseCreator created() {
		return withStatus(HttpStatus.CREATED).header("X-Entity-Id", "n-9");
	}

	private void transliterate(String given, String surname, String title, String suffix, String givenLatin,
			String surnameLatin) {
		String more = (title != null) ? ", \"title\": \"%s\", \"suffix\": \"%s\"".formatted(title, suffix) : "";
		String moreLatin = (title != null) ? ", \"title\": \"Graf\", \"suffix\": \"Mladshii\"" : "";
		this.familySearch.expect(requestTo(TRANSLITERATION))
			.andExpect(method(HttpMethod.POST))
			.andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
			.andExpect(content().json("""
					{"original": {"firstName": "%s", "lastName": "%s"%s}, "requestedTransliteration": "cyrillic-russian"}
					""".formatted(given, surname, more), JsonCompareMode.STRICT))
			.andRespond(withSuccess("""
					{"data": {"generated": {"firstName": "%s", "lastName": "%s"%s}}, "status": "OK"}
					""".formatted(givenLatin, surnameLatin, moreLatin), MediaType.APPLICATION_JSON));
	}

}
