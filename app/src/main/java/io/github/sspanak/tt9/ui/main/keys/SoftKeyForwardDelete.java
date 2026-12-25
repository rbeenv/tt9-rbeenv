package io.github.sspanak.tt9.ui.main.keys;

import android.content.Context;
import android.util.AttributeSet;

import io.github.sspanak.tt9.R;
import io.github.sspanak.tt9.commands.CmdForwardDelete;

/**
 * TT9 Plus: toolbar key that deletes the character after the cursor. Keeps deleting while held.
 */
public class SoftKeyForwardDelete extends BaseSoftKeyWithIcons {
	private final CmdForwardDelete forwardDelete = new CmdForwardDelete();
	private boolean isHeld = false;

	public SoftKeyForwardDelete(Context context) { super(context); }
	public SoftKeyForwardDelete(Context context, AttributeSet attrs) { super(context, attrs); }
	public SoftKeyForwardDelete(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); }

	@Override protected String getAccessibilityText() { return getContext().getString(forwardDelete.getName()); }
	@Override protected String getTitle() { return getContext().getString(R.string.virtual_key_forward_delete); }

	@Override protected float getTitleScale() { return super.getTitleScale() * 0.8f; }


	@Override
	protected boolean handlePress() {
		isHeld = false;
		return super.handlePress();
	}


	@Override
	protected void handleHold() {
		isHeld = true;
		forwardDelete.run(tt9);
	}


	@Override
	protected boolean handleRelease() {
		return !isHeld && forwardDelete.run(tt9);
	}


	@Override
	public void render() {
		if (tt9 != null) {
			setEnabled(!tt9.isVoiceInputActive());
		}
		super.render();
	}
}
