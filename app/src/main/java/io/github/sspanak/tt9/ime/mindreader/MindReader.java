package io.github.sspanak.tt9.ime.mindreader;

import android.content.Context;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicLong;

import io.github.sspanak.tt9.db.mindreader.MindReaderStore;
import io.github.sspanak.tt9.db.words.DictionaryLoader;
import io.github.sspanak.tt9.hacks.InputType;
import io.github.sspanak.tt9.ime.mindreader.lm.LanguageMix;
import io.github.sspanak.tt9.ime.mindreader.lm.LanguageModels;
import io.github.sspanak.tt9.ime.mindreader.lm.LmTokenizer;
import io.github.sspanak.tt9.ime.mindreader.lm.NextWordModel;
import io.github.sspanak.tt9.ime.mindreader.lm.SuggestionBlender;
import io.github.sspanak.tt9.ime.modes.InputMode;
import io.github.sspanak.tt9.ime.modes.InputModeKind;
import io.github.sspanak.tt9.ime.modes.helpers.AutoTextCase;
import io.github.sspanak.tt9.ime.modes.helpers.Sequences;
import io.github.sspanak.tt9.languages.Language;
import io.github.sspanak.tt9.languages.LanguageKind;
import io.github.sspanak.tt9.preferences.settings.SettingsStore;
import io.github.sspanak.tt9.util.Logger;
import io.github.sspanak.tt9.util.Text;
import io.github.sspanak.tt9.util.TextTools;
import io.github.sspanak.tt9.util.Timer;
import io.github.sspanak.tt9.util.chars.Characters;

public class MindReader {
	private static final String LOG_TAG = MindReader.class.getSimpleName();

	// Replaces the revision of the factory N-grams, once they are no longer in the database.
	private static final String FACTORY_NGRAMS_REMOVED = "language-model-1";
	private static final int MAX_SUGGESTIONS = 8;

	private static volatile boolean clearCacheOnNextUse = false;

	// dependencies
	@Nullable private AutoTextCase autoTextCase;
	@Nullable private volatile Context context;
	@NonNull private final ExecutorService executor = Executors.newSingleThreadExecutor();
	@Nullable private SettingsStore settings;
	@NonNull public final MindReaderStats stats = MindReaderStats.getInstance();
	@Nullable private MindReaderStore store;

	private final AtomicLong completeRequestCount = new AtomicLong(Long.MIN_VALUE);
	private final AtomicLong guessRequestCount = new AtomicLong(Long.MIN_VALUE);

	// mind-reader state
	private boolean inputNotMindReadable = false;
	@NonNull MindReaderNgramList ngrams = new MindReaderNgramList(); // worker thread only
	@NonNull MindReaderDictionary dictionary = new MindReaderDictionary(); // worker thread only
	@NonNull final MindReaderContext wordContext = new MindReaderContext(SettingsStore.MIND_READER_MAX_NGRAM_SIZE); // worker thread only

	// output (shared with main thread)
	private volatile Runnable currentGuessHandler = () -> {};
	private volatile double loadingId = 0;
	private volatile int textCase = InputMode.CASE_UNDEFINED;
	private volatile List<String> words = List.of();


	public void init(@NonNull Context context) {
		this.context = context;
		store = new MindReaderStore(context);
	}


	public void destroy() {
		if (!executor.isShutdown()) {
			executor.shutdownNow();
		}
	}


	public static void clear() {
		clearCacheOnNextUse = true;
	}


	/**
	 * Clear the current dictionary and N-grams, as well as the timing records.
	 */
	@WorkerThread
	private void clearCache() {
		clearCacheOnNextUse = false;
		dictionary = new MindReaderDictionary(wordContext.language);
		ngrams = new MindReaderNgramList();
		stats.update(this).resetTimings();
	}


