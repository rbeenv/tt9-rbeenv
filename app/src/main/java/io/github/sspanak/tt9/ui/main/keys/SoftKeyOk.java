package io.github.sspanak.tt9.ui.main.keys;

import android.content.Context;
import android.util.AttributeSet;
import android.view.KeyEvent;

import androidx.annotation.NonNull;

import io.github.sspanak.tt9.R;
import io.github.sspanak.tt9.preferences.settings.SettingsStore;
import io.github.sspanak.tt9.ui.Vibration;

public class SoftKeyOk extends BaseSwipeableKey {
	public SoftKeyOk(Context context) { super(context); }
	public SoftKeyOk(Context context, AttributeSet attrs) { super(context, attrs); }
	public SoftKeyOk(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); }

	@Override
	protected void initColors(@NonNull SettingsStore settings) {
		backgroundColor = settings.getKeyOkBackgroundColor();
		borderColor = settings.getKeyOkBorderColor();
		rippleColor = settings.getKeyOkRippleColor();
		textColor = settings.getKeyOkTextColor();
	}

	@Override protected String getTitle() {
		return getContext().getString(R.string.virtual_key_done);
	}

	@Override
	protected boolean handleRelease() {
		if (validateTT9Handler() && !tt9.onDone()) {
			// If no standard editor action was performed, it probably means we can only type a new line,
			// so we simulate the hardware ENTER key.
			tt9.sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
			return true;
		}

		return false;
	}

	@Override
	protected void handleHold() {
		preventRepeat();
		if (validateTT9Handler()) {
			vibrate(Vibration.getHoldVibration());
			tt9.onNewLine();
		}
	}

	@Override
	protected float getTitleScale() {
		return tt9 != null && tt9.getSettings().isMainLayoutLarge() ? super.getTitleScale() * 0.62f : 1;
	}

	@Override
	public void render() {
		if (tt9 != null) {
			setEnabled(!tt9.isVoiceInputActive());
		}
		super.render();
	}
}
