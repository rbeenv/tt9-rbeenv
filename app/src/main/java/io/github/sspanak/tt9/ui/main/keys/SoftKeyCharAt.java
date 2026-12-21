package io.github.sspanak.tt9.ui.main.keys;

import android.content.Context;
import android.util.AttributeSet;

public class SoftKeyCharAt extends SoftKeyFnChar {
	public SoftKeyCharAt(Context context) { super(context); }
	public SoftKeyCharAt(Context context, AttributeSet attrs) { super(context, attrs); }
	public SoftKeyCharAt(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); }

	@Override protected String getKeyChar() { return "@"; }
}