	/**
	 * Clear the current context and guesses. This should be called when the user finishes typing, and
	 * goes to a different app or an input field, where the current context is no longer relevant.
	 */
	public void clearContext() {
		if (isOff() || executor.isTerminated() || executor.isShutdown()) {
			return;
		}

		runInThread(this::clearContextSync);
	}


	@WorkerThread
	private void clearContextSync() {
		if (wordContext.setText("")) {
			words = List.of();
			Logger.d(LOG_TAG, "Mind reader context cleared");
		}
	}


	/**
	 * Get a copy of the current guesses, with the text case adjusted as it was set by setTextCase().
	 */
	@NonNull
	public ArrayList<String> getGuesses() {
		final List<String> snapshot = words;
		final ArrayList<String> copy = new ArrayList<>(snapshot);
		copy.replaceAll(this::adjustWordTextCase);
		return copy;
	}


	/**
	 * Get the loading ID of the current guess. This can be used to ignore outdated guesses.
	 */
	public double getLoadingId() {
		return loadingId;
	}


	/**
	 * Given the current context, get all possible completions of the words starting with the given
	 * number (e.g. if number=2, show completions starting with "a", "b", "c"). This is used when the
	 * user types the first letter of a word.
	 */
	public void complete(double loadingId, @NonNull InputMode inputMode, @NonNull String[] surroundingText, int number) {
		if (settings != null && !settings.getMindReadingComplete()) {
			return;
		}

		final String TIMER_TAG = LOG_TAG + Math.random();
		Timer.start(TIMER_TAG);

		this.loadingId = loadingId;
		final long requestVersion = completeRequestCount.incrementAndGet();

		if (inputNotMindReadable) {
			Timer.stop(TIMER_TAG);
			return;
		}

		runInThread(() -> {
			final Language language = wordContext.language;
			if (language == null) {
				Logger.w(LOG_TAG, "Cannot complete the current word: language is not set in the context.");
				Timer.stop(TIMER_TAG);
				return;
			}

			final String[] adjustedSurroundingText = MindReaderContext.handleStartOfSentenceInSurroundingText(language, surroundingText);
			final ArrayList<String> initialLetters = settings.getOrderedKeyChars(language, number);

			final Language secondLanguage = getSecondLanguage(language);
			if (secondLanguage != null) {
				initialLetters.addAll(settings.getOrderedKeyChars(secondLanguage, number));
			}

			if (initialLetters.isEmpty()) {
				Timer.stop(TIMER_TAG);
				return;
			}

			final boolean isContextMandatory = InputModeKind.isABC(inputMode) || language.isTranscribed() || language.hasSpaceBetweenWords() || wordContext.isEmpty();
			if (isContextMandatory && !setContextSync(inputMode, language, adjustedSurroundingText, null)) {
				Timer.stop(TIMER_TAG);
				return;
			}

			processContext(inputMode, false);

			final NextWordModel model = LanguageModels.get(language);
			final List<String> completions;
			if (model != null) {
				completions = predict(model, language, surroundingText[0], initialLetters, SettingsStore.MIND_READER_MAX_UNIGRAM_SUGGESTIONS);
			} else {
				completions = dictionary.getAll(
					ngrams.getNextTokens(dictionary, wordContext, SettingsStore.MIND_READER_MAX_AMOUNT_UNIGRAMS),
					initialLetters,
					SettingsStore.MIND_READER_MAX_UNIGRAM_SUGGESTIONS
				);
			}

			if (requestVersion != completeRequestCount.get()) {
				Timer.stop(TIMER_TAG);
				return;
			}

			words = List.copyOf(completions);

			final long time = Timer.stop(TIMER_TAG);
			stats.update(this).setCompleteTime(time);
			logState(time, words);

			currentGuessHandler.run();
		});
	}


