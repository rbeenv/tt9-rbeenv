package io.github.sspanak.tt9.ime.modes;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import io.github.sspanak.tt9.R;
import io.github.sspanak.tt9.hacks.InputType;
import io.github.sspanak.tt9.ime.helpers.TextField;
import io.github.sspanak.tt9.ime.mindreader.lm.LanguageModels;
import io.github.sspanak.tt9.ime.mindreader.lm.PrefixMatcher;
import io.github.sspanak.tt9.ime.mindreader.lm.WordRanker;
import io.github.sspanak.tt9.ime.modes.helpers.AutoTextCase;
import io.github.sspanak.tt9.ime.modes.helpers.Sequences;
import io.github.sspanak.tt9.ime.modes.predictions.WordPredictions;
import io.github.sspanak.tt9.languages.Language;
import io.github.sspanak.tt9.languages.LanguageKind;
import io.github.sspanak.tt9.languages.exceptions.InvalidLanguageCharactersException;
import io.github.sspanak.tt9.preferences.settings.SettingsStore;
import io.github.sspanak.tt9.util.Logger;
import io.github.sspanak.tt9.util.Text;
import io.github.sspanak.tt9.util.TextTools;
import io.github.sspanak.tt9.util.chars.Characters;

class ModeWords extends ModeCheonjiin {
	private final String LOG_TAG = getClass().getSimpleName();

	private boolean ignoreNextSpace = false;
	private String lastAcceptedWord = "";

	// TT9 Plus: Backspace only deletes. It must not replace the word with another one for the same keys.
	@NonNull private String keptWord = ""; // what must remain on the screen after deleting
	@NonNull private String chosenPrefix = ""; // the letters the user has confirmed, preferred when continuing the word

	private boolean isLetterKeyboard = false; // QWERTY

	// stem filter
	private boolean isStemFuzzy = false;
	protected String stem = "";

	// text analysis tools
	private final AutoTextCase autoTextCase;
	private boolean isCursorDirectionForward = false;
	private boolean isRecomposing = false;
	private int textFieldTextCase;


	protected ModeWords(SettingsStore settings, Language lang, InputType inputType, TextField textField) {
		super(settings, inputType, textField);

		seq = new Sequences();
		autoTextCase = new AutoTextCase(settings, seq, inputType);

		setLanguage(lang);
		defaultTextCase();
		determineTextFieldTextCase();
	}

	@Override protected void setCustomSpecialCharacters() {} // use defaults


	@Override
	protected void initPredictions() {
		predictions = new WordPredictions(settings);
		predictions.setWordsChangedHandler(this::onPredictions);
	}


	@Override
	public boolean onBackspace() {
		isCursorDirectionForward = false;
		autoTextCase.doNotSkipNext();

		if (digitSequence.isEmpty()) {
			clearWordStem();
			return false;
		}

		if (digitSequence.equals(seq.CHARS_GROUP_1_SEQUENCE)) {
			digitSequence = seq.CHARS_1_SEQUENCE;
		} else if (digitSequence.equals(seq.CHARS_GROUP_0_SEQUENCE)) {
			digitSequence = seq.CHARS_0_SEQUENCE;
		} else {
			digitSequence = digitSequence.substring(0, digitSequence.length() - 1);
		}

		if (digitSequence.isEmpty()) {
			clearWordStem();
			endRecomposing();
		} else if (stem.length() > digitSequence.length()) {
			stem = stem.substring(0, digitSequence.length());
		}

		return true;
	}


	@Override
	public boolean onBackspace(@NonNull String visibleWord, boolean isChosen) {
		final boolean hadPrefix = !chosenPrefix.isEmpty();
		keptWord = "";

		if (!onBackspace()) {
			chosenPrefix = "";
			return false;
		}

		// If the lengths differ, the screen is showing something else, for example, emojis.
		final int length = digitSequence.length();
		if (length > 0 && visibleWord.length() == length + 1 && canKeepWord()) {
			keepWord(visibleWord.substring(0, length));
		}

		if (keptWord.isEmpty()) {
			chosenPrefix = "";
		} else if (isChosen) {
			chosenPrefix = keptWord;
		} else if (hadPrefix && chosenPrefix.length() > length) {
			chosenPrefix = chosenPrefix.substring(0, length);
		}

		return true;
	}


