package io.github.sspanak.tt9.ime.mindreader.lm;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Decides the order of the suggestions for the word that is being typed. It combines:
 * 1. How likely every word is after the previous ones (the language model). This is what makes
 *    "2272" come out as "casa" or "cara", depending on the sentence.
 * 2. What the user has selected before, instead of the first suggestion.
 * 3. The possibility that one of the keys was mistyped.
 * 4. Longer words, which start with the typed letters.
 * <p>
 * Pure Java, no Android dependencies.
 */
public class WordRanker {
	/** The word has been added by the user */
	public static final int USER_WORD_CUSTOM = 1;
	/** The user has preferred this word at some point */
	public static final int USER_WORD_PREFERRED = 2;
	/** The word the user has preferred the last time, for the same digit sequence */
	public static final int USER_WORD_TOP = 3;

	private static final int MIN_FUZZY_LENGTH = 3;
	private static final int MAX_FUZZY = 4;
	private static final int MAX_COMPLETIONS = 5;
	private static final int MAX_PREFIX_WORDS = 12;

	// All costs are in 1/16 nat, see NextWordModel.
	private static final int COMPLETION_COST = 24; // e^-1.5
	private static final int CUSTOM_WORD_COST = 208; // e^-13, about the same as a not very common word
	private static final int PREFERRED_WORD_COST = 144; // e^-9, a word the user has selected is at least a common one
	private static final int OTHER_CASE_COST = 24; // the dictionary has "Rosa" and "rosa", but the model has only one
	private static final int PREFERRED_BONUS = 24;
	private static final int TOP_BONUS = 48; // the last selected word wins, unless the others are 20 times more likely
	private static final int LETTER_COST = 140; // letters that are not words, in comparison to "y", "a", "o", "I"...


	public static class Result {
		public final ArrayList<String> words = new ArrayList<>();
		/** How many of the words match exactly the typed digits */
		public int exactCount = 0;
	}


	private static class Item {
		final String word;
		final int cost;
		final int order;

		Item(String word, int cost, int order) {
			this.word = word;
			this.cost = cost;
			this.order = order;
		}
	}


	/**
	 * @param dbWords   all dictionary words for the sequence, both of the same length and longer ones,
	 *                  in their default order
	 * @param userWords which of the above are special for the user, see the USER_WORD_* constants
	 * @param fuzzy     whether to correct mistyped keys
	 */
	public static Result rank(NextWordModel model, int[] context, String sequence, List<String> dbWords, Map<String, Integer> userWords, boolean fuzzy) {
		final Result result = new Result();
		result.exactCount = dbWords.size();

		if (!isLetterSequence(sequence)) {
			result.words.addAll(dbWords);
			return result;
		}

		if (sequence.length() == 1) {
			rankLetters(model, context, dbWords, userWords, result.words);
			return result;
		}

		final HashSet<String> seen = new HashSet<>();
		final ArrayList<Item> sameLength = new ArrayList<>();
		final ArrayList<Item> others = new ArrayList<>();
		final ArrayList<String> longer = new ArrayList<>();
		final HashMap<String, Integer> exactCosts = new HashMap<>();
		boolean topIsPreferred = false;

		for (String word : dbWords) {
			if (word.length() > sequence.length()) {
				longer.add(word);
			} else {
				sameLength.add(new Item(word, getWordCost(model, context, word, userWords, sameLength.size()), sameLength.size()));
				seen.add(word.toLowerCase(Locale.ROOT));
			}
		}
		sort(sameLength);
		if (!sameLength.isEmpty()) {
			topIsPreferred = userWords.containsKey(sameLength.get(0).word);
		}

		for (NextWordModel.Candidate c : model.getCompletions(context, sequence, MAX_COMPLETIONS)) {
			if (seen.add(c.word.toLowerCase(Locale.ROOT))) {
				others.add(new Item(c.word, c.cost + COMPLETION_COST, 1000 + others.size()));
			}
		}

		Item firstFuzzy = null;
		if (fuzzy && sequence.length() >= MIN_FUZZY_LENGTH) {
			for (NextWordModel.Candidate c : model.getFuzzy(context, sequence, MAX_FUZZY)) {
				if (seen.add(c.word.toLowerCase(Locale.ROOT))) {
					final Item item = new Item(c.word, c.cost, 1000 + others.size());
					firstFuzzy = firstFuzzy == null ? item : firstFuzzy;
					others.add(item);
				}
			}
		}

		// The first word appears in the text field, so it must have the same length as the sequence,
		// unless there is no such word. Then, sort everything else together.
		if (!sameLength.isEmpty()) {
			final Item best = !topIsPreferred && firstFuzzy != null && firstFuzzy.cost < sameLength.get(0).cost ? firstFuzzy : sameLength.get(0);
			result.words.add(best.word);
			others.remove(best);
			sameLength.remove(best);
		}

		others.addAll(sameLength);
		sort(others);
		for (Item item : others) {
			result.words.add(item.word);
		}

		for (String word : longer) {
			if (seen.add(word.toLowerCase(Locale.ROOT))) {
				result.words.add(word);
			}
		}

		return result;
	}


