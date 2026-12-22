package io.github.sspanak.tt9.commands;

import androidx.annotation.Nullable;

import io.github.sspanak.tt9.R;
import io.github.sspanak.tt9.ime.TraditionalT9;
import io.github.sspanak.tt9.ime.modes.InputModeKind;

/**
 * TT9 Plus: the "SYM" key. Shows the punctuation and symbol list in the suggestion bar.
 */
public class CmdShowSymbols implements Command {
	public static final String ID = "key_show_symbols";
	@Override public String getId() { return ID; }
	@Override public int getIcon() { return R.drawable.ic_fn_show_emojis; }
	@Override public int getName() { return R.string.function_show_emojis; }


	@Override public boolean isAvailable(@Nullable TraditionalT9 tt9) {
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

		tt9.getSuggestionOps().cancelDelayedAccept();
		tt9.getSuggestionOps().acceptIncomplete(); // keep the word being typed
		tt9.getInputMode().loadSymbols();
		tt9.getSuggestions(0, null, null);
		return true;
	}
}