	private boolean canKeepWord() {
		return language.hasABC() && language.hasSpaceBetweenWords() && !language.isTranscribed();
	}


	private void keepWord(@NonNull String word) {
		if (word.codePoints().noneMatch(Character::isLetter)) {
			return;
		}

		try {
			// The word on the screen could be a correction of the keys that were actually pressed.
			final String sequence = getDigitSequence(word);
			if (sequence.length() == digitSequence.length()) {
				digitSequence = sequence;
				keptWord = word;
			}
		} catch (InvalidLanguageCharactersException e) {
			Logger.d(LOG_TAG, "Not keeping word: '" + word + "'. " + e.getMessage());
		}
	}


	/**
	 * The word may be from the other language and have letters that do not exist in the current one,
	 * such as "también", when English is selected.
	 */
	@NonNull
	private String getDigitSequence(@NonNull String word) throws InvalidLanguageCharactersException {
		try {
			return language.getDigitSequenceForWord(word);
		} catch (InvalidLanguageCharactersException e) {
			final Language secondLanguage = LanguageModels.getSecondLanguage(language, settings.getEnabledLanguageIds());
			if (secondLanguage == null) {
				throw e;
			}
			return secondLanguage.getDigitSequenceForWord(word);
		}
	}


	private boolean isValidWord(@NonNull String word) {
		final Language secondLanguage = LanguageModels.getSecondLanguage(language, settings.getEnabledLanguageIds());
		return language.isValidWord(word) || (secondLanguage != null && secondLanguage.isValidWord(word));
	}


	private void clearKeptWord() {
		keptWord = "";
		chosenPrefix = "";
	}


	@NonNull
	@Override
	public ArrayList<String> getSuggestions() {
		final ArrayList<String> list = super.getSuggestions();

		if (!keptWord.isEmpty() && keptWord.length() == digitSequence.length()) {
			list.removeIf(word -> keptWord.equalsIgnoreCase(word) || (isLetterKeyboard && !PrefixMatcher.matches(word, keptWord)));
			list.add(0, keptWord);
		} else if (!chosenPrefix.isEmpty() && chosenPrefix.length() < digitSequence.length()) {
			final int length = chosenPrefix.length();
			// List.sort() is stable, so the order is otherwise the same
			list.sort(Comparator.comparing(word -> !word.regionMatches(true, 0, chosenPrefix, 0, length)));
		}

		return list;
	}


	/**
	 * The first word may be one that is not in the predictions, so there is no common stem to display.
	 */
	@Override
	public boolean containsGeneratedSuggestions() {
		return keptWord.isEmpty() && super.containsGeneratedSuggestions();
	}


	@Nullable
	@Override
	public String onLetter(@NonNull String letter, @NonNull String visibleWord, @NonNull String[] surroundingChars) {
		if (!canKeepWord()) {
			return null;
		}

		final String word = (isTyping() ? visibleWord : "") + letter;
		final String sequence;
		try {
			sequence = getDigitSequence(word);
		} catch (InvalidLanguageCharactersException e) {
			Logger.d(LOG_TAG, "Not composing: '" + word + "'. " + e.getMessage());
			return null;
		}

		// punctuation and emojis are not a part of the word
		if (sequence.length() != word.length() || !WordRanker.isLetterSequence(sequence)) {
			return null;
		}

		setSurroundingText(surroundingChars);
		basicReset();
		isCursorDirectionForward = true;
		disablePredictions = false;
		ignoreNextSpace = false;
		isStemFuzzy = false;
		stem = "";

		digitSequence = sequence;
		keptWord = word;
		chosenPrefix = word;
		isLetterKeyboard = true;

		return word;
	}


