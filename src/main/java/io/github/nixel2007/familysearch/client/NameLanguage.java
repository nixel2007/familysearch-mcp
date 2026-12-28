package io.github.nixel2007.familysearch.client;

import java.util.Locale;

import com.ibm.icu.util.ULocale;

/**
 * Language tags of names. The same name in Latin letters has the tag of the language with
 * {@code -Latn} after it.
 */
final class NameLanguage {

	private static final String LATIN = "Latn";

	private NameLanguage() {
	}

	static boolean isLatinForm(String tag) {
		return tag != null && tag.toLowerCase(Locale.ROOT).endsWith("-latn");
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
		return ULocale.forLanguageTag(tag).getLanguage();
	}

}
