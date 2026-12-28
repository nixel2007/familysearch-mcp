package io.github.nixel2007.familysearch.client;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import io.github.nixel2007.familysearch.client.FamilySearchSite.NameFields;
import io.github.nixel2007.familysearch.client.FamilySearchSite.Transliteration;
import io.github.nixel2007.familysearch.client.FamilySearchSite.TransliterationRequest;
import io.github.nixel2007.familysearch.client.GedcomxDocument.NameForm;
import io.github.nixel2007.familysearch.client.GedcomxDocument.NamePart;

import org.springframework.util.StringUtils;

import static io.github.nixel2007.familysearch.client.FamilySearchHttp.bearer;
import static io.github.nixel2007.familysearch.client.GedcomxDocument.GEDCOMX;

/**
 * Writes names in Latin letters the way the site's own form does, so that names entered
 * here and there are spelled alike.
 */
class LatinForms {

	/**
	 * All the languages the site can transliterate. It refuses any other.
	 */
	private static final Map<String, String> TRANSLITERATIONS = Map.of("ru", "cyrillic-russian", "uk",
			"cyrillic-ukrainian", "mn", "cyrillic-mongolian");

	/**
	 * The site leaves letters it does not know, such as those of old church books, as they
	 * are.
	 */
	private static final Pattern NOT_LATIN = Pattern.compile("[\\p{L}&&[^\\p{IsLatin}]]");

	private final FamilySearchHttp http;

	LatinForms(FamilySearchHttp http) {
		this.http = http;
	}

	static boolean isPossible(String language) {
		return !NameLanguage.usesLatinLetters(language)
				&& TRANSLITERATIONS.containsKey(NameLanguage.code(language));
	}

	/**
	 * A name is worth saving without a Latin form too, so a failure here is not an error.
	 */
	Optional<NameForm> of(String token, NameForm form) {
		TransliterationRequest request = new TransliterationRequest(
				new NameFields(form.part("Prefix"), form.part("Given"), form.part("Surname"), form.part("Suffix")),
				TRANSLITERATIONS.get(NameLanguage.code(form.lang())));
		try {
			Transliteration answer = this.http.read("transliteration", Transliteration.NONE,
					() -> this.http.site().transliterate(bearer(token), request));
			return Optional.ofNullable(answer.data())
				.map(Transliteration.Data::generated)
				.map((name) -> NameForm.of(NameLanguage.inLatinLetters(form.lang()), parts(name)))
				.filter((latin) -> latin.parts().size() == form.parts().size())
				.filter((latin) -> !NOT_LATIN.matcher(latin.fullText()).find());
		}
		catch (FamilySearchException ex) {
			return Optional.empty();
		}
	}

	private static List<NamePart> parts(NameFields name) {
		return Stream
			.of(part("Prefix", name.title()), part("Given", name.firstName()), part("Surname", name.lastName()),
					part("Suffix", name.suffix()))
			.flatMap(Optional::stream)
			.toList();
	}

	private static Optional<NamePart> part(String type, String value) {
		return StringUtils.hasText(value) ? Optional.of(new NamePart(GEDCOMX + type, value, null)) : Optional.empty();
	}

}
