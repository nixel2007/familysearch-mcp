package io.github.nixel2007.familysearch.client;

import java.util.Locale;

import com.ibm.icu.util.ULocale;

/**
 * Language tags of names. The same name in Latin letters has the tag of the language with
 * {@code -Latn} after it.
 */
final class NameLanguage {

	private static final String LATIN = "Latn";

	private static final String UNKNOWN = "und";

	private NameLanguage() {
	}

	/**
	 * Whether the first tag is of the Latin form of a name in the second language.
	 */
	static boolean isLatinFormOf(String tag, String language) {
		return tag != null && tag.toLowerCase(Locale.ROOT).endsWith("-latn") && code(tag).equals(code(language));
	}

	/**
	 * The case of a tag means nothing, and no language is the same as an unknown one.
	 */
	static boolean same(String first, String second) {
		return normalized(first).equals(normalized(second));
	}

	private static String normalized(String tag) {
		return (tag != null) ? tag.toLowerCase(Locale.ROOT) : UNKNOWN;
	}

	/**
	 * Whether names in this language are written in Latin letters anyway.
	 */
	static boolean usesLatinLetters(String tag) {
		return LATIN.equals(ULocale.addLikelySubtags(ULocale.forLanguageTag(tag)).getScript());
	}

	static String inLatinLetters(String tag) {
		return code(tag) + "-" + LATIN;
	}

	/**
	 * The language alone, without a script or a country.
	 */
	static String code(String tag) {
		String code = (tag != null) ? ULocale.forLanguageTag(tag).getLanguage() : "";
		return code.isEmpty() ? UNKNOWN : code;
	}

}
