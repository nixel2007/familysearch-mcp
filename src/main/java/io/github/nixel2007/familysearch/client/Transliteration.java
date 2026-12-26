package io.github.nixel2007.familysearch.client;

/**
 * Writes Russian text in Latin letters, for places that cannot carry Cyrillic.
 */
final class Transliteration {

	private static final String CYRILLIC = "абвгдеёжзийклмнопрстуфхцчшщъыьэюя";

	private static final String[] LATIN = { "a", "b", "v", "g", "d", "e", "e", "zh", "z", "i", "y", "k", "l", "m", "n",
			"o", "p", "r", "s", "t", "u", "f", "kh", "ts", "ch", "sh", "shch", "", "y", "", "e", "yu", "ya" };

	private Transliteration() {
	}

	static String toAscii(String text) {
		StringBuilder result = new StringBuilder();
		for (char symbol : text.toCharArray()) {
			int index = CYRILLIC.indexOf(Character.toLowerCase(symbol));
			if (index >= 0) {
				String latin = LATIN[index];
				boolean capital = Character.isUpperCase(symbol) && !latin.isEmpty();
				result.append(capital ? Character.toUpperCase(latin.charAt(0)) + latin.substring(1) : latin);
			}
			else if (symbol >= ' ' && symbol < 127) {
				result.append(symbol);
			}
			else {
				result.append(switch (symbol) {
					case '«', '»', '“', '”', '„' -> '"';
					case '–', '—' -> '-';
					case '№' -> 'N';
					default -> ' ';
				});
			}
		}
		return result.toString().strip();
	}

}