	/**
	 * Given the current context, get all possible next words from the dictionary. This is used when
	 * the user has just typed a space, or in languages without spaces, when the user has just typed
	 * a word.
	 */
	public void guess(@NonNull InputMode inputMode, @NonNull String[] surroundingText, @Nullable String lastWord, @NonNull Runnable onComplete) {
		if (settings != null && !settings.getMindReadingGuess()) {
			return;
		}

		final String TIMER_TAG = LOG_TAG + Math.random();
		Timer.start(TIMER_TAG);

		loadingId = 0; // only needed when getting the results from complete(), but we reset it for consistency
		long requestVersion = guessRequestCount.incrementAndGet();

		if (inputNotMindReadable) {
			Timer.stop(TIMER_TAG);
			return;
		}

		runInThread(() -> {
			final Language language = wordContext.language;
			if (language == null) {
				Logger.w(LOG_TAG, "Cannot guess next word: language is not set in the context.");
				Timer.stop(TIMER_TAG);
				return;
			}

			final String[] adjustedSurroundingText = MindReaderContext.handleStartOfSentenceInSurroundingText(language, surroundingText);

			// Only attempt guessing if the context is valid and ends with a space. Otherwise, the guessed
			// composing text will appear joined with the last word, instead of as a new word.
			if (!setContextSync(inputMode, language, adjustedSurroundingText, lastWord) || (language.hasSpaceBetweenWords() && !TextTools.endsWithSpace(surroundingText[0]))) {
				Timer.stop(TIMER_TAG);
				return;
			}

			processContext(inputMode, true);

			final NextWordModel model = LanguageModels.get(language);
			List<String> guesses;
			if (model != null) {
				guesses = predict(model, language, surroundingText[0], null, MAX_SUGGESTIONS);
			} else if (wordContext.endsWithPunctuation()) {
				// don't be too eager to guess what comes after punctuation, emoji etc...
				guesses = new ArrayList<>();
			} else {
				guesses = dictionary.getAll(ngrams.getNextTokens(dictionary, wordContext), null, Integer.MAX_VALUE);
			}

			if (requestVersion != guessRequestCount.get()) {
				Timer.stop(TIMER_TAG);
				return;
			}

			words = List.copyOf(guesses);

			final long time = Timer.stop(TIMER_TAG);
			stats.update(this).setGuessTime(time);
			logState(time, words);

			onComplete.run();
		});
	}


	/**
	 * Predict the next word using both what the user has written before and the static language model.
	 * The context must be already set and processed.
	 */
	@NonNull
	@WorkerThread
	private List<String> predict(@NonNull NextWordModel model, @NonNull Language language, @NonNull String textBefore, @Nullable List<String> firstLetters, int limit) {
		final StringBuilder letters = firstLetters == null ? null : new StringBuilder();
		if (letters != null) {
			for (String letter : firstLetters) {
				letters.append(letter.toLowerCase(language.getLocale()));
			}
		}

		final String[] tokens = dictionary.getAll();
		final LinkedHashMap<String, Double> learned = new LinkedHashMap<>();
		for (Map.Entry<Integer, Double> token : ngrams.getLearnedTokens(dictionary, wordContext).entrySet()) {
			final String word = token.getKey() < tokens.length ? tokens[token.getKey()] : null;
			if (word != null && !word.isEmpty() && (letters == null || letters.indexOf(word.substring(0, 1).toLowerCase(language.getLocale())) >= 0)) {
				learned.put(word, token.getValue());
			}
		}

		final boolean isWholeText = textBefore.length() < SettingsStore.AUTO_ASSISTANCE_BEFORE_TEXT;
		final LanguageMix languages = new LanguageMix(model, LanguageModels.get(getSecondLanguage(language)), textBefore, isWholeText);
		return SuggestionBlender.blend(learned, languages.getNext(limit, letters == null ? null : letters.toString()), limit);
	}


	@NonNull
	private List<Integer> getEnabledLanguages() {
		return settings == null ? List.of() : settings.getEnabledLanguageIds();
	}


	/** TT9 Plus: see LanguageMix */
	@Nullable
	private Language getSecondLanguage(@Nullable Language language) {
		return LanguageModels.getSecondLanguage(language, getEnabledLanguages());
	}


