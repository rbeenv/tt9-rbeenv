package io.github.sspanak.tt9.ime;

import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;

import io.github.sspanak.tt9.commands.CmdSuggestionNext;
import io.github.sspanak.tt9.commands.CmdSuggestionPrevious;
import io.github.sspanak.tt9.commands.Command;
import io.github.sspanak.tt9.db.words.DictionaryLoader;
import io.github.sspanak.tt9.hacks.InputType;
import io.github.sspanak.tt9.ime.helpers.CursorOps;
import io.github.sspanak.tt9.ime.helpers.InputConnectionAsync;
import io.github.sspanak.tt9.ime.helpers.InputModeValidator;
import io.github.sspanak.tt9.ime.helpers.SuggestionOps;
import io.github.sspanak.tt9.ime.helpers.TextField;
import io.github.sspanak.tt9.ime.helpers.TextSelection;
import io.github.sspanak.tt9.ime.mindreader.MindReader;
import io.github.sspanak.tt9.ime.modes.InputMode;
import io.github.sspanak.tt9.ime.modes.InputModeKind;
import io.github.sspanak.tt9.languages.Language;
import io.github.sspanak.tt9.languages.LanguageCollection;
import io.github.sspanak.tt9.languages.LanguageKind;
import io.github.sspanak.tt9.languages.NaturalLanguage;
import io.github.sspanak.tt9.preferences.settings.SettingsStore;
import io.github.sspanak.tt9.util.Text;
import io.github.sspanak.tt9.util.chars.Characters;

public abstract class TypingHandler extends KeyPadHandler {
	// internal settings/data
	@NonNull protected InputType inputType = new InputType(null, null);
	@NonNull protected TextField textField = new TextField(null, null, null);
	@NonNull protected TextSelection textSelection = new TextSelection(null, null);
	@NonNull protected SuggestionOps suggestionOps = new SuggestionOps(null, null, null, null, null, null, null, null, null, null);

	@NonNull protected CmdSuggestionNext cmdNextSuggestion = new CmdSuggestionNext();
	@NonNull protected CmdSuggestionPrevious cmdPreviousSuggestion = new CmdSuggestionPrevious();

	@Nullable private Handler shiftStateDebounceHandler;

	// input
	@NonNull protected ArrayList<Integer> allowedInputModes = new ArrayList<>();
	@NonNull protected InputMode mInputMode = InputMode.getInstance(null, null, null, null, InputMode.MODE_PASSTHROUGH);

	// language
	protected ArrayList<Integer> mEnabledLanguages;
	protected Language mLanguage;

	// output: suggestions
	abstract protected void onAcceptSuggestionsDelayed(String s);
	abstract protected void getSuggestions(double loadingId, @Nullable String currentWord, @Nullable Runnable onComplete);

	// output: mind-reading
	@NonNull protected final MindReader mindReader = new MindReader();

	// TT9 Plus: key presses waiting for the current word to load
	@NonNull private final ArrayDeque<Runnable> deferredKeys = new ArrayDeque<>();
	@NonNull private final Handler wordTimeoutHandler = new Handler(Looper.getMainLooper());
	private boolean isRunningDeferredKey = false;
	private boolean isWaitingForWord = false;
	protected int wordRequestId = 0;
	private boolean lastKeyEndedWord = false;
	abstract protected void autoCompleteOnNumber(double loadingId, @NonNull String[] surroundingChars, @Nullable String lastWord, int number);
	abstract protected void guessNextWord(@NonNull String[] surroundingText, @Nullable String lastWord);
	abstract protected boolean shouldAcceptGuessesOnNumber(int key);


	protected void createSuggestionBar() {
		suggestionOps = new SuggestionOps(this, settings, mainView, appHacks, inputType, textField, statusBar, this::onAcceptSuggestionsDelayed, this::onOK, () -> onOK(KeyEvent.KEYCODE_UNKNOWN));
	}


	public boolean shouldBeOff() {
		return getCurrentInputConnection() == null || InputModeKind.isPassthrough(mInputMode);
	}


	@Override
	protected void onInit() {
		super.onInit();
		mindReader.setSettings(settings);
	}


