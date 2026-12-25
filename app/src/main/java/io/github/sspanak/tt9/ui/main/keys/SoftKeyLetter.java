package io.github.sspanak.tt9.ui.main.keys;

import android.content.Context;
import android.util.AttributeSet;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import io.github.sspanak.tt9.languages.Language;
import io.github.sspanak.tt9.preferences.settings.SettingsStore;
import io.github.sspanak.tt9.ui.Vibration;

/**
 * TT9 Plus: a letter on the QWERTY keyboard, set as "android:tag" in the layout. Holding it types the same
 * letter with an accent.
 */
public class SoftKeyLetter extends SoftKey {
	public SoftKeyLetter(Context context) { super(context); }
	public SoftKeyLetter(Context context, AttributeSet attrs) { super(context, attrs); }
	public SoftKeyLetter(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); }


	@Override
	protected void initColors(@NonNull SettingsStore settings) {
		backgroundColor = settings.getKeyBackgroundColor();
		borderColor = settings.getKeyBorderColor();
		cornerElementColor = settings.getKeyCornerElementColor();
		rippleColor = settings.getKeyRippleColor();
		textColor = settings.getKeyTextColor();
	}


	@NonNull
	private String getLetter() {
		return getTag() instanceof String ? (String) getTag() : "";
	}


	private boolean isLetterOfLanguage(@NonNull String letter) {
		final Language language = tt9 != null ? tt9.getLanguage() : null;
		for (int key = 2; language != null && key <= 9; key++) {
			if (language.getKeyCharacters(key).contains(letter)) {
				return true;
			}
		}
		return false;
	}


	@Nullable
	private String getHoldLetter() {
		return switch (getLetter()) {
			case "a" -> "á";
			case "e" -> "é";
			case "i" -> "í";
			case "o" -> "ó";
			case "u" -> "ú";
			case "y" -> "ü";
			case "c" -> "ç";
			case "n" -> isLetterOfLanguage("ñ") ? null : "ñ";
			default -> null;
		};
	}


	@NonNull
	private String toVisibleCase(@NonNull String letter) {
		return tt9 != null && tt9.getLanguage() != null && tt9.isNextLetterUpperCase() ? letter.toUpperCase(tt9.getLanguage().getLocale()) : letter;
	}


	@Override protected boolean allowTwoStepInAccessibility() { return false; }
	@Override public boolean isDynamic() { return true; } // the letters change along with Shift
	@Override public boolean isHoldEnabled() { return getHoldLetter() != null; }
	@Override protected String getTitle() { return toVisibleCase(getLetter()); }


	@Override
	protected String getHoldText() {
		final String letter = getHoldLetter();
		return letter == null ? null : toVisibleCase(letter);
	}


	@Override
	protected void handleHold() {
		preventRepeat();
		final String letter = getHoldLetter();
		if (validateTT9Handler() && tt9.onLetter(letter == null ? getLetter() : letter) && letter != null) {
			vibrate(Vibration.getHoldVibration());
		}
	}


	@Override
	protected boolean handleRelease() {
		return validateTT9Handler() && tt9.onLetter(getLetter());
	}


	@Override
	public void render() {
		// this one is not on the English keyboard
		if (getLetter().equals("ñ")) {
			getOverlayWrapper();
			if (overlay != null) {
				overlay.setVisibility(isLetterOfLanguage("ñ") ? VISIBLE : GONE);
			}
		}

		setEnabled(tt9 != null && !tt9.isVoiceInputActive());
		super.render();
	}
}