	@Override
	public boolean isTypingLetters() {
		return isLetterKeyboard && !keptWord.isEmpty();
	}


	@Override
	public void setLetterKeyboard(boolean yes) {
		isLetterKeyboard = yes;
	}


	@Override
	public boolean onNumber(int number, boolean hold, int repeat, @NonNull String[] surroundingChars) {
		keptWord = "";
		isCursorDirectionForward = true;
		return super.onNumber(number, hold, repeat, surroundingChars);
	}


	@Override
	protected void onNumberPress(int nextNumber) {
		// In East Asian languages, Spacebar must accept the current word, or type a space when there
		// is no word. Here, we handle the case when 0-key is Space, and not the Space hotkey in
		// HotkeyHandler, which could be a different key, assigned by the user.
		if (ignoreNextSpace && nextNumber == Sequences.CHARS_0_KEY) {
			ignoreNextSpace = false;
			return;
		}
		ignoreNextSpace = false;

		// For alphabet-based languages, in case we are currently showing:
		// > Guel + ... | ... d | ... e | ... f | ... (in Italian)
		// where "d" appeared as pre-selected because it was the first in the list, do auto-select
		// "Gueld" before processing the next keypress, to prevent the database result "Guelf" from
		// overriding the current choice.
		// Illustration video in: https://github.com/sspanak/tt9/issues/854#issuecomment-3223797384
		if (isStemFuzzy && !language.isTranscribed() && containsGeneratedSuggestions() && digitSequence.length() - 1 == stem.length()) {
			final String newStem = predictions.getList().get(0);
			Logger.d(LOG_TAG, "Extending stem: " + stem + " -> " + newStem);
			stem = newStem;
			isStemFuzzy = false;
		}

		super.onNumberPress(nextNumber);
	}


	@Override
	protected void onNumberHold(int number) {
		autoAcceptTimeout = 0;
		ignoreNextSpace = false;

		ArrayList<String> newSuggestions = new ArrayList<>(1);
		newSuggestions.add(language.getKeyNumeral(number));
		suggestions = newSuggestions;
	}


	@Override
	protected boolean setLanguage(@Nullable Language newLanguage) {
		if (!super.setLanguage(newLanguage)) {
			return false;
		}

		allowedTextCases.clear();
		allowedTextCases.add(CASE_LOWER);
		if (language.hasUpperCase()) {
			allowedTextCases.add(CASE_CAPITALIZE);
			allowedTextCases.add(CASE_UPPER);
		}

		return true;
	}


	@Override
	public boolean validateLanguage(@Nullable Language newLanguage) {
		return newLanguage != null && !newLanguage.isTranscribed();
	}


	@Override
	public void beforeDeleteText() {
		if (settings == null || !settings.isAutoAssistanceOn(this)) {
			return;
		}

		setSurroundingText(
			textField == null ? new String[] { "", "" } : textField.getSurroundingStringForAutoAssistance(settings, this)
		);
	}


	@Override
	public String recompose() {
		isRecomposing = false;
		if (textField == null || !language.hasSpaceBetweenWords() || language.isTranscribed()) {
			return null;
		}

		String after = textField.getStringAfterCursor(1);
		if (!after.isEmpty() && !Character.isWhitespace(after.codePointAt(0))) {
			return null;
		}

		boolean includeApostrophes = LanguageKind.isUkrainian(language) || LanguageKind.isHebrew(language);
		String previousWord = textField.getTextBeforeCursor(language, 50).getPreviousWord(includeApostrophes, false);
		if (previousWord.length() < 2 || previousWord.contains(" ")) {
			Logger.d(LOG_TAG, "Not recomposing invalid word: '" + previousWord + "'");
			textCase = settings.getTextCase();
			return null;
		}

		try {
			reset();
			digitSequence = getDigitSequence(previousWord);
			textCase = new Text(language, previousWord).getTextCase();
			isRecomposing = true;
			if (canKeepWord()) {
				keptWord = previousWord;
				chosenPrefix = previousWord;
			}
		} catch (InvalidLanguageCharactersException e) {
			Logger.d(LOG_TAG, "Not recomposing word: '" + previousWord + "'. " + e.getMessage());
			return null;
		}

		return previousWord;
	}

