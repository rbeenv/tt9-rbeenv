package io.github.sspanak.tt9.ui.main.keys;

import android.content.Context;
import android.util.AttributeSet;

import io.github.sspanak.tt9.commands.CmdSelectKeyboard;

/**
 * TT9 Plus: toolbar key that opens the system dialog to choose another keyboard.
 */
public class SoftKeySelectKeyboard extends BaseSoftKeyWithIcons {
	private final CmdSelectKeyboard selectKeyboard = new CmdSelectKeyboard();

	public SoftKeySelectKeyboard(Context context) { super(context); }
	public SoftKeySelectKeyboard(Context context, AttributeSet attrs) { super(context, attrs); }
	public SoftKeySelectKeyboard(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); }

	@Override protected boolean handleRelease() { return selectKeyboard.run(tt9); }
	@Override protected String getAccessibilityText() { return getContext().getString(selectKeyboard.getName()); }
	@Override protected int getCentralIcon() { return selectKeyboard.getIcon(); }
}
