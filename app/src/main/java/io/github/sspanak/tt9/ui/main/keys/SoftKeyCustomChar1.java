package io.github.sspanak.tt9.ui.main.keys;

import android.content.Context;
import android.util.AttributeSet;

public class SoftKeyCustomChar1 extends SoftKeyCustomChar {
	public SoftKeyCustomChar1(Context context) { super(context); }
	public SoftKeyCustomChar1(Context context, AttributeSet attrs) { super(context, attrs); }
	public SoftKeyCustomChar1(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); }

	@Override protected int getSlot() { return 1; }
}