	protected void cleanUp() {
		super.cleanUp();
		InputConnectionAsync.destroy();
		mindReader.destroy();
	}


	@Override
	protected boolean onStart(EditorInfo field, boolean restarting) {
		boolean restart = restarting || textField.equals(getCurrentInputConnection(), field);

		setInputField(field);

		// In case we are back from Settings screen, update the language list
		boolean languageChanged = determineLanguage();

		// ignore multiple calls for the same field, caused by requestShowSelf() -> showWindow(),
		// or weirdly functioning apps, such as the Qin SMS app
		if (restart && !languageChanged && appHacks.isRestartForbidden() && mInputMode.getId() == determineInputModeId()) {
			super.onStart(field, restarting);
			return false;
		}
		settings.setDefaultChars(mLanguage, false);
		((NaturalLanguage) mLanguage).updateKeyCharacters(settings);
		resetKeyRepeat();
		mInputMode = determineInputMode();
		determineTextCase();
		suggestionOps.set(null);

		// don't use surroundingText cache on start up
		final String[] surroundingText = textField.getSurroundingStringForAutoAssistance(settings, mInputMode);
		updateShiftState(surroundingText[0], false, false);
		mindReader
			.setLanguage(mLanguage)
			.seed(getFinalContext(), mLanguage)
			.setContext(mInputMode, mLanguage, surroundingText, null);

		return super.onStart(field, restarting);
	}


	protected void setInputField(EditorInfo field) {
		if (textField.equals(getCurrentInputConnection(), field)) {
			return;
		}

		InputMethodService context = field != null ? this : null;
		inputType = new InputType(context, field);
		textField = new TextField(context, settings, field);
		textSelection = new TextSelection(context, inputType);

		// changing the TextField and notifying all interested classes is an atomic operation
		appHacks.setDependencies(inputType, textField, textSelection);
		suggestionOps.setDependencies(appHacks, inputType, textField, statusBar);
	}


	protected void validateLanguages() {
		mEnabledLanguages = InputModeValidator.validateEnabledLanguages(mEnabledLanguages);
		mLanguage = InputModeValidator.validateLanguage(mLanguage, mEnabledLanguages);
		settings.saveInputLanguage(mLanguage.getId());
		settings.saveEnabledLanguageIds(mEnabledLanguages);
	}


	protected void onFinishTyping(boolean willExitInput) {
		discardDeferredKeys();

		if (shiftStateDebounceHandler != null) {
			shiftStateDebounceHandler.removeCallbacksAndMessages(null);
			shiftStateDebounceHandler = null;
		}

		if (willExitInput) {
			mInputMode = InputMode.getInstance(null, null, null, null, InputMode.MODE_PASSTHROUGH);
			setInputField(null);
		} else {
			mInputMode.reset();
		}
	}


	@Override
	public boolean onBackspace(int repeat) {
		// Dialer fields seem to handle backspace on their own, and we must ignore it,
		// otherwise, a keyDown race condition occurs for all keys.
		if (InputModeKind.isPassthrough(mInputMode)) {
			return false;
		}

		// we must know which word is on the screen, to delete only its last letter
		if (deferUntilWordIsReady(() -> onBackspace(repeat))) {
			return true;
		}

		mindReader.clearContext();

		if (appHacks.onBackspace(settings, mInputMode)) {
			mInputMode.reset();
			mainView.renderDynamicKeys();
			return false;
		}

		suggestionOps.cancelDelayedAccept();
		resetKeyRepeat();

		if (settings.getBackspaceAcceleration() && repeat > 0 && repeat % SettingsStore.BACKSPACE_ACCELERATION_REPEAT_DEBOUNCE != 0) {
			return true;
		}

		mInputMode.beforeDeleteText();

		// load new words only if there is no selected text, because it would be confusing
		if (repeat == 0 && textSelection.isEmpty() && mInputMode.onBackspace(textField.getComposingText(), isSuggestionChosen())) {
			final Runnable onLoad = InputModeKind.isRecomposing(mInputMode) ? null : () -> recompose(repeat, false);
			getSuggestions(0, null, onLoad);
		} else {
			suggestionOps.commitCurrent(false, true);
			mInputMode.reset();
			deleteText(settings.getBackspaceAcceleration() && repeat > 0);
			updateShiftStateDebounced(null, mInputMode.noSuggestions(), false); // backspace may change the text too much, so no beforeCursor cache for now
			recompose(repeat, !textSelection.isEmpty());
		}

		return true;
	}