	private void endRecomposing() {
		if (isRecomposing) {
			isRecomposing = false;
			textCase = settings.getTextCase();
		}
	}


	@Override
	public void reset() {
		basicReset();
		containsEmojis = false;
		digitSequence = "";
		disablePredictions = false;
		stem = "";
		clearKeptWord();
	}


	@Override
	protected void basicReset() {
		super.basicReset();
		autoAcceptTimeout = settings.getAutoAcceptTimeoutPredictive();
	}


	/**
	 * clearLastAcceptedWord
	 * Removes the last accepted word from the suggestions list and the "digitSequence"
	 * or stops silently, when there is nothing to do.
	 */
	private void clearLastAcceptedWord() {
		if (
			lastAcceptedWord.isEmpty()
			|| suggestions.isEmpty()
			|| !suggestions.get(0).toLowerCase(language.getLocale()).startsWith(lastAcceptedWord.toLowerCase(language.getLocale()))
		) {
			return;
		}

		int lastAcceptedWordLength = lastAcceptedWord.length();
		digitSequence = digitSequence.length() > lastAcceptedWordLength ? digitSequence.substring(lastAcceptedWordLength) : "";
		stem = stem.length() > lastAcceptedWordLength ? stem.substring(lastAcceptedWordLength) : "";

		if (digitSequence.length() == 1) {
			loadSuggestions("");
			return;
		}

		final ArrayList<String> lastSuggestions = suggestions;
		ArrayList<String> newSuggestions = new ArrayList<>(lastSuggestions.size());
		for (String s : lastSuggestions) {
			newSuggestions.add(s.length() >= lastAcceptedWordLength ? s.substring(lastAcceptedWordLength) : "");
		}
		suggestions = newSuggestions;
	}


	/**
	 * setWordStem
	 * Filter the possible suggestions by the given stem.
	 *
	 * If exact is "true", the database will be filtered by "stem" and if the stem word is missing,
	 * it will be added to the suggestions list.
	 * For example: "exac_" -> "exac", {database suggestions...}
	 *
	 * If "exact" is false, in addition to the above, all possible next combinations will be
	 * added to the suggestions list, even if they make no sense.
	 * For example: "exac_" -> "exac", "exact", "exacu", "exacv", {database suggestions...}
	 *
	 * Note that you need to manually get the suggestions again to obtain a filtered list.
	 */
	@Override
	public boolean setWordStem(String newStem, boolean exact) {
		clearKeptWord();

		if (newStem == null || newStem.isEmpty()) {
			if (stem.isEmpty()) {
				return false;
			}

			isStemFuzzy = false;
			stem = "";

			Logger.d(LOG_TAG, "Stem filter cleared");
			return true;
		}

		try {
			digitSequence = Characters.getWhitespaces(language).contains(newStem) ? seq.CHARS_0_SEQUENCE : getDigitSequence(newStem);
			isStemFuzzy = !exact;
			stem = newStem.toLowerCase(language.getLocale());

			Logger.d(LOG_TAG, "Stem is now: " + stem + (isStemFuzzy ? " (fuzzy)" : ""));
			return true;
		} catch (Exception e) {
			isStemFuzzy = false;
			stem = "";

			Logger.w("setWordStem", "Ignoring invalid stem: " + newStem + " in language: " + language + ". " + e.getMessage());
			return false;
		}
	}


	/**
	 * getWordStem
	 * If "setWordStem()" has accepted a new stem by returning "true", it can be obtained using this.
	 */
	@Override
	public String getWordStem() {
		return stem;
	}


