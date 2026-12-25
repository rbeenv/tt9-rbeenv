package io.github.sspanak.tt9.commands;

import android.view.KeyEvent;

import androidx.annotation.Nullable;

import io.github.sspanak.tt9.R;
import io.github.sspanak.tt9.ime.TraditionalT9;

/**
 * TT9 Plus: deletes the character after the cursor, like "Delete" on a PC keyboard.
 */
public class CmdForwardDelete implements Command {
	public static final String ID = "key_forward_delete";
	@Override public String getId() { return ID; }
	@Override public int getIcon() { return 0; }
	@Override public int getName() { return R.string.function_forward_delete; }

	@Override
	public boolean run(@Nullable TraditionalT9 tt9) {
		if (tt9 != null && !tt9.onForwardDelete()) {
			tt9.sendDownUpKeyEvents(KeyEvent.KEYCODE_FORWARD_DEL);
		}

		return tt9 != null;
	}
}
