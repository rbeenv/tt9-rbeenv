package io.github.sspanak.tt9.ime.mindreader.lm;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/**
 * A static 4-gram language model, trained offline with scripts/lm. It answers two questions:
 * "what are the most likely next words?" and "how likely is this word here?".
 * <p>
 * Probabilities are stored as costs: -ln(P) in units of 1/16, so smaller is better, and all
 * arithmetic is with integers. N-grams that are not in the model back off to shorter contexts (Katz
 * style), so there is always an answer.
 * <p>
 * The object is immutable after load() (see also setDigits()), hence safe to use from any thread.
 * Pure Java, no Android dependencies.
 */
public class NextWordModel {
	public static final int UNKNOWN = 0;
	public static final int START_OF_SENTENCE = 1;
	public static final int COMMA = 2;
	public static final int OPEN_QUESTION = 3;
	public static final int OPEN_EXCLAMATION = 4;
	public static final int NUMBER = 5;
	public static final int NAME = 6;
	static final int FIRST_WORD = 7;

	public static final int MAX_CONTEXT = 3;
	public static final int COST_SCALE = 16;
	/** The cost of any word that is not in the model. It is higher than the one of all known words. */
	public static final int UNKNOWN_WORD_COST = 288;

	private static final int MAGIC = 0x544c4d31; // "TLM1"
	private static final int BACKOFF_OFFSET = 2 * COST_SCALE;
	private static final int FLAG_NO_SUGGEST = 1;
	private static final int FLAG_NAME = 2;
	private static final int MAX_DIGITS = 16;

	private String[] words;
	private byte[] flags;
	private byte[] unigramCosts;
	private int[] hashTable;
	private final Order[] orders = new Order[MAX_CONTEXT + 1]; // index = context length
	private volatile long[] digits;


	/** All N-grams with the same context length */
	private static class Order {
		long[] contexts; // sorted; the most recent word is in the highest bits
		int[] start; // where the next words of every context begin. Has one extra element at the end.
		byte[] backoff;
		char[] next; // sorted by cost for every context
		byte[] costs;

		int find(int[] context, int length) {
			long key = 0;
			for (int i = 0; i < length; i++) {
				key = (key << 16) | context[context.length - 1 - i];
			}
			return Arrays.binarySearch(contexts, key);
		}
	}


	public static class Candidate {
		public final int id;
		public final String word;
		public final int cost;

		Candidate(int id, String word, int cost) {
			this.id = id;
			this.word = word;
			this.cost = cost;
		}

		public double getProbability() {
			return Math.exp(-cost / (double) COST_SCALE);
		}
	}


	public interface DigitConverter {
		/** Returns the digit sequence for typing the word, or null if it is not possible. */
		String getDigits(String word);
	}


	private NextWordModel() {}


	public static NextWordModel load(InputStream stream) throws IOException {
		final NextWordModel model = new NextWordModel();
		final DataInputStream in = new DataInputStream(new BufferedInputStream(stream, 65536));

		if (in.readInt() != MAGIC) {
			throw new IOException("Not a language model file");
		}

		final int size = in.readInt();
		if (size <= 0 || size > 65535 - FIRST_WORD) {
			throw new IOException("Invalid vocabulary size: " + size);
		}

		model.words = splitLines(readBytes(in, in.readInt()), size);
		model.flags = readBytes(in, size);
		model.unigramCosts = readBytes(in, size);
		model.buildIndex();

		for (int n = 1; n <= MAX_CONTEXT; n++) {
			final Order order = new Order();
			final int contexts = in.readInt();
			final int entries = in.readInt();
			final int contextBytes = in.readInt();
			final int sizeBytes = in.readInt();
			order.contexts = readContexts(readBytes(in, contextBytes), contexts);
			order.start = readStarts(readBytes(in, sizeBytes), contexts);
			order.backoff = readBytes(in, contexts);
			final byte[] nextBytes = readBytes(in, entries * 2);
			order.next = new char[entries];
			for (int i = 0; i < entries; i++) {
				order.next[i] = (char) (((nextBytes[2 * i] & 0xff) << 8) | (nextBytes[2 * i + 1] & 0xff));
			}
			order.costs = readBytes(in, entries);
			if (order.start[contexts] != entries) {
				throw new IOException("Corrupt language model. Expected N-grams: " + entries + ", but got: " + order.start[contexts]);
			}
			model.orders[n] = order;
		}

		return model;
	}


	private static byte[] readBytes(DataInputStream in, int length) throws IOException {
		if (length < 0 || length > 64_000_000) {
			throw new IOException("Corrupt language model. Invalid block length: " + length);
		}
		final byte[] bytes = new byte[length];
		in.readFully(bytes);
		return bytes;
	}


