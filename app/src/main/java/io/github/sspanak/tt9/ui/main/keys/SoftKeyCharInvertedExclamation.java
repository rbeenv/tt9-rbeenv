package io.github.sspanak.tt9.ui.main.keys;

import android.content.Context;
import android.util.AttributeSet;

public class SoftKeyCharInvertedExclamation extends SoftKeyFnChar {
	public SoftKeyCharInvertedExclamation(Context context) { super(context); }
	public SoftKeyCharInvertedExclamation(Context context, AttributeSet attrs) { super(context, attrs); }
	public SoftKeyCharInvertedExclamation(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); }

	@Override protected String getKeyChar() { return "¡"; }
}
