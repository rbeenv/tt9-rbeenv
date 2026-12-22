package io.github.sspanak.tt9.ui.main.keys;

import android.content.Context;
import android.util.AttributeSet;

import androidx.annotation.NonNull;

import io.github.sspanak.tt9.commands.CmdShowSymbols;
import io.github.sspanak.tt9.preferences.settings.SettingsStore;
import io.github.sspanak.tt9.util.chars.Characters;

/**
 * TT9 Plus: a function-column key whose characters the user chooses in Settings, like the
 * ¡ ¿ ? SYM column of the TouchPal / TyNi layouts.
 * <p>
 * The setting has the form "tap hold", for example "¡ !" (tap types "¡", hold types "!"). Without
 * a space, the first character is the tap and the rest is the hold: "¡!" works the same. The
 * special value "SYM" opens the list of symbols in the suggestion bar.
 */
abstract public class SoftKeyCustomChar extends BaseSoftKeyWithIcons {
	private final CmdShowSymbols showSymbols = new CmdShowSymbols();

	public SoftKeyCustomChar(Context context) { super(context); }
	public SoftKeyCustomChar(Context context, AttributeSet attrs) { super(context, attrs); }
	public SoftKeyCustomChar(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); }

	/** 1 to 4 */
	abstract protected int getSlot();


	@NonNull
	private String getSpec() {
		return tt9 != null ? tt9.getSettings().getCustomKey(getSlot()).trim() : "";
	}


	private boolean isSymbols() {
		return SettingsStore.CUSTOM_KEY_SYMBOLS.equalsIgnoreCase(getSpec());
	}


	/** @return {tap, hold}, both possibly empty */
	@NonNull
	static String[] parse(@NonNull String spec) {
		spec = spec.trim();
		if (spec.isEmpty()) {
			return new String[] {"", ""};
		}

		final String[] parts = spec.split("\\s+", 2);
		if (parts.length == 2) {
			return new String[] {parts[0], parts[1].trim()};
		}

		final int firstLength = Character.charCount(spec.codePointAt(0));
		return new String[] {spec.substring(0, firstLength), spec.substring(firstLength)};
	}


	@Override
	protected boolean handleRelease() {
		if (tt9 == null) {
			return false;
		}

		if (isSymbols()) {
			return showSymbols.run(tt9);
		}

		final String tap = parse(getSpec())[0];
		return !tap.isEmpty() && tt9.onText(tap, false);
	}


	@Override
	protected void handleHold() {
		preventRepeat();
		if (tt9 == null || isSymbols()) {
			return;
		}

		final String hold = parse(getSpec())[1];
		if (!hold.isEmpty()) {
			tt9.onText(hold, false);
		}
	}


	@Override
	public boolean isHoldEnabled() {
		return !isSymbols() && !parse(getSpec())[1].isEmpty();
	}


	@Override
	protected String getTitle() {
		if (isSymbols()) {
			return SettingsStore.CUSTOM_KEY_SYMBOLS;
		}
		return Characters.getCharReadable(parse(getSpec())[0]);
	}


	@Override
	protected String getHoldText() {
		return isSymbols() ? null : Characters.getCharReadable(parse(getSpec())[1]);
	}


	@Override
	protected String getAccessibilityText() {
		return getTitle();
	}
}