	private static String[] splitLines(byte[] bytes, int count) throws IOException {
		final String[] result = new String[count];
		int lines = 0;
		for (int i = 0, start = 0; i <= bytes.length; i++) {
			if (i == bytes.length || bytes[i] == '\n') {
				if (lines == count) {
					throw new IOException("Corrupt language model. Too many words.");
				}
				result[lines++] = new String(bytes, start, i - start, StandardCharsets.UTF_8);
				start = i + 1;
			}
		}

		if (lines != count) {
			throw new IOException("Corrupt language model. Expected words: " + count + ", but got: " + lines);
		}

		return result;
	}


	private static long[] readContexts(byte[] bytes, int count) {
		final long[] result = new long[count];
		long value = 0;
		for (int i = 0, pos = 0; i < count; i++) {
			long delta = 0;
			int shift = 0;
			byte b;
			do {
				b = bytes[pos++];
				delta |= (long) (b & 127) << shift;
				shift += 7;
			} while (b < 0);
			value += delta;
			result[i] = value;
		}
		return result;
	}


	private static int[] readStarts(byte[] bytes, int count) {
		final int[] result = new int[count + 1];
		for (int i = 0, pos = 0; i < count; i++) {
			int size = 0;
			int shift = 0;
			byte b;
			do {
				b = bytes[pos++];
				size |= (b & 127) << shift;
				shift += 7;
			} while (b < 0);
			result[i + 1] = result[i] + size;
		}
		return result;
	}


	private void buildIndex() {
		int capacity = 1024;
		while (capacity < words.length * 2) capacity *= 2;

		hashTable = new int[capacity];
		for (int i = 0; i < words.length; i++) {
			int slot = hash(words[i].toLowerCase(Locale.ROOT));
			while (hashTable[slot] != 0) slot = (slot + 1) & (capacity - 1);
			hashTable[slot] = i + FIRST_WORD;
		}
	}


	private int hash(String lowerCaseWord) {
		final int h = lowerCaseWord.hashCode();
		return (h ^ (h >>> 15)) & (hashTable.length - 1);
	}


	public int size() {
		return words.length;
	}


	/**
	 * Case-insensitive search. Returns UNKNOWN if there is no such word.
	 */
	public int getId(String word) {
		if (word == null || word.isEmpty()) {
			return UNKNOWN;
		}

		final String lowerCaseWord = word.toLowerCase(Locale.ROOT);
		int slot = hash(lowerCaseWord);
		while (hashTable[slot] != 0) {
			if (words[hashTable[slot] - FIRST_WORD].equalsIgnoreCase(lowerCaseWord)) {
				return hashTable[slot];
			}
			slot = (slot + 1) & (hashTable.length - 1);
		}

		return UNKNOWN;
	}


	/**
	 * Same as getId(), but returns the ID to be used in a context. All proper names have the same one.
	 */
	int getContextId(String word) {
		final int id = getId(word);
		return id != UNKNOWN && (flags[id - FIRST_WORD] & FLAG_NAME) != 0 ? NAME : id;
	}


	/**
	 * Returns the word in its correct text case, or null if it is not in the model.
	 */
	public String getWord(String word) {
		final int id = getId(word);
		return id == UNKNOWN ? null : words[id - FIRST_WORD];
	}


	String getWord(int id) {
		return words[id - FIRST_WORD];
	}


	boolean isSuggestible(int id) {
		return (flags[id - FIRST_WORD] & FLAG_NO_SUGGEST) == 0;
	}


	private boolean isName(int id) {
		return (flags[id - FIRST_WORD] & FLAG_NAME) != 0;
	}


	int getUnigramCost(int id) {
		return unigramCosts[id - FIRST_WORD] & 0xff;
	}


	/**
	 * The cost of a word in the given context, see the class description.
	 */
	public int getCost(int[] context, int id) {
		if (id == UNKNOWN) {
			return UNKNOWN_WORD_COST;
		}

		int backoff = 0;
		for (int n = Math.min(context.length, MAX_CONTEXT); n > 0; n--) {
			final Order order = orders[n];
			final int c = order.find(context, n);
			if (c < 0) {
				continue;
			}

			for (int i = order.start[c], end = order.start[c + 1]; i < end; i++) {
				if (order.next[i] == id) {
					return backoff + (order.costs[i] & 0xff);
				}
			}

			backoff += (order.backoff[c] & 0xff) - BACKOFF_OFFSET;
		}

		return Math.min(backoff + getUnigramCost(id), UNKNOWN_WORD_COST - 1);
	}


	/**
	 * Log-probability of a word after the given ones, e.g. score(["voy", "a", "la"], "playa").
	 */
	public float score(String[] previousWords, String word) {
		return -getCost(toContext(previousWords), getId(word)) / (float) COST_SCALE;
	}


