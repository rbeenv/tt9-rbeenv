package io.github.sspanak.tt9.ime.mindreader.lm;

import java.text.Normalizer;

/**
 * TT9 Plus: finds the words that begin with the letters typed on the QWERTY keyboard. A letter without
 * an accent also matches the ones that have it ("cancion" matches "canción", "manana" matches "mañana"),
 * but not the other way around. Apostrophes may be skipped ("dont" matches "don't").
 * <p>
 * Pure Java, no Android dependencies.
 */
public class PrefixMatcher {
	private static final char[] BASE_LETTERS = new char[0x250];
	static {
		for (char c = 0; c < BASE_LETTERS.length; c++) {
			final char lower = Character.toLowerCase(c);
			final char base = Normalizer.normalize(String.valueOf(lower), Normalizer.Form.NFD).charAt(0);
			BASE_LETTERS[c] = Character.isLetter(base) ? base : lower;
		}
	}


	private static char getBaseLetter(char c) {
		return c < BASE_LETTERS.length ? BASE_LETTERS[c] : Character.toLowerCase(c);
	}


	private static boolean isApostrophe(char c) {
		return c == '\'' || c == '’';
	}


	public static boolean matches(String word, String prefix) {
		return getEnd(word, prefix) >= 0;
	}


	/**
	 * Whether the word has the same letters as the typed ones, and nothing more after them.
	 */
	static boolean isWhole(String word, String typed) {
		return getEnd(word, typed) == word.length();
	}


	/**
	 * The position in the word after the last letter of the prefix, or -1 if it does not match.
	 */
	private static int getEnd(String word, String prefix) {
		int w = 0;
		for (int p = 0; p < prefix.length(); p++, w++) {
			final char typed = Character.toLowerCase(prefix.charAt(p));
			if (w > 0 && w < word.length() && isApostrophe(word.charAt(w)) && !isApostrophe(typed)) {
				w++;
			}
			if (w >= word.length()) {
				return -1;
			}

			final char letter = word.charAt(w);
			if (typed != Character.toLowerCase(letter) && typed != getBaseLetter(letter)) {
				return -1;
			}
		}

		return w;
	}
}
