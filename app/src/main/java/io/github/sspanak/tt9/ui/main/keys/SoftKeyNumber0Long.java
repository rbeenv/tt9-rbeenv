package io.github.sspanak.tt9.ui.main.keys;

import io.github.sspanak.tt9.util.chars.Characters;

import android.content.Context;
import android.util.AttributeSet;

public class SoftKeyNumber0Long extends SoftKeyNumber0 {
	public SoftKeyNumber0Long(Context context) { super(context); }
	public SoftKeyNumber0Long(Context context, AttributeSet attrs) { super(context, attrs); }
	public SoftKeyNumber0Long(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); }


	/**
	 * TT9 Plus: show the current language on the space bar ("ES" above the space sign), like on
	 * TouchPal / TyNi. Hold the input mode key to change it.
	 */
	@Override
	protected String getTitle() {
		final String title = super.getTitle();
		if (!Characters.SPACE.equals(title) || tt9 == null || tt9.getLanguage() == null || !tt9.getSettings().areEnabledLanguagesMoreThanN(1)) {
			return title;
		}
		return tt9.getLanguage().getCode().toUpperCase(tt9.getLanguage().getLocale()) + "\n" + title;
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
