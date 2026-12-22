package io.github.sspanak.tt9.commands;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import io.github.sspanak.tt9.R;
import io.github.sspanak.tt9.ime.TraditionalT9;
import io.github.sspanak.tt9.ime.modes.InputModeKind;
import io.github.sspanak.tt9.ui.main.SymbolSets;

/**
 * TT9 Plus: the "SYM" key. Opens the panel with symbols and emojis. The layouts that have no panel show
 * the punctuation list in the suggestion bar instead.
 */
public class CmdShowSymbols implements Command {
	public static final String ID = "key_show_symbols";
	@Override public String getId() { return ID; }
	@Override public int getIcon() { return R.drawable.ic_fn_show_emojis; }
	@Override public int getName() { return R.string.function_show_symbols; }


	static boolean hasPanel(@Nullable TraditionalT9 tt9) {
		return tt9 != null && tt9.getMainView() != null && tt9.getSettings().isMainLayoutNumpad();
	}


	static boolean isPanelAvailable(@Nullable TraditionalT9 tt9) {
		return hasPanel(tt9) && !tt9.shouldBeOff() && !InputModeKind.isRecomposing(tt9.getInputMode());
	}


	static boolean showPanel(@NonNull TraditionalT9 tt9, int tab) {
		if (!isPanelAvailable(tt9) || tt9.getMainView() == null) {
			return false;
		}

		tt9.stopVoiceInput();
		tt9.finishCurrentWord();
		return tt9.getMainView().showSymbolPanel(tab);
	}


	@Override public boolean isAvailable(@Nullable TraditionalT9 tt9) {
		if (hasPanel(tt9)) {
			return isPanelAvailable(tt9);
		}

		return
			tt9 != null
			&& isAvailableStd(tt9)
			&& !InputModeKind.isNumeric(tt9.getInputMode())
			&& !InputModeKind.isRecomposing(tt9.getInputMode());
	}


	@Override
	public boolean run(@Nullable TraditionalT9 tt9) {
		if (tt9 == null || !isAvailable(tt9)) {
			return false;
		}

		if (showPanel(tt9, SymbolSets.TAB_SYMBOLS)) {
			return true;
		}

		if (InputModeKind.isNumeric(tt9.getInputMode())) {
			return false;
		}

		tt9.getSuggestionOps().cancelDelayedAccept();
		tt9.getSuggestionOps().acceptIncomplete(); // keep the word being typed
		tt9.getInputMode().loadSymbols();
		tt9.getSuggestions(0, null, null);
		return true;
	}
}
