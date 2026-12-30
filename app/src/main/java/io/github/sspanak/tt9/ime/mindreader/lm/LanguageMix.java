package io.github.sspanak.tt9.ime.mindreader.lm;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/**
 * TT9 Plus: predicts in two languages at the same time, so that it is possible to write in any of
 * them, or to mix them, without switching. The language of the previous words is detected by how well
 * every model explains them. Then, the words of the less likely language get a higher cost. When
 * nothing is written yet, the language selected by the user comes first.
 * <p>
 * It works with a single language, too. In this case, the costs are the ones of the model.
 * <p>
 * Pure Java, no Android dependencies.
 */
public class LanguageMix {
	/** How probable it is for a text to be in the language selected by the user */
	private static final double PRIMARY_LANGUAGE = 0.9;
	/** How probable it is for every next word to be in the other language */
	private static final double SWITCH = 0.03;
	/**
	 * When nothing is typed yet, there is no evidence for the other language, so its words are only noise
	 * ("and" after "estoy hasta los"), unless both languages are about equally probable.
	 */
	private static final int NEXT_WORD_PENALTY = 2;

	private static final class Part {
		final NextWordModel model;
		final int[] context;
		final int penalty;

		Part(NextWordModel model, int[] context, int penalty) {
			this.model = model;
			this.context = context;
			this.penalty = penalty;
		}
	}

	private interface Search {
		List<NextWordModel.Candidate> run(NextWordModel model, int[] context);
	}

	private final ArrayList<Part> parts = new ArrayList<>(2);


	/** Only one language */
	public LanguageMix(NextWordModel model, int[] context) {
		parts.add(new Part(model, context, 0));
	}


	/**
	 * @param primary     the model of the language selected by the user
	 * @param secondary   the model of the other language or null
	 * @param text        the text before the cursor, without the word that is being typed
	 * @param isWholeText see LmTokenizer.getContext()
	 */
	public LanguageMix(NextWordModel primary, NextWordModel secondary, String text, boolean isWholeText) {
		final int[] context = LmTokenizer.getContext(primary, text, isWholeText);
		if (secondary == null || secondary == primary) {
			parts.add(new Part(primary, context, 0));
			return;
		}

		final double probability = getPrimaryProbability(
			LmTokenizer.getWordCosts(primary, text, isWholeText),
			LmTokenizer.getWordCosts(secondary, text, isWholeText)
		);
		parts.add(new Part(primary, context, toCost(probability)));
		parts.add(new Part(secondary, LmTokenizer.getContext(secondary, text, isWholeText), toCost(1 - probability)));
	}


	/**
	 * A two-state hidden Markov model. The states are the languages, and the words are what we observe.
	 */
	private static double getPrimaryProbability(List<Integer> primaryCosts, List<Integer> secondaryCosts) {
		double p = PRIMARY_LANGUAGE;
		for (int i = 0; i < primaryCosts.size() && i < secondaryCosts.size(); i++) {
			if (primaryCosts.get(i) == LmTokenizer.NO_COST || secondaryCosts.get(i) == LmTokenizer.NO_COST) {
				continue;
			}

			final double ratio = Math.exp((primaryCosts.get(i) - secondaryCosts.get(i)) / (double) NextWordModel.COST_SCALE);
			p = p / (p + (1 - p) * ratio);
			p = p * (1 - SWITCH) + (1 - p) * SWITCH;
		}
		return p;
	}


	private static int toCost(double probability) {
		return (int) Math.round(-NextWordModel.COST_SCALE * Math.log(probability));
	}


	public int getPrimaryPenalty() {
		return parts.get(0).penalty;
	}


	/**
	 * The cost of a word in the language that explains it better, or -1, when no model has it.
	 * @param otherCaseCost added when the model has the word with different capital letters
	 */
	int getCost(String word, int otherCaseCost) {
		int best = -1;
		for (Part part : parts) {
			final int id = part.model.getId(word);
			if (id == NextWordModel.UNKNOWN) {
				continue;
			}

			final int cost = part.model.getCost(part.context, id) + part.penalty + (word.equals(part.model.getWord(id)) ? 0 : otherCaseCost);
			best = best == -1 ? cost : Math.min(best, cost);
		}
		return best;
	}


	/** The way a single letter is written in the more likely language: "i" or "I" */
	String getSpelling(String letter) {
		Part best = null;
		for (Part part : parts) {
			if (part.model.getId(letter) != NextWordModel.UNKNOWN && (best == null || part.penalty < best.penalty)) {
				best = part;
			}
		}
		return best == null || best == parts.get(0) ? letter : best.model.getWord(letter);
	}


	/** Words of the other language for exactly these keys. The dictionary has only the ones of the first one. */
	List<NextWordModel.Candidate> getOtherWords(String sequence, int limit) {
		if (parts.size() < 2) {
			return new ArrayList<>();
		}

		final Part other = parts.get(1);
		final ArrayList<NextWordModel.Candidate> result = new ArrayList<>();
		for (NextWordModel.Candidate c : other.model.getExact(other.context, sequence, limit)) {
			result.add(new NextWordModel.Candidate(c.id, c.word, c.cost + other.penalty));
		}
		return result;
	}


	/** The most likely next words, see NextWordModel.getNext() */
	public List<NextWordModel.Candidate> getNext(int limit, String firstLetters) {
		return search(limit, NEXT_WORD_PENALTY, (model, context) -> model.getNext(context, limit, firstLetters));
	}


	List<NextWordModel.Candidate> getCompletions(String sequence, int limit) {
		return search(limit, 1, (model, context) -> model.getCompletions(context, sequence, limit));
	}


	/**
	 * Only for the more likely language. Otherwise, correctly typed words would be "corrected" to ones
	 * of the other language.
	 */
	List<NextWordModel.Candidate> getFuzzy(String sequence, int limit) {
		Part likely = parts.get(0);
		for (Part part : parts) {
			likely = part.penalty < likely.penalty ? part : likely;
		}
		return likely.model.getFuzzy(likely.context, sequence, limit);
	}


	List<NextWordModel.Candidate> getWordsWithPrefix(String prefix, int limit) {
		return search(limit, 1, (model, context) -> model.getWordsWithPrefix(context, prefix, limit));
	}


	private List<NextWordModel.Candidate> search(int limit, int penaltyFactor, Search search) {
		if (parts.size() == 1) {
			return search.run(parts.get(0).model, parts.get(0).context);
		}

		final HashMap<String, NextWordModel.Candidate> best = new HashMap<>();
		for (Part part : parts) {
			for (NextWordModel.Candidate c : search.run(part.model, part.context)) {
				final NextWordModel.Candidate found = new NextWordModel.Candidate(c.id, c.word, c.cost + penaltyFactor * part.penalty);
				best.merge(c.word.toLowerCase(Locale.ROOT), found, (a, b) -> b.cost < a.cost ? b : a);
			}
		}

		final ArrayList<NextWordModel.Candidate> result = new ArrayList<>(best.values());
		NextWordModel.sort(result);
		return result.size() > limit ? new ArrayList<>(result.subList(0, limit)) : result;
	}

}
