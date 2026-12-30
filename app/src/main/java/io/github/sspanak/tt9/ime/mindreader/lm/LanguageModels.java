package io.github.sspanak.tt9.ime.mindreader.lm;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

import java.io.FileNotFoundException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.sspanak.tt9.languages.Language;
import io.github.sspanak.tt9.languages.LanguageCollection;
import io.github.sspanak.tt9.languages.NullLanguage;
import io.github.sspanak.tt9.util.Logger;

/**
 * Keeps the static language models of the last used languages in memory. Most languages do not have
 * one. For them, get() and load() return null, and the callers must work without it.
 */
public class LanguageModels {
	private static final String LOG_TAG = LanguageModels.class.getSimpleName();
	private static final int MAX_LOADED = 2; // about 10 MB each

	@NonNull private static final HashSet<Integer> unavailable = new HashSet<>(); // guarded by "this"
	@NonNull private static volatile Map<Integer, NextWordModel> models = new LinkedHashMap<>(); // never modified, only replaced


	/**
	 * Returns the model, only if it is already loaded. Never blocks, so it is safe on any thread.
	 */
	@Nullable
	public static NextWordModel get(@Nullable Language language) {
		return language == null ? null : models.get(language.getId());
	}


	/**
	 * TT9 Plus: the other language to predict in, without switching to it. It is one of the enabled
	 * languages that has a model. Returns null if there is no such language, or it is not loaded yet.
	 */
	@Nullable
	public static Language getSecondLanguage(@Nullable Language first, @NonNull List<Integer> enabledLanguages) {
		if (get(first) == null) {
			return null;
		}

		for (int id : models.keySet()) {
			if (id != first.getId() && enabledLanguages.contains(id)) {
				return LanguageCollection.getLanguage(id);
			}
		}

		return null;
	}


	/**
	 * Loads the model of the given language, and the one for getSecondLanguage().
	 */
	@WorkerThread
	public static void load(@NonNull Context context, @NonNull Language language, @NonNull List<Integer> enabledLanguages) {
		if (load(context, language) == null) {
			return;
		}

		for (int id : enabledLanguages) {
			if (id != language.getId() && load(context, LanguageCollection.getLanguage(id)) != null) {
				return;
			}
		}
	}


	@Nullable
	@WorkerThread
	public static synchronized NextWordModel load(@NonNull Context context, @Nullable Language language) {
		if (language == null || language instanceof NullLanguage) {
			return null;
		}

		final int id = language.getId();
		final NextWordModel existing = models.get(id);
		if (existing != null || unavailable.contains(id)) {
			return existing;
		}

		final String path = getPath(language);
		if (path == null) {
			unavailable.add(id);
			return null;
		}

		final long start = System.currentTimeMillis();
		try (InputStream stream = context.getAssets().open(path)) {
			final NextWordModel model = NextWordModel.load(stream);
			model.setDigits(getDigitConverter(language));
			publish(id, model);
			Logger.d(LOG_TAG, "Loaded language model: " + path + " in " + (System.currentTimeMillis() - start) + " ms");
			return model;
		} catch (FileNotFoundException e) {
			Logger.d(LOG_TAG, "No language model for: " + language.getName());
		} catch (Exception | OutOfMemoryError e) {
			Logger.e(LOG_TAG, "Failed loading language model: " + path + ". " + e);
		}

		unavailable.add(id);
		return null;
	}


	private static void publish(int id, @NonNull NextWordModel model) {
		final LinkedHashMap<Integer, NextWordModel> newModels = new LinkedHashMap<>(models);
		while (newModels.size() >= MAX_LOADED) {
			newModels.remove(newModels.keySet().iterator().next());
		}
		newModels.put(id, model);
		models = newModels;
	}


	/**
	 * The models are next to the N-gram files, e.g. "es-ngrams.zip" -> "es-lm.bin"
	 */
	@Nullable
	private static String getPath(@NonNull Language language) {
		final String ngramsFile = language.getNgramsFile();
		return ngramsFile != null && ngramsFile.endsWith("-ngrams.zip") ? ngramsFile.replace("-ngrams.zip", "-lm.bin") : null;
	}


	/**
	 * Language.getDigitSequenceForWord() is not used here, because the main thread could modify the
	 * key layout meanwhile.
	 */
	@NonNull
	private static NextWordModel.DigitConverter getDigitConverter(@NonNull Language language) {
		final HashMap<Character, Character> keys = new HashMap<>();
		for (int key = 1; key <= 9; key++) {
			for (String letter : language.getKeyCharacters(key)) {
				if (letter.length() == 1) {
					keys.put(letter.charAt(0), (char) ('0' + key));
				}
			}
		}

		return word -> {
			final String lowerCaseWord = word.toLowerCase(language.getLocale());
			final StringBuilder digits = new StringBuilder(lowerCaseWord.length());
			for (int i = 0; i < lowerCaseWord.length(); i++) {
				final Character digit = keys.get(lowerCaseWord.charAt(i));
				if (digit == null) {
					return null;
				}
				digits.append(digit);
			}
			return digits.toString();
		};
	}
}
