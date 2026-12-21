package io.github.sspanak.tt9.ui.main.keys;

import android.content.Context;
import android.util.AttributeSet;

/**
 * TT9 Plus: a function-column key that types one fixed character, like the ¡ ¿ @ column of the
 * TouchPal / TyNi layouts.
 */
abstract public class SoftKeyFnChar extends BaseSoftKeyWithIcons {
	public SoftKeyFnChar(Context context) { super(context); }
	public SoftKeyFnChar(Context context, AttributeSet attrs) { super(context, attrs); }
	public SoftKeyFnChar(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); }

	abstract protected String getKeyChar();

	@Override protected boolean handleRelease() { return tt9 != null && tt9.onText(getKeyChar(), false); }
	@Override protected String getTitle() { return getKeyChar(); }
	@Override protected String getAccessibilityText() { return getKeyChar(); }
}
