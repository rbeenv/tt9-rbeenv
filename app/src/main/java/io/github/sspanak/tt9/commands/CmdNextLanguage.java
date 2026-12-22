package io.github.sspanak.tt9.commands;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;

import io.github.sspanak.tt9.R;
import io.github.sspanak.tt9.ime.TraditionalT9;
import io.github.sspanak.tt9.ui.dialogs.ChangeLanguageDialog;

public class CmdNextLanguage implements Command {
	public static final String ID = "key_next_language";
	public String getId() { return ID; }
	public int getIcon() { return R.drawable.ic_fn_next_language; }
	public int getName() { return R.string.function_next_language; }


	@Override
	public boolean isAvailable(@Nullable TraditionalT9 tt9) {
		return
			tt9 != null
			&& !tt9.shouldBeOff()
			&& tt9.getSettings().areEnabledLanguagesMoreThanN(1)
			// TT9 Plus: 123 mode is fine, only the numeric fields have no use for a language
			&& !tt9.isInputTypeNumeric()
			&& !tt9.isInputTypePhone();
	}


	public boolean run(@Nullable TraditionalT9 tt9) {
		return run(tt9, false);
	}


	/**
	 * TT9 Plus: "backward" selects the previous language, when switching directly.
	 */
	public boolean run(@Nullable TraditionalT9 tt9, boolean backward) {
		if (tt9 == null) {
			return false;
		}

		tt9.getSuggestionOps().cancelDelayedAccept();
		tt9.stopVoiceInput();

		if (tt9.getSettings().getQuickSwitchLanguage() || !new ChangeLanguageDialog(tt9, tt9::setLang).show()) {
			ArrayList<Integer> enabledLanguages = tt9.getSettings().getEnabledLanguageIds();
			tt9.setLang(
				getNextLang(enabledLanguages, tt9.getLanguage() != null ? tt9.getLanguage().getId() : -1, backward)
			);
		}

		return true;
	}


	private int getNextLang(@NonNull ArrayList<Integer> enabledLanguages, int currentLangId, boolean backward) {
		final int size = enabledLanguages.size();
		final int current = enabledLanguages.indexOf(currentLangId);
		final int next = backward && current >= 0 ? (current - 1 + size) % size : (current + 1) % size;
		return enabledLanguages.get(next);
	}
}
