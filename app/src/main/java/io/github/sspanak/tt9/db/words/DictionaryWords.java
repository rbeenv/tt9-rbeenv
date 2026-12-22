package io.github.sspanak.tt9.db.words;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.HashMap;

import io.github.sspanak.tt9.db.entities.Word;
import io.github.sspanak.tt9.db.entities.WordList;
import io.github.sspanak.tt9.ime.mindreader.lm.WordRanker;

/**
 * The words for a digit sequence, that also remembers which ones the user has added or prefers.
 */
public class DictionaryWords extends ArrayList<String> {
	/** word -> WordRanker.USER_WORD_* */
	@NonNull public final HashMap<String, Integer> userWords = new HashMap<>();


	/**
	 * The factory words of one sequence have consecutive positions, and frequencies that go down by
	 * one at every position (see WordBatch). So "position + frequency" is the same for all of them,
	 * until the user selects some word instead of the first suggestion, and makeTopWord() raises its
	 * frequency. The words added by the user have negative positions.
	 */
	public DictionaryWords(@NonNull WordList dbWords, int sequenceLength) {
		super(dbWords.size());

		int factorySum = Integer.MAX_VALUE;
		for (Word w : dbWords) {
			add(w.word);
			if (w.position > 0 && w.word.length() == sequenceLength) {
				factorySum = Math.min(factorySum, w.position + w.frequency);
			}
		}

		Word top = null;
		for (Word w : dbWords) {
			if (w.word.length() != sequenceLength) {
				continue;
			}

			final boolean isCustom = w.position < 0;
			if (isCustom ? w.frequency > 0 : w.position + w.frequency > factorySum) {
				userWords.put(w.word, WordRanker.USER_WORD_PREFERRED);
				top = top == null || w.frequency > top.frequency ? w : top;
			} else if (isCustom) {
				userWords.put(w.word, WordRanker.USER_WORD_CUSTOM);
			}
		}

		if (top != null) {
			userWords.put(top.word, WordRanker.USER_WORD_TOP);
		}
	}
}
