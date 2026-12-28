package io.github.nixel2007.familysearch.client;

import java.util.List;

import io.github.nixel2007.familysearch.client.GedcomxDocument.Name;
import io.github.nixel2007.familysearch.client.GedcomxDocument.NameForm;
import io.github.nixel2007.familysearch.client.GedcomxDocument.NamePart;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Person;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class MatchExampleTests {

	@ParameterizedTest
	@CsvSource({ "Тимофей Егорович, Грызлов, Timofey Yegorovich Gryzlov", "Ирина, Щербакова, Irina Shcherbakova",
			"Агафья, Ёгинова, Agafya Yeginova", "Мефодій, Ѳедоровъ, Mefodiy Fedorov",
			"Матвѣй, Алексѣевъ, Matvey Alekseyev" })
	void addsLatinFormToRussianName(String given, String surname, String latin) {
		assertThat(forms(given, surname)).extracting(NameForm::fullText).containsExactly(given + " " + surname, latin);
	}

	@Test
	void splitsLatinFormIntoTheSameParts() {
		assertThat(forms("Иван", "Грызлов").getLast().parts()).containsExactly(
				new NamePart("http://gedcomx.org/Given", "Ivan", null),
				new NamePart("http://gedcomx.org/Surname", "Gryzlov", null));
	}

	@ParameterizedTest
	@CsvSource({ "John, Miller", "José, Díaz" })
	void leavesLatinNameAsItIs(String given, String surname) {
		assertThat(forms(given, surname)).extracting(NameForm::fullText).containsExactly(given + " " + surname);
	}

	private static List<NameForm> forms(String given, String surname) {
		Name name = new Name("http://gedcomx.org/BirthName", true, List.of(NameForm.of("ru", given, surname)), null);
		Person person = Person.create(false, null, name, List.of(), null);
		return MatchExample.of(person).persons().getFirst().names().getFirst().nameForms();
	}

}
