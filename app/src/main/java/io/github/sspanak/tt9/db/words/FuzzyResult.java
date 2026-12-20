package io.github.sspanak.tt9.db.words;

import java.util.ArrayList;

/**
 * A word list that remembers how many of its words were exact matches for the typed sequence.
 * Everything after that are fuzzy suggestions (one neighbouring key was mistyped).
 */
public class FuzzyResult extends ArrayList<String> {
	public final int exactCount;

	public FuzzyResult(int exactCount) {
		this.exactCount = exactCount;
	}
}
