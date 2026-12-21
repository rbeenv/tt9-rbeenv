package io.github.sspanak.tt9.ui.main.keys;

import android.content.Context;
import android.util.AttributeSet;

public class SoftKeyCharInvertedQuestion extends SoftKeyFnChar {
	public SoftKeyCharInvertedQuestion(Context context) { super(context); }
	public SoftKeyCharInvertedQuestion(Context context, AttributeSet attrs) { super(context, attrs); }
	public SoftKeyCharInvertedQuestion(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); }

	@Override protected String getKeyChar() { return "¿"; }
}