	/**
	 * The most likely next words, starting with the most likely one.
	 */
	public List<String> next(String[] previousWords, int limit, String firstLetters) {
		final ArrayList<String> result = new ArrayList<>(limit);
		for (Candidate candidate : getNext(toContext(previousWords), limit, firstLetters)) {
			result.add(candidate.word);
		}
		return result;
	}


	private int[] toContext(String[] previousWords) {
		final StringBuilder text = new StringBuilder();
		for (String word : previousWords) {
			text.append(word).append(' ');
		}
		return LmTokenizer.getContext(this, text.toString(), true);
	}


	/**
	 * @param firstLetters when not NULL, only words that start with any of these (lowercase) letters
	 *                     are returned
	 */
	public List<Candidate> getNext(int[] context, int limit, String firstLetters) {
		final ArrayList<Candidate> candidates = new ArrayList<>();
		final HashSet<Integer> seen = new HashSet<>();

		int backoff = 0;
		for (int n = Math.min(context.length, MAX_CONTEXT); n > 0; n--) {
			final Order order = orders[n];
			final int c = order.find(context, n);
			if (c < 0) {
				continue;
			}

			int found = 0;
			for (int i = order.start[c], end = order.start[c + 1]; i < end && found < limit; i++) {
				final int id = order.next[i];
				// words from the longer contexts have a more precise cost
				if (seen.add(id) && isAllowed(id, firstLetters)) {
					candidates.add(new Candidate(id, getWord(id), backoff + (order.costs[i] & 0xff)));
					found++;
				}
			}

			backoff += (order.backoff[c] & 0xff) - BACKOFF_OFFSET;
		}

		// the IDs are sorted by unigram probability
		for (int id = FIRST_WORD, found = 0; id < words.length + FIRST_WORD && found < limit; id++) {
			if (!seen.contains(id) && isAllowed(id, firstLetters)) {
				candidates.add(new Candidate(id, getWord(id), Math.min(backoff + getUnigramCost(id), UNKNOWN_WORD_COST - 1)));
				found++;
			}
		}

		sort(candidates);
		return candidates.size() > limit ? new ArrayList<>(candidates.subList(0, limit)) : candidates;
	}


	private boolean isAllowed(int id, String firstLetters) {
		return isSuggestible(id) && (firstLetters == null || firstLetters.indexOf(Character.toLowerCase(getWord(id).charAt(0))) >= 0);
	}


	static void sort(ArrayList<Candidate> candidates) {
		candidates.sort((a, b) -> a.cost != b.cost ? Integer.compare(a.cost, b.cost) : Integer.compare(a.id, b.id));
	}


	//////////////////////////////// digit sequences ////////////////////////////////

	/**
	 * Calculate the digit sequences of all words, so that they can be searched by what is typed on the
	 * keypad. This is separate from load(), because the key layout is not a part of the model.
	 */
	public void setDigits(DigitConverter converter) {
		final long[] newDigits = new long[words.length];
		for (int i = 0; i < words.length; i++) {
			newDigits[i] = isSuggestible(i + FIRST_WORD) || isName(i + FIRST_WORD) ? pack(converter.getDigits(words[i])) : 0;
		}
		digits = newDigits;
	}


	/**
	 * Pack up to 16 digits in a long, 4 bits each. The first digit is in the highest bits. Unused
	 * positions are 0. Returns 0 if the sequence is invalid or contains anything else but 1-9.
	 */
	private static long pack(String sequence) {
		if (sequence == null || sequence.isEmpty()) {
			return 0;
		}

		long packed = 0;
		for (int i = 0; i < MAX_DIGITS; i++) {
			final int digit = i < sequence.length() ? sequence.charAt(i) - '0' : 0;
			if (digit < 0 || digit > 9 || (i < sequence.length() && digit == 0)) {
				return 0;
			}
			packed = (packed << 4) | digit;
		}

		return packed;
	}


	/**
	 * TT9 Plus: words for exactly these keys, including proper names.
	 */
	List<Candidate> getExact(int[] context, String sequence, int limit) {
		final long[] allDigits = digits;
		final long typed = allDigits == null || sequence.length() > MAX_DIGITS ? 0 : pack(sequence);
		final HashSet<Integer> ids = new HashSet<>();
		for (int i = 0; typed != 0 && i < allDigits.length; i++) {
			if (allDigits[i] == typed) {
				ids.add(i + FIRST_WORD);
			}
		}

		return toCandidates(context, ids, limit);
	}