	/**
	 * The language model has replaced the factory N-grams, but they are still in the database, mixed
	 * with the ones learned from the user. Remove only the first ones, so that they do not appear
	 * before the better predictions of the model. It is necessary only once per language.
	 */
	@WorkerThread
	private void removeFactoryNgrams(@NonNull Context context, @NonNull Language language) {
		if (settings == null || settings.areMindReaderFactoryNgramsImported(language, FACTORY_NGRAMS_REMOVED)) {
			return;
		}

		int removed = 0;
		if (ngrams.size() > 0) {
			final String sentenceSeparator = Characters.getChar(language, ".");
			final String prefix = sentenceSeparator != null ? sentenceSeparator : "";
			final HashSet<Long> factoryNgrams = new HashSet<>();
			for (String line : new NgramsFile(context, context.getAssets(), language).getLines()) {
				// the same as what seed() does for every line
				final String[] tokens = ContextTokenizer.tokenize(dictionary, language, prefix + line, null, SettingsStore.MIND_READER_MAX_NGRAM_SIZE);
				factoryNgrams.add(ngrams.getIndex(new MindReaderNgram(language, dictionary.getIndices(tokens))));
			}
			removed = ngrams.removeAll(factoryNgrams);
		}

		persistSync();
		settings.setMindReaderFactoryNgramsRevision(language, FACTORY_NGRAMS_REMOVED);
		Logger.d(LOG_TAG, "Removed " + removed + " factory N-grams for " + language.getName() + ". Remaining: " + ngrams.size());
	}


	private void loadLanguageModel(@Nullable Context context, @Nullable Language language) {
		if (context != null && language != null) {
			final List<Integer> enabledLanguages = getEnabledLanguages();
			if (LanguageModels.get(language) == null || LanguageModels.getSecondLanguage(language, enabledLanguages) == null) {
				runInThread(() -> LanguageModels.load(context, language, enabledLanguages));
			}
		}
	}


	@MainThread
	public MindReader seed(@NonNull Context context, @Nullable Language language) {
		loadLanguageModel(context, language); // init() may have not finished when setLanguage() was called

		if (isOff() || language == null) {
			return this;
		}

		runInThread(() -> {
			if (!language.equals(wordContext.language)) {
				Logger.e(LOG_TAG, "Cannot import MindReader factory N-grams. Language is not set. Use setLanguage() first.");
				return;
			}

			if (LanguageModels.get(language) != null) {
				removeFactoryNgrams(context, language);
				return;
			}

			final String TIMER_TAG = LOG_TAG + Math.random();
			Timer.start(TIMER_TAG);

			final String sentenceSeparator = Characters.getChar(language, ".");
			final String prefix = sentenceSeparator != null ? sentenceSeparator : "";
			final NgramsFile ngramsFile = new NgramsFile(context, context.getAssets(), language);

			if (settings == null || settings.areMindReaderFactoryNgramsImported(language, ngramsFile.getRevision())) {
				Logger.d(LOG_TAG, "Factory N-grams for " + language.getName() + " are up-to-date. Import stopped after: " + Timer.stop(TIMER_TAG) + " ms");
				return;
			}

			boolean imported = false;
			for (String ngram : ngramsFile.getLines()) {
				if (DictionaryLoader.isRunning()) {
					clearContextSync();
					Logger.d(LOG_TAG, "Aborting MindReader factory N-grams import due to dictionary loading, to prevent invalid results. Stopped after: " + Timer.stop(TIMER_TAG) + " ms");
					return;
				}

				if (language.hasSpaceBetweenWords()) {
					setContextSync(null, language, new String[]{prefix + ngram, ""}, null);
				} else {
					wordContext.setTokens(ngram.split(" "));
				}

				processContext(null, true);
				imported = true;
			}

			if (imported) {
				settings.setMindReaderFactoryNgramsRevision(language, ngramsFile.getRevision());
			}

			clearContextSync();

			long time = Timer.stop(TIMER_TAG);
			stats.update(this).setSeedTime(time);
			Logger.d(LOG_TAG, "Imported " + ngrams.size() + " factory N-grams and " + dictionary.size() + " tokens for " + language.getName() + " in: " + time + " ms");
		});

		return this;
	}


