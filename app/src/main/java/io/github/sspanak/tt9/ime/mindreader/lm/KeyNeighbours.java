package io.github.sspanak.tt9.ime.mindreader.lm;

/**
 * How likely it is to press a wrong key instead of its neighbour on the 3x4 keypad. Only the letter
 * keys are considered: 2-9. The values are on the same scale as the word costs in NextWordModel, so
 * a word that was mistyped must be a lot more likely in the current context to win.
 */
class KeyNeighbours {
	static final int SIDE_SLIP_COST = 80; // e^-5
	static final int DIAGONAL_SLIP_COST = 104; // e^-6.5

	/**
	 * Returns 0 if the keys are the same or are not neighbours.
	 */
	static int getSlipCost(int typedKey, int intendedKey) {
		if (typedKey < 2 || typedKey > 9 || intendedKey < 2 || intendedKey > 9 || typedKey == intendedKey) {
			return 0;
		}

		final int rows = Math.abs((typedKey - 1) / 3 - (intendedKey - 1) / 3);
		final int columns = Math.abs((typedKey - 1) % 3 - (intendedKey - 1) % 3);
		if (rows > 1 || columns > 1) {
			return 0;
		}

		return rows + columns == 1 ? SIDE_SLIP_COST : DIAGONAL_SLIP_COST;
	}
}