	/**
	 * Words longer than the given digit sequence, that start with it. Like getNext(), but for a word
	 * that is already being typed.
	 */
	List<Candidate> getCompletions(int[] context, String sequence, int limit) {
		final long[] allDigits = digits;
		final int length = sequence.length();
		if (allDigits == null || length == 0 || length >= MAX_DIGITS || limit <= 0) {
			return new ArrayList<>();
		}

		final long prefix = pack(sequence);
		final int shift = (MAX_DIGITS - length) * 4;
		final HashSet<Integer> ids = new HashSet<>();

		// what usually comes after the previous words...
		for (int n = Math.min(context.length, MAX_CONTEXT); n > 0; n--) {
			final int c = orders[n].find(context, n);
			for (int i = c < 0 ? 0 : orders[n].start[c], end = c < 0 ? 0 : orders[n].start[c + 1], found = 0; i < end && found < limit; i++) {
				if (isSuggestible(orders[n].next[i]) && isCompletion(allDigits[orders[n].next[i] - FIRST_WORD], prefix, shift) && ids.add((int) orders[n].next[i])) {
					found++;
				}
			}
		}

		// ... and what is common in general
		for (int i = 0, found = 0; i < allDigits.length && found < limit; i++) {
			if (isSuggestible(i + FIRST_WORD) && isCompletion(allDigits[i], prefix, shift)) {
				ids.add(i + FIRST_WORD);
				found++;
			}
		}

		return toCandidates(context, ids, limit);
	}


	/**
	 * TT9 Plus: words that begin with the given letters, including the ones that are not longer. This is
	 * for typing on the QWERTY keyboard, see PrefixMatcher.
	 */
	List<Candidate> getWordsWithPrefix(int[] context, String prefix, int limit) {
		if (prefix.isEmpty() || limit <= 0) {
			return new ArrayList<>();
		}

		final HashSet<Integer> ids = new HashSet<>();

		// what usually comes after the previous words...
		for (int n = Math.min(context.length, MAX_CONTEXT); n > 0; n--) {
			final int c = orders[n].find(context, n);
			for (int i = c < 0 ? 0 : orders[n].start[c], end = c < 0 ? 0 : orders[n].start[c + 1], found = 0; i < end && found < limit; i++) {
				final int id = orders[n].next[i];
				if (isSuggestible(id) && PrefixMatcher.matches(getWord(id), prefix) && ids.add(id)) {
					found++;
				}
			}
		}

		// ... and what is common in general
		for (int id = FIRST_WORD, found = 0; id < words.length + FIRST_WORD && found < limit; id++) {
			if (isSuggestible(id) && PrefixMatcher.matches(getWord(id), prefix)) {
				ids.add(id);
				found++;
			}
		}

		return toCandidates(context, ids, limit);
	}


	private static boolean isCompletion(long wordDigits, long prefix, int shift) {
		return prefix != 0 && (wordDigits >>> shift) == (prefix >>> shift) && wordDigits != prefix;
	}


	/**
	 * Words with the same length as the digit sequence, that differ by exactly one key, and both keys
	 * are neighbours. The returned cost includes the one of the mistake.
	 */
	List<Candidate> getFuzzy(int[] context, String sequence, int limit) {
		final long[] allDigits = digits;
		if (allDigits == null || sequence.length() > MAX_DIGITS || limit <= 0) {
			return new ArrayList<>();
		}

		final long typed = pack(sequence);
		if (typed == 0) {
			return new ArrayList<>();
		}

		final ArrayList<Candidate> candidates = new ArrayList<>();
		for (int i = 0; i < allDigits.length; i++) {
			final int slip = getSlipCost(typed, allDigits[i]);
			if (slip > 0 && isSuggestible(i + FIRST_WORD)) {
				final int id = i + FIRST_WORD;
				candidates.add(new Candidate(id, words[i], getCost(context, id) + slip));
			}
		}

		sort(candidates);
		return candidates.size() > limit ? new ArrayList<>(candidates.subList(0, limit)) : candidates;
	}


	private static int getSlipCost(long typed, long word) {
		final long difference = typed ^ word;
		if (difference == 0 || word == 0) {
			return 0;
		}

		final int shift = (63 - Long.numberOfLeadingZeros(difference)) / 4 * 4;
		if ((difference & ~(0xfL << shift)) != 0) {
			return 0; // more than one different key
		}

		return KeyNeighbours.getSlipCost((int) (typed >>> shift) & 0xf, (int) (word >>> shift) & 0xf);
	}


	private List<Candidate> toCandidates(int[] context, HashSet<Integer> ids, int limit) {
		final ArrayList<Candidate> candidates = new ArrayList<>(ids.size());
		for (int id : ids) {
			candidates.add(new Candidate(id, getWord(id), getCost(context, id)));
		}

		sort(candidates);
		return candidates.size() > limit ? new ArrayList<>(candidates.subList(0, limit)) : candidates;
	}
}
