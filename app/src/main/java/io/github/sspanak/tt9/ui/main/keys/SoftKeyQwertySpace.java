package io.github.sspanak.tt9.ui.main.keys;

import android.content.Context;
import android.util.AttributeSet;

import io.github.sspanak.tt9.commands.CmdNextLanguage;
import io.github.sspanak.tt9.ui.Vibration;

/**
 * TT9 Plus: the space bar of the QWERTY keyboard. Holding or swiping it changes the language.
 */
public class SoftKeyQwertySpace extends SoftKeyNumber0Long {
	private final CmdNextLanguage nextLanguage = new CmdNextLanguage();

	public SoftKeyQwertySpace(Context context) { super(context); }
	public SoftKeyQwertySpace(Context context, AttributeSet attrs) { super(context, attrs); }
	public SoftKeyQwertySpace(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); }

	@Override protected boolean shouldHide() { return false; }
	@Override public boolean isHoldEnabled() { return nextLanguage.isAvailable(tt9); }
	@Override protected String getHoldText() { return null; }


	@Override
	protected void handleHold() {
		preventRepeat();
		if (!isHoldEnabled()) {
			handleRelease();
		} else if (nextLanguage.run(tt9)) {
			vibrate(Vibration.getHoldVibration());
		}
	}
}
