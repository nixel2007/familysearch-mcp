package io.github.nixel2007.familysearch.client;

import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.ibm.icu.text.Transliterator;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Name;
import io.github.nixel2007.familysearch.client.GedcomxDocument.NameForm;
import io.github.nixel2007.familysearch.client.GedcomxDocument.NamePart;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Person;

/**
 * Describes someone who is not in the tree yet, to ask who there is like them. The main
 * source description points to the person in question.
 */
record MatchExample(String description, List<MainSource> sourceDescriptions, List<Person> persons) {

	private static final String PERSON_ID = "example";

	private static final Pattern CYRILLIC = Pattern.compile("\\p{IsCyrillic}");

	/**
	 * Church books use letters that modern Russian does not have, so those come first. The
	 * last step removes the marks that stand for soft and hard signs.
	 */
	private static final Transliterator LATIN = Transliterator.createFromRules("Russian-name-Latin", """
			Ѣ > Е; ѣ > е; Ѳ > Ф; ѳ > ф; І > И; і > и; Ѵ > И; ѵ > и;
			::Russian-Latin/BGN;
			::Any-Latin;
			::Latin-ASCII;
			::[\\'\\"\\`] Remove;
			""", Transliterator.FORWARD);

	static MatchExample of(Person person) {
		List<Name> names = person.names().stream().map(MatchExample::withLatinForm).toList();
		return new MatchExample("#main", List.of(new MainSource("main", "#" + PERSON_ID)), List
			.of(new Person(PERSON_ID, null, null, person.gender(), names, person.facts(), null, null, null, null)));
	}

	/**
	 * FamilySearch finds nobody by a Russian name alone, so it gets a Latin form too. The
	 * form is only for the search and never gets into the tree.
	 */
	private static Name withLatinForm(Name name) {
		List<NameForm> forms = name.nameForms()
			.stream()
			.flatMap((form) -> CYRILLIC.matcher(form.fullText()).find() ? Stream.of(form, latin(form))
					: Stream.of(form))
			.toList();
		return new Name(name.id(), name.type(), name.preferred(), forms, name.attribution());
	}

	private static NameForm latin(NameForm form) {
		List<NamePart> parts = form.parts()
			.stream()
			.map((part) -> new NamePart(part.type(), LATIN.transliterate(part.value())))
			.toList();
		String fullText = parts.stream().map(NamePart::value).collect(Collectors.joining(" "));
		return new NameForm(null, fullText, parts);
	}

	record MainSource(String id, String about) {
	}

}
