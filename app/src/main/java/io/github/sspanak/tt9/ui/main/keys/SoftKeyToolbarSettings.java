package io.github.sspanak.tt9.ui.main.keys;

import android.content.Context;
import android.util.AttributeSet;

import io.github.sspanak.tt9.commands.CmdShowSettings;

/**
 * TT9 Plus: toolbar key that opens the settings, with a plain icon (no resize swipes).
 */
public class SoftKeyToolbarSettings extends BaseSoftKeyWithIcons {
	private final CmdShowSettings showSettings = new CmdShowSettings();

	public SoftKeyToolbarSettings(Context context) { super(context); }
	public SoftKeyToolbarSettings(Context context, AttributeSet attrs) { super(context, attrs); }
	public SoftKeyToolbarSettings(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); }

	@Override protected boolean handleRelease() { return showSettings.run(tt9); }
	@Override protected String getAccessibilityText() { return getContext().getString(showSettings.getName()); }
	@Override protected int getCentralIcon() { return showSettings.getIcon(); }
}
