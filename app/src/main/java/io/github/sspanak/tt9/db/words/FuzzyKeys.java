package io.github.sspanak.tt9.db.words;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * FuzzyKeys
 * Tolerates one mistyped key on the 3x4 keypad, the way TouchPal used to. Besides the words for
 * the typed sequence, we look at every sequence where exactly one letter key is replaced by one
 * of its neighbours on the keypad. A word found that way is shown only when it is clearly more
 * common than what was literally typed (or when the typed keys give nothing at all).
 * <p>
 *   1 2 3
 *   4 5 6
 *   7 8 9
 *   * 0 #
 * <p>
 * Only the letter keys (2-9) take part. Sequences that contain punctuation (1) or space (0) are
 * left alone, so the original punctuation and word-breaking logic keeps working.
 * <p>
 * Pure Java, no Android dependencies, so it can be unit tested on its own.
 */
public class FuzzyKeys {
	public static final int MIN_SEQUENCE_LENGTH = 3;
	public static final int MAX_FUZZY_SUGGESTIONS = 6;

	/**
	 * Dictionary frequencies are on a logarithmic 0-255 scale. A word reached through a mistyped key
	 * is ranked as if it were this much less frequent, so it only beats an exact match when it is
	 * much more common (e.g. "como" 192 beats "bolo" 85).
	 * Tuned on the Spanish dictionary, see the simulation in the fork's README.
	 */
	public static final int FUZZY_PENALTY = 45;

	/**
	 * A diagonal neighbour is a less likely slip than a horizontal or vertical one, so a word reached
	 * through it is ranked as if it were this much less frequent, on top of FUZZY_PENALTY.
	 */
	public static final int DIAGONAL_EXTRA_PENALTY = 25;

	// horizontal and vertical neighbours
	private static final String[] NEIGHBOURS = {
		"",     // 0
		"",     // 1
		"35",   // 2
		"26",   // 3
		"57",   // 4
		"2468", // 5
		"359",  // 6
		"48",   // 7
		"579",  // 8
		"68",   // 9
	};

	// diagonal neighbours (only letter keys)
	private static final String[] DIAGONALS = {
		"",     // 0
		"",     // 1
		"46",   // 2
		"5",    // 3
		"28",   // 4
		"379",  // 5
		"28",   // 6
		"5",    // 7
		"46",   // 8
		"5",    // 9
	};


	public static class Variant {
		public final String sequence;
		public final int penalty;

		Variant(String sequence, int penalty) {
			this.sequence = sequence;
			this.penalty = penalty;
		}
	}


	public static class Candidate {
		public final String word;
		public final int frequency;
		/** frequency minus the cost of the mistyped key */
		public final int score;

		public Candidate(String word, int frequency, int penalty) {
			this.word = word;
			this.frequency = frequency;
			this.score = frequency - penalty;
		}
	}


	public static boolean isLetterSequence(String sequence) {
		if (sequence == null || sequence.length() < MIN_SEQUENCE_LENGTH) {
			return false;
		}

		for (int i = 0; i < sequence.length(); i++) {
			char c = sequence.charAt(i);
			if (c < '2' || c > '9') {
				return false;
			}
		}

		return true;
	}


	/**
	 * All sequences that differ from the given one by exactly one neighbouring key, with the cost of
	 * that slip. Mistakes near the end of the word come first, and horizontal/vertical ones before
	 * diagonal ones, so that the most useful variants are searched even if the lookup is cut short
	 * because the user keeps typing.
	 */
	public static List<Variant> variants(String sequence) {
		ArrayList<Variant> result = new ArrayList<>();
		if (!isLetterSequence(sequence)) {
			return result;
		}

		addVariants(result, sequence, NEIGHBOURS, FUZZY_PENALTY);
		addVariants(result, sequence, DIAGONALS, FUZZY_PENALTY + DIAGONAL_EXTRA_PENALTY);

		return result;
	}


	private static void addVariants(List<Variant> result, String sequence, String[] neighbours, int penalty) {
		char[] chars = sequence.toCharArray();
		for (int i = chars.length - 1; i >= 0; i--) {
			char original = chars[i];
			for (char n : neighbours[original - '0'].toCharArray()) {
				chars[i] = n;
				result.add(new Variant(new String(chars), penalty));
			}
			chars[i] = original;
		}
	}


	/**
	 * Builds the final suggestion list.
	 * 1. Exact words of the same length as the sequence, in their original order. Fuzzy words of the
	 *    same length are slotted in between them, by their score (frequency minus the slip's cost).
	 * 2. Longer exact words (completions), in their original order.
	 * 3. Longer fuzzy words, if there is still room.
	 *
	 * @param exactWords      what the database returned for the typed sequence
	 * @param exactFrequencies frequencies of the exact same-length words (missing = 0)
	 */
	public static FuzzyResult merge(List<String> exactWords, Map<String, Integer> exactFrequencies, List<Candidate> candidates, int sequenceLength, Locale locale) {
		HashSet<String> seen = new HashSet<>();
		ArrayList<String> exactSame = new ArrayList<>();
		ArrayList<String> exactLonger = new ArrayList<>();
		for (String w : exactWords) {
			seen.add(w.toLowerCase(locale));
			(w.length() <= sequenceLength ? exactSame : exactLonger).add(w);
		}

		ArrayList<Candidate> sorted = new ArrayList<>(candidates);
		sorted.sort(Comparator.comparingInt((Candidate c) -> -c.score));

		ArrayList<Candidate> fuzzySame = new ArrayList<>();
		ArrayList<Candidate> fuzzyLonger = new ArrayList<>();
		for (Candidate c : sorted) {
			if (fuzzySame.size() + fuzzyLonger.size() >= MAX_FUZZY_SUGGESTIONS) {
				break;
			}
			// a fuzzy word can never be shorter than what has been typed
			if (c.word.length() < sequenceLength || !seen.add(c.word.toLowerCase(locale))) {
				continue;
			}
			(c.word.length() == sequenceLength ? fuzzySame : fuzzyLonger).add(c);
		}

		ArrayList<String> words = new ArrayList<>();
		int exactCount = 0;
		int e = 0, f = 0;
		while (e < exactSame.size() || f < fuzzySame.size()) {
			boolean takeFuzzy;
			if (e >= exactSame.size()) {
				takeFuzzy = true;
			} else if (f >= fuzzySame.size()) {
				takeFuzzy = false;
			} else {
				Integer ef = exactFrequencies.get(exactSame.get(e));
				takeFuzzy = fuzzySame.get(f).score > (ef == null ? 0 : ef);
			}

			if (takeFuzzy) {
				words.add(fuzzySame.get(f++).word);
			} else {
				words.add(exactSame.get(e++));
				exactCount++;
			}
		}

		words.addAll(exactLonger);
		exactCount += exactLonger.size();
		for (Candidate c : fuzzyLonger) {
			words.add(c.word);
		}

		FuzzyResult result = new FuzzyResult(exactCount);
		result.addAll(words);
		return result;
	}
}
