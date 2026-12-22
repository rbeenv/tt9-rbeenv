package io.github.sspanak.tt9.ui.main.keys;

import android.content.Context;
import android.util.AttributeSet;

import androidx.annotation.NonNull;

import io.github.sspanak.tt9.commands.CmdShowSymbols;
import io.github.sspanak.tt9.preferences.settings.SettingsStore;
import io.github.sspanak.tt9.ui.UI;
import io.github.sspanak.tt9.ui.Vibration;
import io.github.sspanak.tt9.util.chars.Characters;

/**
 * TT9 Plus: a function-column key whose characters the user chooses in Settings, like the
 * ¡ ¿ ? SYM column of the TouchPal / TyNi layouts.
 * <p>
 * The settings screen separates both texts with a new line, so they can be anything, even phrases. The
 * older form is "tap hold", for example "¡ !" (tap types "¡", hold types "!"). Without
 * a space, the first character is the tap and the rest is the hold: "¡!" works the same. The
 * special value "SYM" opens the panel with symbols and emojis.
 */
abstract public class SoftKeyCustomChar extends BaseSoftKeyWithIcons {
	private static final int MAX_TITLE_LENGTH = 5;
	private static final int MAX_HOLD_TEXT_LENGTH = 3;

	private final CmdShowSymbols showSymbols = new CmdShowSymbols();

	public SoftKeyCustomChar(Context context) { super(context); }
	public SoftKeyCustomChar(Context context, AttributeSet attrs) { super(context, attrs); }
	public SoftKeyCustomChar(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); }

	/** 1 to 4 */
	abstract protected int getSlot();


	@NonNull
	private String getSpec() {
		return tt9 != null ? tt9.getSettings().getCustomKey(getSlot()) : "";
	}


	private boolean isSymbols() {
		return SettingsStore.CUSTOM_KEY_SYMBOLS.equalsIgnoreCase(getSpec().trim());
	}


	/** @return {tap, hold}, both possibly empty */
	@NonNull
	public static String[] parse(@NonNull String spec) {
		final int separator = spec.indexOf('\n');
		if (separator != -1) {
			return new String[] {spec.substring(0, separator), spec.substring(separator + 1)};
		}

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


	/**
	 * 123 mode refuses anything that is not ASCII, such as "¿", so type it directly then.
	 */
	private boolean type(@NonNull String text) {
		if (tt9 != null && text.codePointCount(0, text.length()) > 1) {
			return tt9.onSymbol(text); // words, phrases and emojis must be typed as they are
		}
		return tt9 != null && !text.isEmpty() && (tt9.onText(text, false) || tt9.onSymbol(text));
	}


	@Override
	protected boolean handleRelease() {
		if (tt9 == null) {
			return false;
		}

		if (isSymbols()) {
			return showSymbols.run(tt9);
		}

		return type(parse(getSpec())[0]);
	}


	@Override
	protected void handleHold() {
		preventRepeat();
		if (tt9 == null) {
			return;
		}

		if (isSymbols()) {
			vibrate(Vibration.getHoldVibration());
			UI.showSettingsScreen(tt9, "LeftKeys");
			return;
		}

		if (type(parse(getSpec())[1])) {
			vibrate(Vibration.getHoldVibration());
		}
	}


	@Override
	public boolean isHoldEnabled() {
		return isSymbols() || !parse(getSpec())[1].isEmpty();
	}


	@Override
	protected String getTitle() {
		if (isSymbols()) {
			return SettingsStore.CUSTOM_KEY_SYMBOLS;
		}
		return shorten(Characters.getCharReadable(parse(getSpec())[0]), MAX_TITLE_LENGTH);
	}


	@Override
	protected String getHoldText() {
		return isSymbols() ? null : shorten(Characters.getCharReadable(parse(getSpec())[1]), MAX_HOLD_TEXT_LENGTH);
	}


	@Override
	protected String getAccessibilityText() {
		return isSymbols() ? getTitle() : parse(getSpec())[0];
	}


	@NonNull
	private static String shorten(@NonNull String text, int maxLength) {
		return text.codePointCount(0, text.length()) <= maxLength ? text : text.substring(0, text.offsetByCodePoints(0, maxLength - 1)) + "…";
	}
}