	/**
	 * Same as persistSync() but runs asynchronously and can be used from the main thread.
	 */
	public void persist() {
		runInThread(this::persistSync);
	}


	/**
	 * Save the dictionary and the n-grams for the current language to the database.
	 */
	@WorkerThread
	private void persistSync() {
		if (store != null) {
			store.save(wordContext.language, ngrams, dictionary);
		}
	}


	/**
	 * Load the dictionary and the n-grams for the given language from the database.
	 */
	@WorkerThread
	private void restoreSync(@NonNull Language language) {
		if (store != null) {
			dictionary = store.loadDictionary(language);
			ngrams = store.loadNgrams(language);
		}
	}


	/**
	 * Set and potentially save the current context, without guessing anything.
	 */
	public void setContext(@Nullable InputMode inputMode, @NonNull Language language, @NonNull String[] surroundingText, @Nullable String lastWord) {
		if (isOff()) {
			return;
		}

		final String TIMER_TAG = LOG_TAG + Math.random();
		Timer.start(TIMER_TAG);

		if (inputNotMindReadable) {
			Timer.stop(TIMER_TAG);
			return;
		}

		final String[] adjustedSurroundingText = MindReaderContext.handleStartOfSentenceInSurroundingText(language, surroundingText);

		runInThread(() -> {
			if (setContextSync(inputMode, language, adjustedSurroundingText, lastWord)) {
				processContext(inputMode, true);

				final long time = Timer.stop(TIMER_TAG);
				stats.update(this).setChangeContextTime(time);
				logState(time, null);
			} else {
				Timer.stop(TIMER_TAG);
			}
		});
	}


	/**
	 * Set a handler to be called when the current guesses are updated.
	 */
	public MindReader setCurrentGuessHandler(@Nullable Runnable handler) {
		currentGuessHandler = handler == null ? () -> {} : handler;
		return this;
	}


	public void setInputType(@Nullable InputType inputType) {
		if (isOff()) {
			return;
		}

		autoTextCase = settings != null ? new AutoTextCase(settings, new Sequences(), inputType) : null;
		inputNotMindReadable = inputType == null || inputType.notMindReadableText(settings);

		if (inputNotMindReadable) {
			Logger.d(LOG_TAG, "The current input field is not mind-readable.");
		}
	}


	/**
	 * Clear the current context and cache, and load the dictionary and N-grams for the given language.
	 */
	public MindReader setLanguage(@NonNull Language language) {
		// The language model is also used for sorting the ordinary suggestions, so we need it even when
		// mind reading is off.
		loadLanguageModel(context, language);

		if (isOff()) {
			return this;
		}

		runInThread(() -> {
			if (language.equals(wordContext.language)) {
				return;
			}

			// statistics
			final String TIMER_TAG = LOG_TAG + Math.random();
			final String oldLanguageName = wordContext.language != null ? wordContext.language.getName() : "null";

			Timer.start(TIMER_TAG);

			persistSync();
			restoreSync(language);

			clearContextSync();
			wordContext.setLanguage(language);

			// save statistics and log
			final long time = Timer.stop(TIMER_TAG);
			stats
				.update(this)
				.setChangeLanguageTime(time);
			if (store != null) {
				stats.setDbTimes(store.getLastLoadNgramsTime(), store.getLastLoadTokensTime(), store.getLastSaveNgramsTime(), store.getLastSaveTokensTime());
			}
			Logger.d(LOG_TAG, "Language changed from " + oldLanguageName + " to " + language.getName() + ". Time: " + time + " ms");
		});

		return this;
	}


	public void setSettings(@NonNull SettingsStore settings) {
		this.settings = settings;
	}


