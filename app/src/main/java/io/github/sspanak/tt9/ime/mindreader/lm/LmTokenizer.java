package io.github.sspanak.tt9.ime.mindreader.lm;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

/**
 * Converts the text before the cursor to the last few token IDs a NextWordModel understands. The
 * rules are the same as in scripts/lm/prep.py. If you change one of them, change the other, too.
 * <p>
 * Sentence ends (.!?…:; new lines and emoji) are the start of a new sentence. Commas, ¿, ¡ and
 * numbers are part of the context, because they say a lot about the next word ("¿" + "qué" vs.
 * "que"). All other punctuation is ignored. An unknown word makes everything before it useless.
 * <p>
 * Pure Java, no Android dependencies.
 */
public class LmTokenizer {
	static final int NO_COST = -1;


	/**
	 * @param text        the text before the cursor
	 * @param isWholeText false, when "text" could begin in the middle of a sentence or a word, because
	 *                    there is more of it before that
	 * @return up to NextWordModel.MAX_CONTEXT token IDs, the most recent one is last
	 */
	public static int[] getContext(NextWordModel model, String text, boolean isWholeText) {
		return tokenize(model, text, isWholeText, null);
	}


	/**
	 * TT9 Plus: how well the model explains every word of the text, see LanguageMix. For the same text,
	 * the number of words is the same with all models. The cost of proper names is NO_COST, because they
	 * are the same in all languages.
	 */
	static List<Integer> getWordCosts(NextWordModel model, String text, boolean isWholeText) {
		final ArrayList<Integer> costs = new ArrayList<>();
		tokenize(model, text, isWholeText, costs);
		return costs;
	}


	private static int[] tokenize(NextWordModel model, String text, boolean isWholeText, List<Integer> costs) {
		final History history = new History();
		if (text == null) {
			return history.toArray();
		}

		if (!Normalizer.isNormalized(text, Normalizer.Form.NFC)) {
			text = Normalizer.normalize(text, Normalizer.Form.NFC);
		}

		final int length = text.length();
		int i = 0;

		if (isWholeText) {
			history.startSentence();
		} else {
			// skip the first word, only the end of it could be visible
			while (i < length && !Character.isWhitespace(text.charAt(i))) i++;
		}

		while (i < length) {
			final int start = i;
			final int cp = text.codePointAt(i);
			i += Character.charCount(cp);

			if (Character.isLetter(cp)) {
				i = findEndOfWord(text, start);
				final String word = text.substring(start, i).replace('’', '\'').replace('‘', '\'');
				final int id = model.getContextId(word);
				if (costs != null) {
					costs.add(id == NextWordModel.NAME ? NO_COST : model.getCost(history.toArray(), id));
				}
				if (id == NextWordModel.UNKNOWN) {
					history.clear();
				} else {
					history.add(id);
				}
			} else if (Character.isDigit(cp)) {
				while (i < length && (Character.isLetterOrDigit(text.charAt(i)) || text.charAt(i) == '_' || isNumberSeparator(text, i))) i++;
				history.add(NextWordModel.NUMBER);
			} else if (cp == ',') {
				history.add(NextWordModel.COMMA);
			} else if (cp == '¿' || cp == '¡') {
				if (!history.isStartOfSentence()) {
					history.startSentence();
				}
				history.add(cp == '¿' ? NextWordModel.OPEN_QUESTION : NextWordModel.OPEN_EXCLAMATION);
			} else if (cp == '.' || cp == '!' || cp == '?' || cp == '…' || cp == ':' || cp == ';' || cp == '\n' || (cp > 0x2100 && !Character.isWhitespace(cp))) {
				history.startSentence();
			}
		}

		return history.toArray();
	}


	/**
	 * Removes the word that touches the cursor, because this is the one being typed at the moment.
	 */
	public static String removeCurrentWord(String text) {
		int end = text.length();
		while (end > 0 && (isWordChar(text.charAt(end - 1)) || isJoiner(text.charAt(end - 1)))) end--;
		return text.substring(0, end);
	}


	private static int findEndOfWord(String text, int start) {
		final int length = text.length();
		int i = start;
		while (i < length && (isWordChar(text.charAt(i)) || (isJoiner(text.charAt(i)) && i + 1 < length && isWordChar(text.charAt(i + 1))))) i++;
		// letters outside the BMP: just consume the character
		return i == start ? start + Character.charCount(text.codePointAt(start)) : i;
	}


	private static boolean isWordChar(char c) {
		return Character.isLetter(c);
	}


	private static boolean isJoiner(char c) {
		return c == '\'' || c == '’' || c == '‘' || c == '-';
	}


	private static boolean isNumberSeparator(String text, int i) {
		final char c = text.charAt(i);
		return (c == '.' || c == ',' || c == ':') && i + 1 < text.length() && Character.isDigit(text.charAt(i + 1));
	}


	private static class History {
		private final int[] ids = new int[NextWordModel.MAX_CONTEXT];
		private int size = 0;

		void clear() {
			size = 0;
		}

		void startSentence() {
			ids[0] = NextWordModel.START_OF_SENTENCE;
			size = 1;
		}

		boolean isStartOfSentence() {
			if (size == 0 || ids[0] != NextWordModel.START_OF_SENTENCE) {
				return false;
			}
			for (int i = 1; i < size; i++) {
				if (ids[i] != NextWordModel.OPEN_QUESTION && ids[i] != NextWordModel.OPEN_EXCLAMATION) {
					return false;
				}
			}
			return true;
		}

		void add(int id) {
			if (size == ids.length) {
				System.arraycopy(ids, 1, ids, 0, size - 1);
				size--;
			}
			ids[size++] = id;
		}

		int[] toArray() {
			final int[] result = new int[size];
			System.arraycopy(ids, 0, result, 0, size);
			return result;
		}
	}
}
