package io.github.sspanak.tt9.preferences.screens.leftKeys;

import android.text.InputType;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.EditTextPreference;
import androidx.preference.Preference;

import io.github.sspanak.tt9.R;
import io.github.sspanak.tt9.preferences.PreferencesActivity;
import io.github.sspanak.tt9.preferences.items.ItemClickable;
import io.github.sspanak.tt9.preferences.screens.BaseScreenFragment;
import io.github.sspanak.tt9.preferences.settings.SettingsStore;
import io.github.sspanak.tt9.ui.main.keys.SoftKeyCustomChar;

/**
 * TT9 Plus: choose what the four keys on the left of the keyboard type.
 */
public class LeftKeysScreen extends BaseScreenFragment {
	final public static String NAME = "LeftKeys";
	private static final int KEY_COUNT = 4;

	public LeftKeysScreen() { super(); }
	public LeftKeysScreen(@Nullable PreferencesActivity activity) { super(activity); }

	@Override public String getName() { return NAME; }
	@Override protected int getTitle() { return R.string.pref_category_left_keys; }
	@Override protected int getXml() { return R.xml.prefs_screen_left_keys; }


	@Override
	protected void onCreate() {
		for (int slot = 1; slot <= KEY_COUNT; slot++) {
			initKey(slot);
		}

		new ItemClickable(findPreference("pref_reset_left_keys")) {
			@Override
			protected boolean onClick(Preference p) {
				resetKeys();
				return true;
			}
		}.enableClickHandler();

		resetFontSize(false);
	}


	private void initKey(int slot) {
		final EditTextPreference key = findPreference("pref_custom_key_" + slot);
		if (key == null) {
			return;
		}

		key.setSummaryProvider(p -> getKeySummary(key.getText()));
		key.setOnBindEditTextListener(this::initEditor);
		key.setOnPreferenceChangeListener((p, value) -> {
			if (value == null || value.toString().trim().isEmpty()) {
				key.setText(getDefault(slot));
				return false;
			}
			return true;
		});
	}


	private void initEditor(@NonNull EditText editor) {
		editor.setSingleLine(true);
		editor.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
		editor.selectAll();
	}


	private void resetKeys() {
		for (int slot = 1; slot <= KEY_COUNT; slot++) {
			final EditTextPreference key = findPreference("pref_custom_key_" + slot);
			if (key != null) {
				key.setText(getDefault(slot));
			}
		}
	}


	@NonNull
	private String getDefault(int slot) {
		return activity != null ? activity.getSettings().getDefaultCustomKey(slot) : "";
	}


	@NonNull
	private String getKeySummary(@Nullable String value) {
		final String text = value == null ? "" : value.trim();
		if (SettingsStore.CUSTOM_KEY_SYMBOLS.equalsIgnoreCase(text)) {
			return getString(R.string.pref_custom_key_opens_symbols);
		}

		final String[] actions = SoftKeyCustomChar.parse(text);
		return actions[1].isEmpty() ?
			getString(R.string.pref_custom_key_tap, actions[0])
			: getString(R.string.pref_custom_key_tap_hold, actions[0], actions[1]);
	}
}