	/**
	 * TT9 Plus: whether the user has selected a different suggestion from the first one.
	 */
	private boolean isSuggestionChosen() {
		if (suggestionOps.isEmpty() || mInputMode.noSuggestions()) {
			return false;
		}

		return !suggestionOps.getCurrent().equalsIgnoreCase(mInputMode.getSuggestions().get(0));
	}


	/**
	 * TT9 Plus: deletes the selected text or the character after the cursor ("Delete" on a PC keyboard).
	 */
	public boolean onForwardDelete() {
		if (shouldBeOff()) {
			return false;
		}

		if (deferUntilWordIsReady(this::onForwardDelete)) {
			return true;
		}

		finishCurrentWord();
		stopWaitingForSpaceTrimKey();
		resetKeyRepeat();
		mindReader.clearContext();

		if (textSelection.isEmpty()) {
			textField.deleteNextChar(mLanguage);
		} else {
			deleteText(false);
		}
		updateShiftStateDebounced(null, true, false);

		return true;
	}


	/**
	 * onNumber
	 *
	 * @param key     Must be a number from 1 to 9, not a "KeyEvent.KEYCODE_X"
	 * @param hold    If "true" we are calling the handler, because the key is being held.
	 * @param repeat  If "true" we are calling the handler, because the key was pressed more than once
	 * @return boolean
	 */
	protected boolean onNumber(int key, boolean hold, int repeat) {
		// The keys of a word may come faster than the suggestions, but the ones that end it, and the first
		// one after it must wait.
		final boolean endsWord = key < 2 || hold;
		if ((endsWord || lastKeyEndedWord || !deferredKeys.isEmpty()) && deferUntilWordIsReady(() -> typeNumber(key, hold, repeat))) {
			return true;
		}

		return typeNumber(key, hold, repeat);
	}


	private boolean typeNumber(int key, boolean hold, int repeat) {
		lastKeyEndedWord = key < 2 || hold;
		suggestionOps.cancelDelayedAccept();

		hold = hold && settings.getHoldToType();
		String[] surroundingChars = textField.getSurroundingStringForAutoAssistance(settings, mInputMode);
		String lastWord = null;

		// Automatically accept the previous word, when the next one is a space or punctuation,
		// instead of requiring "OK" before that.
		// First pass, analyze the incoming key press and decide whether it could be the start of
		// a new word. In case we do accept it, we preserve the suggestion list instead of clearing,
		// to prevent flashing while the next suggestions are being loaded.

		if (mInputMode.shouldAcceptPreviousSuggestion(suggestionOps.getCurrent(), key, hold) || shouldAcceptGuessesOnNumber(key)) {
			// WARNING! Ensure the code after "acceptIncompleteAndKeepList()" does not depend on
			// the suggestions in SuggestionOps, since we don't clear that list.
			lastWord = suggestionOps.acceptIncompleteAndKeepList();
			mInputMode.onAcceptSuggestion(lastWord);
			surroundingChars = autoCorrectSpace(lastWord, surroundingChars, false, key);
			mindReader.setContext(mInputMode, mLanguage, surroundingChars, lastWord);
		}

		// Auto-adjust the text case before each word/char, if the InputMode supports it.
		mInputMode.determineNextWordTextCase(surroundingChars[0], key);

		if (!mInputMode.onNumber(key, hold, repeat, surroundingChars)) {
			forceShowWindow();
			return false;
		}

		if (mInputMode.shouldSelectNextSuggestion() && !mInputMode.noSuggestions()) {
			final Command scroll = LanguageKind.isRTL(mLanguage) ? cmdPreviousSuggestion : cmdNextSuggestion;
			scroll.run(getFinalContext());
			suggestionOps.scheduleDelayedAccept(mInputMode.getAutoAcceptTimeout());
		} else {
			final double loadingId = Math.random();
			autoCompleteOnNumber(loadingId, surroundingChars, lastWord, key);
			getSuggestions(loadingId, null, null);
		}

		return true;
	}


