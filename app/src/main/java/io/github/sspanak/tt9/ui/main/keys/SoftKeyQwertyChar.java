package io.github.sspanak.tt9.ui.main.keys;

import android.content.Context;
import android.util.AttributeSet;

import androidx.annotation.NonNull;

import io.github.sspanak.tt9.ui.Vibration;

/**
 * TT9 Plus: a punctuation key on the QWERTY keyboard. "android:tag" contains two characters: for pressing
 * and for holding it.
 */
public class SoftKeyQwertyChar extends SoftKeyText {
	public SoftKeyQwertyChar(Context context) { super(context); }
	public SoftKeyQwertyChar(Context context, AttributeSet attrs) { super(context, attrs); }
	public SoftKeyQwertyChar(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); }


	@NonNull
	private String getChar(int position) {
		if (position == 0 && ",!".equals(getTag()) && tt9 != null && tt9.getInputType().isEmail()) {
			return "@";
		}
		return getTag() instanceof String tag && tag.length() > position ? tag.substring(position, position + 1) : "";
	}


	private boolean type(@NonNull String character) {
		return tt9 != null && !character.isEmpty() && (tt9.onText(character, false) || tt9.onSymbol(character));
	}


	@Override protected boolean shouldHide() { return false; }
	@Override protected String getKeyChar() { return getChar(0); }
	@Override protected String getHoldText() { return getChar(1); }
	@Override protected boolean handleRelease() { return type(getChar(0)); }


	@Override
	protected void handleHold() {
		preventRepeat();
		if (type(getChar(1))) {
			vibrate(Vibration.getHoldVibration());
		}
	}
}
