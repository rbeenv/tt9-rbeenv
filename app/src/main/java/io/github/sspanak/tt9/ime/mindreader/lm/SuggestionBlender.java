package io.github.sspanak.tt9.ime.mindreader.lm;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Merges what the user usually writes with the predictions of the static language model.
 * <p>
 * Pure Java, no Android dependencies.
 */
public class SuggestionBlender {
	/**
	 * How much to trust what the user has written before, after the last 1, 2 and 3 words. When all
	 * three words match, the phrase has been repeated literally, so the user words come first. After
	 * a single matching word, they get mixed with the other predictions.
	 */
	private static final double[] LEARNED_WEIGHTS = {0, 0.1, 0.25, 0.5};


	public static double getLearnedWeight(int matchingWords) {
		return LEARNED_WEIGHTS[Math.max(0, Math.min(matchingWords, LEARNED_WEIGHTS.length - 1))];
	}


	/**
	 * @param learned word -> probability, already multiplied by getLearnedWeight(). The sum must be &lt; 1.
	 */
	public static List<String> blend(Map<String, Double> learned, List<NextWordModel.Candidate> predicted, int limit) {
		double learnedMass = 0;
		for (double p : learned.values()) {
			learnedMass += p;
		}

		final LinkedHashMap<String, String> words = new LinkedHashMap<>();
		final LinkedHashMap<String, Double> scores = new LinkedHashMap<>();
		for (Map.Entry<String, Double> entry : learned.entrySet()) {
			final String key = entry.getKey().toLowerCase(Locale.ROOT);
			words.putIfAbsent(key, entry.getKey());
			scores.merge(key, entry.getValue(), Double::sum);
		}
		for (NextWordModel.Candidate candidate : predicted) {
			final String key = candidate.word.toLowerCase(Locale.ROOT);
			words.putIfAbsent(key, candidate.word);
			scores.merge(key, candidate.getProbability() * Math.max(0, 1 - learnedMass), Double::sum);
		}

		final ArrayList<Map.Entry<String, Double>> sorted = new ArrayList<>(scores.entrySet());
		sorted.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));

		final ArrayList<String> result = new ArrayList<>();
		for (int i = 0; i < sorted.size() && i < limit; i++) {
			result.add(words.get(sorted.get(i).getKey()));
		}

		return result;
	}
}