	public boolean onText(String text, boolean validateOnly) {
		if (mInputMode.shouldIgnoreText(text)) {
			return false;
		}

		if (validateOnly || deferUntilWordIsReady(() -> onText(text, false))) {
			return true;
		}

		suggestionOps.cancelDelayedAccept();

		String[] surroundingChars;

		// accept the previously typed word (if any)
		String lastWord = suggestionOps.acceptIncomplete();
		if (lastWord.isEmpty()) {
			surroundingChars = textField.getSurroundingStringForAutoAssistance(settings, mInputMode);
		} else {
			mInputMode.onAcceptSuggestion(lastWord);
			surroundingChars = autoCorrectSpace(
				lastWord,
				textField.getSurroundingStringForAutoAssistance(settings, mInputMode),
				false,
				-1
			);
		}

		mindReader.setContext(mInputMode, mLanguage, surroundingChars, text);

		// "type" and accept the new word
		mInputMode.onAcceptSuggestion(text);
		textField.setText(text);
		surroundingChars[0] += text;
		surroundingChars = autoCorrectSpace(text, surroundingChars, true, -1);

		if (surroundingChars[0].endsWith(Characters.getSpace(mLanguage))) {
			waitForSpaceTrimKey();
		}

		forceShowWindow();

		mInputMode.determineNextWordTextCase(surroundingChars[0], -1);
		updateShiftState(surroundingChars[0], false, false);

		return true;
	}


	/**
	 * TT9 Plus: a letter from the QWERTY keyboard, in lowercase. The text on the screen is always exactly
	 * what has been typed. The suggestions are only longer words, or the same one with accents.
	 */
	public boolean onLetter(@NonNull String letter) {
		if (letter.isEmpty() || shouldBeOff()) {
			return false;
		}

		// No need to wait for the suggestions, unless there are other keys before this one, or we must first
		// know which word they will put on the screen.
		if ((!deferredKeys.isEmpty() || !mInputMode.isTypingLetters()) && deferUntilWordIsReady(() -> onLetter(letter))) {
			return true;
		}

		lastKeyEndedWord = false;
		suggestionOps.cancelDelayedAccept();
		resetKeyRepeat();
		stopWaitingForSpaceTrimKey();
		mindReader.clearContext();

		String word = null;
		if (!DictionaryLoader.isRunning()) {
			recomposeBeforeLetter();
			word = composeLetter(letter);
			if (word == null && mInputMode.isTyping()) {
				finishCurrentWord(); // e.g. punctuation
				word = composeLetter(letter);
			}
		}

		if (word == null) {
			finishCurrentWord();
			mInputMode.determineNextWordTextCase(textField.getStringBeforeCursor(), -1);
			textField.setText(toLetterCase(letter));
			updateShiftStateDebounced(null, true, false);
		} else {
			appHacks.setComposingText(word);
			getSuggestions(0, word, null);
		}

		forceShowWindow();

		return true;
	}


	@Nullable
	private String composeLetter(@NonNull String letter) {
		final String[] surroundingText = textField.getSurroundingStringForAutoAssistance(settings, mInputMode);
		if (!mInputMode.isTyping()) {
			mInputMode.determineNextWordTextCase(surroundingText[0], -1);
		}

		return mInputMode.onLetter(toLetterCase(letter), textField.getComposingText(), surroundingText);
	}


	/**
	 * When the cursor is right after a word, the letter continues it. For example, when the phone is
	 * rotated in the middle of the word.
	 */
	private void recomposeBeforeLetter() {
		if (!InputModeKind.isPredictive(mInputMode) || mInputMode.isTyping() || !textSelection.isEmpty()) {
			return;
		}

		final String before = textField.getStringBeforeCursor(1);
		if (before.isEmpty() || !Character.isLetter(before.charAt(before.length() - 1))) {
			return;
		}

		if (!textField.recompose(mInputMode.recompose())) {
			mInputMode.reset();
		}
	}