	/**
	 * TT9 Plus: same as rank(), but the exact letters are known, because they come from the QWERTY keyboard.
	 * Only words that begin with them are returned.
	 */
	public static ArrayList<String> rankByPrefix(NextWordModel model, int[] context, String prefix, List<String> dbWords, Map<String, Integer> userWords) {
		final HashSet<String> seen = new HashSet<>();
		final ArrayList<Item> items = new ArrayList<>();

		for (NextWordModel.Candidate c : model.getWordsWithPrefix(context, prefix, MAX_PREFIX_WORDS)) {
			if (seen.add(c.word.toLowerCase(Locale.ROOT))) {
				items.add(new Item(c.word, c.cost + getCompletionCost(c.word, prefix), items.size()));
			}
		}

		for (String word : dbWords) {
			if (PrefixMatcher.matches(word, prefix) && seen.add(word.toLowerCase(Locale.ROOT))) {
				items.add(new Item(word, getWordCost(model, context, word, userWords, items.size()) + getCompletionCost(word, prefix), items.size()));
			}
		}

		sort(items);
		final ArrayList<String> words = new ArrayList<>(items.size());
		for (Item item : items) {
			words.add(item.word);
		}

		return words;
	}


	private static int getCompletionCost(String word, String prefix) {
		return PrefixMatcher.isWhole(word, prefix) ? 0 : COMPLETION_COST;
	}


	private static void rankLetters(NextWordModel model, int[] context, List<String> dbWords, Map<String, Integer> userWords, ArrayList<String> output) {
		final ArrayList<Item> letters = new ArrayList<>();
		for (String letter : dbWords) {
			final int id = model.getId(letter);
			final int cost = id == NextWordModel.UNKNOWN ? LETTER_COST : Math.min(model.getCost(context, id), LETTER_COST);
			letters.add(new Item(letter, cost - getUserBonus(userWords.get(letter)), letters.size()));
		}
		sort(letters);
		for (Item letter : letters) {
			output.add(letter.word);
		}
	}


	private static int getWordCost(NextWordModel model, int[] context, String word, Map<String, Integer> userWords, int order) {
		final Integer userWord = userWords.get(word);
		final int id = model.getId(word);

		int cost;
		if (id == NextWordModel.UNKNOWN) {
			cost = NextWordModel.UNKNOWN_WORD_COST + Math.min(order, 30);
		} else {
			cost = model.getCost(context, id) + (word.equals(model.getWord(id)) ? 0 : OTHER_CASE_COST);
		}

		if (userWord != null) {
			cost = Math.min(cost, userWord == USER_WORD_CUSTOM ? CUSTOM_WORD_COST : PREFERRED_WORD_COST) - getUserBonus(userWord);
		}

		return cost;
	}


	private static int getUserBonus(Integer userWord) {
		if (userWord == null || userWord == USER_WORD_CUSTOM) {
			return 0;
		}

		return userWord == USER_WORD_TOP ? TOP_BONUS : PREFERRED_BONUS;
	}


	private static void sort(ArrayList<Item> items) {
		items.sort((a, b) -> a.cost != b.cost ? Integer.compare(a.cost, b.cost) : Integer.compare(a.order, b.order));
	}


	public static boolean isLetterSequence(String sequence) {
		if (sequence == null || sequence.isEmpty()) {
			return false;
		}

		for (int i = 0; i < sequence.length(); i++) {
			if (sequence.charAt(i) < '2' || sequence.charAt(i) > '9') {
				return false;
			}
		}

		return true;
	}
}