	/**
	 * isStemFilterFuzzy
	 * Returns how strict the stem filter is.
	 */
	@Override
	public boolean isStemFilterFuzzy() {
		return isStemFuzzy;
	}


	@Override
	public boolean supportsFiltering() {
		return true;
	}


	/**
	 * loadSuggestions
	 * Loads the possible list of suggestions for the current digitSequence. "currentWord" is used
	 * for generating suggestions when there are no results.
	 * See: WordPredictions.generatePossibleCompletions()
	 */
	@Override
	public void loadSuggestions(String currentWord) {
		containsEmojis = false;

		if (disablePredictions || loadPreferredChar() || loadSpecialCharacters() || loadEmojisIfNeeded()) {
			predictions.reset();
			onSuggestionsUpdated.run();
			return;
		}

		((WordPredictions) predictions)
			.setInputWord(currentWord.isEmpty() ? stem : currentWord)
			.setIsStemFuzzy(isStemFuzzy)
			.setStem(stem)
			.setLetterPrefix(isTypingLetters() ? keptWord : "")
			.setAfterCursor(afterCursor)
			.setBeforeCursor(beforeCursor)
			.setDigitSequence(digitSequence)
			.setLanguage(language)
			.setTextField(textField)
			.load();
	}


	/**
	 * TT9 Plus: the space bar types a space at once, like on TouchPal or the Samsung keyboard, instead
	 * of waiting for the next key press. Accepting the space right away is what lets the next-word
	 * predictions appear. The other characters of the 0-key are still on the SYM key.
	 */
	@Override
	protected boolean loadSpecialCharacters() {
		if (!super.loadSpecialCharacters()) {
			return false;
		}

		if (
			settings.getSpaceBarTypesAtOnce()
			&& digitSequence.equals(seq.CHARS_0_SEQUENCE)
			&& !suggestions.isEmpty()
			&& Characters.getSpace(language).equals(suggestions.get(0))
		) {
			autoAcceptTimeout = 0;
		}

		return true;
	}


	protected boolean loadPreferredChar() {
		if (!digitSequence.equals(seq.PREFERRED_CHAR_SEQUENCE)) {
			return false;
		}

		String preferredChar = getPreferredChar();
		if (preferredChar == null || preferredChar.isEmpty()) {
			digitSequence = seq.CHARS_0_SEQUENCE;
			autoAcceptTimeout = settings.getAutoAcceptTimeoutPredictive();
			return false;
		}

		ArrayList<String> newSuggestions = new ArrayList<>(1);
		newSuggestions.add(getPreferredChar());
		suggestions = newSuggestions;
		return true;
	}


	protected String getPreferredChar() {
		return settings.getDoubleZeroChar();
	}


	/**
	 * onAcceptSuggestion
	 * Bring this word up in the suggestions list next time and if necessary preserves the suggestion list
	 * with "currentWord" cleaned from them.
	 */
	@Override
	public void onAcceptSuggestion(@NonNull String currentWord, boolean preserveWords) {
		lastAcceptedWord = currentWord;
		final boolean isTypedWithLetters = isTypingLetters();
		clearKeptWord();
		String previousSequence = digitSequence;

		if (preserveWords) {
			clearLastAcceptedWord();
		} else {
			reset();
			endRecomposing();
		}
		stem = "";

		if (currentWord.isEmpty() || !isValidWord(currentWord)) {
			Logger.i(LOG_TAG, "Current word is empty or invalid. Nothing to accept.");
			return;
		}

		if (TextTools.isGraphic(currentWord) || new Text(currentWord).isNumeric()) {
			return;
		}

		// The exact letters say nothing about which word is preferred for the same T9 keys.
		if (isTypedWithLetters) {
			return;
		}

		try {
			String currentWordSeq = getDigitSequence(currentWord);

			// increment the frequency of the given word
			predictions
				.setAfterCursor(afterCursor)
				.setBeforeCursor(beforeCursor)
				.onAccept(currentWord, currentWordSeq, seq.isAnySpecialCharSequence(currentWordSeq), previousSequence);
		} catch (Exception e) {
			Logger.e(LOG_TAG, "Failed incrementing priority of word: '" + currentWord + "'. " + e.getMessage());
		}
	}