	@NonNull
	private String toLetterCase(@NonNull String letter) {
		return isNextLetterUpperCase() ? letter.toUpperCase(mLanguage.getLocale()) : letter;
	}


	/**
	 * TT9 Plus: how the next letter from the QWERTY keyboard will be typed.
	 */
	public boolean isNextLetterUpperCase() {
		final int textCase = mInputMode.getTextCaseRaw();
		return textCase == InputMode.CASE_UPPER || (textCase == InputMode.CASE_CAPITALIZE && !mInputMode.isTyping());
	}


	/**
	 * TT9 Plus: finishes the word being typed and leaves no suggestions. The next-word predictions the
	 * user has not selected are discarded.
	 */
	public void finishCurrentWord() {
		suggestionOps.cancelDelayedAccept();

		if (suggestionOps.containsOnlyGuesses()) {
			discardGuesses();
		} else {
			mInputMode.onAcceptSuggestion(suggestionOps.acceptIncomplete());
			suggestionOps.set(null);
		}

		mInputMode.reset();
	}


	protected void discardGuesses() {
		if (settings.getMindReadingSortPredictionsLast()) {
			suggestionOps.set(null);
		} else {
			suggestionOps.clear(); // the first guess is also in the text field, as composing text
		}
	}


	/**
	 * TT9 Plus: types a character from the symbol panel exactly as it is. Unlike onText(), it works in
	 * all input modes and never adds or deletes spaces around it.
	 */
	public boolean onSymbol(@NonNull String symbol) {
		if (symbol.isEmpty() || shouldBeOff()) {
			return false;
		}

		if (deferUntilWordIsReady(() -> onSymbol(symbol))) {
			return true;
		}

		finishCurrentWord();
		resetKeyRepeat();
		stopWaitingForSpaceTrimKey();
		mindReader.clearContext();
		textField.setText(symbol);
		updateShiftStateDebounced(null, true, false);

		return true;
	}


	/**
	 * TT9 Plus: the suggestions are loaded in the background. When the user types quickly, Space or OK may
	 * come before the word on the screen includes the last key press, which would then be lost. Hence, we
	 * keep such actions and run them, in order, when the word is ready.
	 */
	protected boolean deferUntilWordIsReady(@NonNull Runnable action) {
		if (isRunningDeferredKey || (!isWaitingForWord && deferredKeys.isEmpty())) {
			return false;
		}

		deferredKeys.add(action);
		return true;
	}


	protected void onWordRequested() {
		wordRequestId++;
		isWaitingForWord = InputModeKind.isPredictive(mInputMode) && mInputMode.isTyping();
		wordTimeoutHandler.removeCallbacksAndMessages(null);
		if (isWaitingForWord) {
			wordTimeoutHandler.postDelayed(this::onWordReady, SettingsStore.MAX_WAIT_FOR_WORD);
		}
	}


	protected void onWordReady() {
		isWaitingForWord = false;
		wordTimeoutHandler.removeCallbacksAndMessages(null);

		while (!isWaitingForWord && !isRunningDeferredKey && !deferredKeys.isEmpty()) {
			final Runnable action = deferredKeys.poll();
			isRunningDeferredKey = true;
			try {
				action.run();
			} finally {
				isRunningDeferredKey = false;
			}
		}
	}


	private void discardDeferredKeys() {
		deferredKeys.clear();
		isWaitingForWord = false;
		lastKeyEndedWord = false;
		wordTimeoutHandler.removeCallbacksAndMessages(null);
	}


