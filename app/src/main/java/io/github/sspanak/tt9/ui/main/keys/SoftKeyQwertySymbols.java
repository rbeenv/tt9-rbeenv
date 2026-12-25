package io.github.sspanak.tt9.ui.main.keys;

import android.content.Context;
import android.util.AttributeSet;

import io.github.sspanak.tt9.commands.CmdShowSymbols;
import io.github.sspanak.tt9.preferences.settings.SettingsStore;

/**
 * TT9 Plus: opens the panel with symbols and emojis from the QWERTY keyboard.
 */
public class SoftKeyQwertySymbols extends SoftKey {
	private final CmdShowSymbols showSymbols = new CmdShowSymbols();

	public SoftKeyQwertySymbols(Context context) { super(context); }
	public SoftKeyQwertySymbols(Context context, AttributeSet attrs) { super(context, attrs); }
	public SoftKeyQwertySymbols(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); }

	@Override protected boolean handleRelease() { return showSymbols.run(tt9); }
	@Override protected String getAccessibilityText() { return getContext().getString(showSymbols.getName()); }
	@Override protected String getTitle() { return SettingsStore.CUSTOM_KEY_SYMBOLS; }
	@Override protected float getTitleScale() { return super.getTitleScale() * 0.8f; }


	@Override
	protected void handleHold() {
		preventRepeat();
		handleRelease();
	}
}