	@Override
	protected String adjustSuggestionTextCase(String word, int newTextCase) {
		return language.hasUpperCase() ? autoTextCase.adjustSuggestionTextCase(new Text(language, word), newTextCase) : word;
	}

	@Override
	public void determineNextWordTextCase(@Nullable String beforeCursor, int nextDigit) {
		if (nextDigit >= 0 && !suggestions.isEmpty()) {
			return;
		}

		if (!settings.isAutoTextCaseOn(this)) {
			return;
		}

		final String nextSequence = nextDigit >= 0 ? digitSequence + nextDigit : digitSequence;
		textCase = autoTextCase.determineNextWordTextCase(language, textCase, textFieldTextCase, textField, nextSequence, beforeCursor);
	}

	private void determineTextFieldTextCase() {
		final int fieldCase = inputType != null ? inputType.determineTextCase() : CASE_UNDEFINED;
		textFieldTextCase = allowedTextCases.contains(fieldCase) ? fieldCase : CASE_UNDEFINED;
	}

	@Override
	public int getTextCase() {
		// Filter out the internally used text cases. They have no meaning outside this class.
		return switch (textCase) {
			case CASE_UPPER, CASE_CAPITALIZE -> textCase;
			case CASE_DICTIONARY -> CASE_CAPITALIZE;
			default -> CASE_LOWER;
		};
	}

	@Override
	public boolean nextTextCase(@Nullable String currentWord, int displayTextCase) {
		if (!language.hasUpperCase()) {
			return false;
		}

		boolean isTyping = currentWord != null && !currentWord.isEmpty();
		boolean isTyingSpecialChar = isTyping && currentWord.length() == 1 && !Character.isAlphabetic(currentWord.charAt(0));

		if (isTyingSpecialChar) {
			textCase = displayTextCase;
		} else if (isTyping) {
			textCase = new Text(language, currentWord).getTextCase();
		} else {
			textCase = getTextCase();
		}

		// do not capitalize words like: 've, 's, 'll, etc, only allow upper and lower cases.
		boolean changed = super.nextTextCase(currentWord, displayTextCase);
		if (textCase != CASE_LOWER && textCase != CASE_UPPER && currentWord != null && currentWord.length() > 1 && !Character.isAlphabetic(currentWord.charAt(0))) {
			changed = super.nextTextCase(currentWord, displayTextCase);
		}

		// since the user made an explicit choice, the app default matters no more
		textFieldTextCase = changed ? CASE_UNDEFINED : textFieldTextCase;

		if (changed && !keptWord.isEmpty()) {
			keptWord = new Text(language, keptWord).toTextCase(textCase);
		}

		return changed;
	}

	@Override
	public void skipNextTextCaseDetection() {
		autoTextCase.skipNext();
	}


	@Override
	protected boolean shouldReplaceLastLetter(int n) {
		return false;
	}