	@NonNull
	protected String[] autoCorrectSpace(@Nullable String currentWord, @NonNull String[] surroundingChars, boolean isWordAcceptedManually, int nextKey) {
		if (currentWord == null || currentWord.isEmpty() || !settings.isAutoAssistanceOn(mInputMode)) {
			return surroundingChars;
		}

		String previousChars = surroundingChars[0];
		final String nextChars = surroundingChars[1];

		if (!inputType.isRustDesk() && mInputMode.shouldDeletePrecedingSpace(previousChars)) {
			textField.deletePrecedingSpace(currentWord);
			if (previousChars.endsWith(" " + currentWord) && previousChars.length() > currentWord.length()) {
				final int precedingSpace = previousChars.length() - currentWord.length() - 1;
				previousChars = previousChars.substring(0, precedingSpace) + currentWord;
			}
		}

		if (mInputMode.shouldAddPrecedingSpace(previousChars)) {
			textField.addPrecedingSpace(currentWord);
			if (previousChars.endsWith(currentWord)) {
				final int startOfWord = previousChars.length() - currentWord.length();
				previousChars = previousChars.substring(0, startOfWord) + " " + currentWord;
			}
		}

		if (mInputMode.shouldAddTrailingSpace(currentWord, previousChars, nextChars, isWordAcceptedManually, nextKey)) {
			textField.setText(" ");
			previousChars += " ";
		}

		return new String[] { previousChars, nextChars };
	}


	private void deleteText(boolean deleteMany) {
		int charsToDelete = 1;

		if (!textSelection.isEmpty()) {
			charsToDelete = textSelection.length();
			textSelection.clear(false);
		} else if (deleteMany) {
			charsToDelete = textField.getComposingText().length();
			charsToDelete = charsToDelete > 0 ? charsToDelete : Math.max(textField.getPaddedWordBeforeCursorLength(), 1);
		}

		textField.deleteChars(mLanguage, charsToDelete);
	}


	/**
	 * determineLanguage
	 * Restore the last language selected by the user.
	 * In case the settings are not valid, we will fall back to the default language.
	 */
	private boolean determineLanguage() {
		settings.enableSpanishAndEnglishOnce(); // TT9 Plus
		mEnabledLanguages = settings.getEnabledLanguageIds();

		int oldLang = mLanguage != null ? mLanguage.getId() : -1;
		mLanguage = LanguageCollection.getLanguage(settings.getInputLanguage());
		validateLanguages();

		// TT9 Plus: the original switches to the language hinted by the app here. This silently undoes the
		// choice of the user in every field with a hint, so we always keep the last selected language.

		return oldLang != mLanguage.getId();
	}


	/**
	 * determineTextCase
	 * Restore the last used text case or auto-select a new one based on the input field properties.
	 */
	protected void determineTextCase() {
		InputModeValidator.validateTextCase(mInputMode, settings.getTextCase());
	}


	/**
	 * determineInputModeId
	 * Return the last input mode ID or choose a more appropriate one.
	 * Some input fields support only numbers or are not suited for predictions (e.g. password fields).
	 * Others do not support text retrieval or composing text, or the AppHacks detected them as incompatible with us.
	 * We do not want to handle any of these, hence we pass through all input to the system.
	 */
	protected int determineInputModeId() {
		if (!inputType.isValid() || (inputType.isLimited() && !inputType.isTeamsInitial() && !inputType.isTermux())) {
			return InputMode.MODE_PASSTHROUGH;
		}

		allowedInputModes = new ArrayList<>(inputType.determineInputModes(getApplicationContext()));
		if (LanguageKind.isJapanese(mLanguage)) {
			determineJapaneseInputModes();
		}

		if (!mLanguage.hasABC()) {
			allowedInputModes.remove((Integer) InputMode.MODE_ABC);
		}

		if (!settings.getPredictiveMode()) {
			allowedInputModes.remove((Integer) InputMode.MODE_PREDICTIVE);
		}

		return InputModeValidator.validateMode(settings.getInputMode(), allowedInputModes);
	}


	/**
	 * In Japanese, Hiragana and Katakana modes are the equivalents of ABC mode in other languages.
	 * So when typing letters is possible (ABC mode allowed), we replace ABC with these two modes.
	 */
	private void determineJapaneseInputModes() {
		if (allowedInputModes.contains(InputMode.MODE_ABC)) {
			allowedInputModes.add(InputMode.MODE_HIRAGANA);
			allowedInputModes.add(InputMode.MODE_KATAKANA);
		}
	}


	/**
	 * determineInputMode
	 * Same as determineInputModeId(), but returns an actual InputMode.
	 */
	protected InputMode determineInputMode() {
		return InputMode.getInstance(settings, mLanguage, inputType, textField, determineInputModeId());
	}


