package io.github.sspanak.tt9.ui.main.keys;

import android.content.Context;
import android.util.AttributeSet;

import io.github.sspanak.tt9.commands.CmdNextLanguage;
import io.github.sspanak.tt9.ime.TraditionalT9;
import io.github.sspanak.tt9.ui.Vibration;
import io.github.sspanak.tt9.util.chars.Characters;

/**
 * TT9 Plus: the long space bar shows the current language ("‹ ES ›" above the space sign), and swiping
 * left or right on it changes the language, like on the Samsung keyboard.
 */
public class SoftKeyNumber0Long extends SoftKeyNumber0 {
	private final CmdNextLanguage nextLanguage = new CmdNextLanguage();

	public SoftKeyNumber0Long(Context context) { super(context); }
	public SoftKeyNumber0Long(Context context, AttributeSet attrs) { super(context, attrs); }
	public SoftKeyNumber0Long(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); }


	@Override
	public void setTT9(TraditionalT9 tt9) {
		super.setTT9(tt9);
		isSwipeable = isSwipeable || isLanguageSwipeOn();
	}


	private boolean isLanguageSwipeOn() {
		return tt9 != null && !tt9.getSettings().getMoveCursorWithSpace() && nextLanguage.isAvailable(tt9);
	}


	/**
	 * There is no vertical gesture, so moving the finger up or down is still a normal key press.
	 */
	@Override
	protected float getSwipeYThreshold() {
		return Integer.MAX_VALUE;
	}


	/**
	 * The key is several times wider than the rest, so half of it would be too much for a quick swipe.
	 */
	@Override
	protected float getSwipeXThreshold() {
		return isLanguageSwipeOn() && getWidth() > 0 ? getWidth() * 0.15f : super.getSwipeXThreshold();
	}


	@Override
	protected void handleEndSwipeX(float position, float delta) {
		if (!isLanguageSwipeOn()) {
			super.handleEndSwipeX(position, delta);
		} else if (Math.abs(delta) >= SWIPE_X_THRESHOLD && nextLanguage.run(tt9, delta > 0)) {
			vibrate(Vibration.getHoldVibration());
		}
	}


	@Override
	protected boolean handleRelease() {
		// do not type a space after changing the language
		return (isLanguageSwipeOn() && !notSwiped()) || super.handleRelease();
	}


	@Override
	protected String getTitle() {
		final String title = super.getTitle();
		if (!Characters.SPACE.equals(title) || tt9 == null || tt9.getLanguage() == null || !tt9.getSettings().areEnabledLanguagesMoreThanN(1)) {
			return title;
		}
		return "‹ " + tt9.getLanguage().getCode().toUpperCase(tt9.getLanguage().getLocale()) + " ›\n" + title;
	}


	@Override
	protected String getAccessibilityText() {
		final String text = super.getAccessibilityText();
		return text == null && tt9 != null && tt9.getLanguage() != null ? tt9.getLanguage().getName() : text;
	}


	@Override
	protected float getTitleScale() {
		final String title = getTitle();
		if (title != null && title.contains("\n")) {
			return 0.8f * Math.min(1, getTT9Height()) * getScreenSizeScale();
		}
		return super.getTitleScale();
	}
}