	/**
	 * Set the preferred text case the next time getGuesses() is called.
	 */
	public MindReader setTextCase(int rawTextCase) {
		textCase = rawTextCase;
		return this;
	}


	@WorkerThread
	private boolean setContextSync(@Nullable InputMode inputMode, @NonNull Language language, @NonNull String[] surroundingText, @Nullable String lastWord) {
		if (isOff()) {
			return false;
		}

		if (clearCacheOnNextUse) {
			clearCache();
		}

		if (surroundingText.length < 2 || !surroundingText[1].trim().isEmpty()) {
			wordContext.setText("");
			return false;
		} else if (InputModeKind.isABC(inputMode)) {
			return
				(
					(TextTools.isSingleCodePoint(lastWord) && Character.isWhitespace(lastWord.codePointAt(0)))
					|| TextTools.endsWithSpace(surroundingText[0])
				)
				&& wordContext.setText(surroundingText[0])
				&& (lastWord == null || wordContext.appendText(surroundingText[0], lastWord, false));
		} else if (LanguageKind.usesSpaceAsPunctuation(language)) {
			return wordContext.appendText(surroundingText[0], lastWord, true);
		} else {
			return wordContext.setText(surroundingText[0]);
		}
	}


	/**
	 * Extract meaningful words from the current context and save them in the dictionary and N-grams.
	 * They can be used for guessing in the future.
	 */
	@WorkerThread
	private void processContext(@Nullable InputMode inputMode, boolean saveContext) {
		if (isOff()) {
			return;
		}

		dictionary.addAll(wordContext.language, wordContext.tokenize(dictionary, LanguageModels.get(wordContext.language), LanguageModels.get(getSecondLanguage(wordContext.language))));
		if (saveContext && wordContext.shouldAutoSave(inputMode)) {
			ngrams.add(wordContext.toNgram(dictionary));
		}
	}


	private String adjustWordTextCase(@NonNull String word) {
		if (autoTextCase == null || (wordContext.language != null && !wordContext.language.hasUpperCase())) {
			return word;
		}

		// "I", "I'm", "I'll"... are always the same, no matter how the sentence starts
		if (textCase != InputMode.CASE_UPPER && (LanguageKind.isEnglish(wordContext.language) || LanguageKind.isEnglish(getSecondLanguage(wordContext.language))) && (word.equals("I") || word.startsWith("I'"))) {
			return word;
		}

		return autoTextCase.adjustSuggestionTextCase(new Text(wordContext.language, word), textCase);
	}


	protected boolean isOff() {
		final boolean off = settings == null || !settings.getMindReading() || settings.isMainLayoutStealth();
		stats.setOff(off);
		return off;
	}


	private void logState(long processingTime, @Nullable List<String> words) {
		if (!Logger.isDebugLevel()) {
			return;
		}

		StringBuilder log = new StringBuilder();
		log
			.append("===== Mind Reading Summary =====")
			.append("\ncontext: ").append(wordContext);

		if (Logger.isVerboseLevel()) {
			log
				.append("\nN-grams: ").append(ngrams)
				.append("\ndictionary: ").append(dictionary);
		}

		if (processingTime >= 0) {
			log.append("\nTime: ").append(processingTime).append(" ms");
		}

		log.append('\n').append(words == null ? "No words" : words);

		Logger.d(LOG_TAG, log.toString());
	}


	private void runInThread(@NonNull Runnable runnable) {
		if (executor.isShutdown() || executor.isTerminated()) {
			Logger.e(LOG_TAG, "Mind reading is not possible. The background thread executor is shutdown.");
			return;
		}

		try {
			executor.execute(() -> {
				try {
					runnable.run();
				} catch (Exception e) {
					Logger.ex(LOG_TAG, "Error in MindReader task.", e);
				}
			});
		} catch (RejectedExecutionException e) {
			Logger.e(LOG_TAG, "Failed running async MindReader task. " + e);
		}
	}
}