	/**
	 * Try to recompose the current word after a backspace operation. If successful, load new
	 * suggestions. Otherwise, reset the InputMode.
	 */
	private void recompose(int backspaceRepeat, boolean isTextSelected) {
		if (!settings.getBackspaceRecomposing() || backspaceRepeat > 0 || isFnPanelVisible() || isTextSelected || !suggestionOps.isEmpty() || DictionaryLoader.isRunning()) {
			return;
		}

		final String previousWord = mInputMode.recompose();
		if (textField.recompose(previousWord)) {
			getSuggestions(0, previousWord, null);
		} else {
			mInputMode.reset();
		}
	}


	@Override
	public void onUpdateSelection(int oldSelStart, int oldSelEnd, int newSelStart, int newSelEnd, int candidatesStart, int candidatesEnd) {
//		Logger.d("onUpdateSelection", "old (" + oldSelStart + ", " + oldSelEnd + ") => new (" + newSelStart + ", " + newSelEnd + "); candidates = (" + candidatesStart + ", " + candidatesEnd + ")");

		super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd);
		textSelection.onSelectionUpdate(newSelStart, newSelEnd);

		// in case the app has modified the InputField and moved the cursor without notifying us...
		if (CursorOps.isInputReset(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)) {
			// TT9 Plus: Apps report the changes with a delay. If there is text before the cursor (or we can't
			// tell), this is an old report about the previous text, for example, a message that was just sent.
			// The user is already typing the next one, so we must not delete it.
			if (mInputMode.isTyping() && (suggestionOps.isEmpty() || !textField.getStringBeforeCursor(1).isEmpty())) {
				return;
			}

			stopWaitingForSpaceTrimKey();
			mindReader.clearContext();
			if (!appHacks.acceptComposingTextOnCursorReset(mInputMode, suggestionOps, textField)) {
				suggestionOps.clear();
			}
			return;
		}

		// If the cursor moves while composing a word (usually, because the user has touched the screen outside the word), we must
		// end typing end accept the word. Otherwise, the cursor would jump back at the end of the word, after the next key press.
		// This is confusing from user perspective, so we want to avoid it.
		if (CursorOps.isMovedWhileTyping(newSelStart, newSelEnd, candidatesStart, candidatesEnd)) {
			stopWaitingForSpaceTrimKey();
			mInputMode.onCursorMove(suggestionOps.acceptIncomplete());
			mindReader.clearContext();
			return;
		}

		// Prevent deleting a space using the left arrow key, if the user has moved the cursor to another
		// location. This prevents undesired deletion of the space, in the middle of the text.
		if (CursorOps.isMovedFar(newSelStart, newSelEnd, oldSelStart, oldSelEnd)) {
			stopWaitingForSpaceTrimKey();
		}
	}


	protected void updateShiftStateDebounced(@Nullable String beforeCursor, boolean determineTextCase, boolean onlyWhenLetters) {
		if (shiftStateDebounceHandler == null) {
			shiftStateDebounceHandler = new Handler(Looper.getMainLooper());
		} else {
			shiftStateDebounceHandler.removeCallbacksAndMessages(null);
		}
		shiftStateDebounceHandler.postDelayed(() -> updateShiftState(beforeCursor, determineTextCase, onlyWhenLetters), SettingsStore.SHIFT_STATE_DEBOUNCE_TIME);
	}


	protected void updateShiftState(@Nullable String beforeCursor, boolean determineTextCase, boolean onlyWhenLetters) {
		if (onlyWhenLetters && !new Text(suggestionOps.getCurrent()).isAlphabetic()) {
			return;
		}

		if (determineTextCase) {
			beforeCursor = beforeCursor != null ? beforeCursor : textField.getStringBeforeCursor();
			mInputMode.determineNextWordTextCase(beforeCursor, -1);
		}

		getDisplayTextCase(mLanguage, mInputMode.getTextCase());
		setStatusIcon(mInputMode, mLanguage);
		mainView.renderDynamicKeys();
		if (!mainView.isTextEditingPaletteShown() && !mainView.isCommandPaletteShown()) {
			statusBar.setText(mInputMode);
		}
	}
}
