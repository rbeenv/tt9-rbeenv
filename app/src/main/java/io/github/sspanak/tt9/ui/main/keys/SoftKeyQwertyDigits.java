package io.github.sspanak.tt9.ui.main.keys;

import android.content.Context;
import android.util.AttributeSet;

import io.github.sspanak.tt9.ime.modes.InputMode;

/**
 * TT9 Plus: switches from the QWERTY keyboard to the number keys. The "123" key there goes back to the
 * letters.
 */
public class SoftKeyQwertyDigits extends SoftKey {
	public SoftKeyQwertyDigits(Context context) { super(context); }
	public SoftKeyQwertyDigits(Context context, AttributeSet attrs) { super(context, attrs); }
	public SoftKeyQwertyDigits(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); }


	@Override protected String getTitle() { return "123"; }
	@Override protected float getTitleScale() { return super.getTitleScale() * 0.8f; }


	@Override
	protected boolean handleRelease() {
		if (!validateTT9Handler()) {
			return false;
		}
		tt9.setInputMode(InputMode.MODE_123);
		return true;
	}


	@Override
	protected void handleHold() {
		preventRepeat();
		handleRelease();
	}
}