	/**
	 * shouldAcceptPreviousSuggestion
	 * Automatic space assistance. Spaces (and special chars) cause suggestions to be accepted
	 * automatically. This is used for analysis before processing the incoming pressed key.
	 */
	@Override
	public boolean shouldAcceptPreviousSuggestion(String currentWord, int nextDigit, boolean hold) {
		if (!language.hasSpaceBetweenWords() && nextDigit == Sequences.CHARS_0_KEY && !digitSequence.isEmpty() && !seq.isAnySpecialCharSequence(digitSequence)) {
			ignoreNextSpace = true;
		}

		if (hold) {
			return true;
		}

		if (digitSequence.isEmpty()) {
			return false;
		} else if (seq.startsWithEmojiSequence(digitSequence) && nextDigit != Sequences.CHARS_1_KEY) {
			return true;
		}

		// no preferred char is set, so typing "00" should just yield two spaces
		boolean isTherePreferredChar = getPreferredChar() != null && !getPreferredChar().isEmpty();
		if (!isTherePreferredChar && nextDigit == Sequences.CHARS_0_KEY && digitSequence.equals(seq.CHARS_0_SEQUENCE)) {
			return true;
		}

		// when emojis are disabled, we just type punctuation marks on every key press
		if (!settings.areEmojisEnabled() && seq.startsWithEmojiSequence(digitSequence + nextDigit)) {
			return true;
		}

		// Prevent typing the preferred character when the user has scrolled the special char suggestions.
		// For example, it makes more sense to allow typing "+ " with 0 + scroll + 0, instead of clearing
		// the "+" and replacing it with the preferred character.
		// Also don't type the preferred character when viewing a group. In that case we obviously want to
		// type a space after the character from the group.
		boolean inGroup = digitSequence.equals(seq.CHARS_GROUP_0_SEQUENCE) || digitSequence.equals(seq.CHARS_GROUP_1_SEQUENCE);
		boolean isWhitespaceAndScrolled = digitSequence.equals(seq.CHARS_0_SEQUENCE) && !suggestions.isEmpty() && !suggestions.get(0).equals(currentWord);
		if (nextDigit == Sequences.CHARS_0_KEY && (isWhitespaceAndScrolled || inGroup)) {
			return true;
		}

		final char lastDigit = digitSequence.charAt(digitSequence.length() - 1);

		return
			(nextDigit == Sequences.CHARS_0_KEY && lastDigit != Sequences.CHARS_0_CODE)
			|| (nextDigit != Sequences.CHARS_0_KEY && lastDigit == Sequences.CHARS_0_CODE);
	}


	/**
	 * shouldAcceptPreviousSuggestion
	 * Used for analysis after loading the suggestions.
	 */
	@Override
	public boolean shouldAcceptPreviousSuggestion(String unacceptedText) {
		// backspace never breaks words
		if (!isCursorDirectionForward) {
			return false;
		}

		if (shouldContinueHebrewOrUkrainianWord(unacceptedText)) {
			return false;
		}

		return
			!digitSequence.isEmpty()
			&& predictions.noDbWords()
			// emojis and punctuation breaks words, unless there are database matches ('s, qu', по-, etc...)
			&& digitSequence.contains(seq.CHARS_1_SEQUENCE)
			&& !digitSequence.equals(seq.CHARS_1_SEQUENCE)
			&& !digitSequence.equals(seq.CHARS_GROUP_1_SEQUENCE)
			&& !digitSequence.startsWith(seq.EMOJI_SEQUENCE);
	}


	/**
	 * Apostrophes never break Ukrainian and Hebrew words because they are used as letters. Same for
	 * the quotation marks in Hebrew.
	 */
	private boolean shouldContinueHebrewOrUkrainianWord(String unacceptedText) {
		if (unacceptedText.length() <= 1 || !predictions.noDbWords()) {
			return false;
		}

		if (LanguageKind.isHebrew(language)) {
			return new Text(language, unacceptedText).isValidWordWithPunctuation(List.of('"', '\''));
		}

		if (LanguageKind.isUkrainian(language)) {
			return new Text(language, unacceptedText).isValidWordWithPunctuation(List.of('\''));
		}

		return false;
	}


	@Override protected int shouldRewindRepeatingNumbers(int nextNumber) { return 0; }


	@NonNull
	@Override
	public String toString() {
		String modeString = language.getName();
		if (textCase == CASE_UPPER) {
			return modeString.toUpperCase(language.getLocale());
		} else if (textCase == CASE_LOWER) {
			return modeString.toLowerCase(language.getLocale());
		} else {
			return modeString;
		}
	}


	@NonNull
	@Override
	public String toAccessibilityString(@NonNull Context ctx) {
		return ctx.getString(R.string.accessibility_mode_predictive, language.getName());
	}
}
