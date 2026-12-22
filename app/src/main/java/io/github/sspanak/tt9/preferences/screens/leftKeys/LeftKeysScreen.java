package io.github.sspanak.tt9.preferences.screens.leftKeys;

import android.app.AlertDialog;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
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
		final Preference key = findPreference("pref_custom_key_" + slot);
		if (key == null || activity == null) {
			return;
		}

		key.setSummary(getKeySummary(activity.getSettings().getCustomKey(slot)));
		key.setOnPreferenceClickListener(p -> {
			showEditor(slot, p.getTitle());
			return true;
		});
	}


	private void showEditor(int slot, @Nullable CharSequence title) {
		if (activity == null) {
			return;
		}

		final View view = View.inflate(activity, R.layout.dialog_left_key, null);
		final EditText tap = view.findViewById(R.id.left_key_tap);
		final EditText hold = view.findViewById(R.id.left_key_hold);
		final CheckBox symbols = view.findViewById(R.id.left_key_symbols);

		symbols.setOnCheckedChangeListener((v, isChecked) -> {
			tap.setEnabled(!isChecked);
			hold.setEnabled(!isChecked);
		});

		final String current = activity.getSettings().getCustomKey(slot);
		if (isSymbols(current)) {
			symbols.setChecked(true);
		} else {
			final String[] actions = SoftKeyCustomChar.parse(current);
			tap.setText(actions[0]);
			hold.setText(actions[1]);
			tap.setSelectAllOnFocus(true);
			hold.setSelectAllOnFocus(true);
		}

		new AlertDialog.Builder(activity)
			.setTitle(title)
			.setView(view)
			.setNegativeButton(android.R.string.cancel, null)
			.setPositiveButton(android.R.string.ok, (dialog, which) -> {
				if (symbols.isChecked()) {
					saveKey(slot, SettingsStore.CUSTOM_KEY_SYMBOLS);
				} else if (tap.getText().toString().trim().isEmpty()) {
					saveKey(slot, getDefault(slot));
				} else {
					saveKey(slot, tap.getText() + "\n" + hold.getText());
				}
			})
			.show();
	}


	private void saveKey(int slot, @NonNull String value) {
		final Preference key = findPreference("pref_custom_key_" + slot);
		if (activity != null && key != null) {
			activity.getSettings().setCustomKey(slot, value);
			key.setSummary(getKeySummary(value));
		}
	}


	private void resetKeys() {
		for (int slot = 1; slot <= KEY_COUNT; slot++) {
			saveKey(slot, getDefault(slot));
		}
	}


	private static boolean isSymbols(@NonNull String value) {
		return SettingsStore.CUSTOM_KEY_SYMBOLS.equalsIgnoreCase(value.trim());
	}


	@NonNull
	private String getDefault(int slot) {
		return activity != null ? activity.getSettings().getDefaultCustomKey(slot) : "";
	}


	@NonNull
	private String getKeySummary(@NonNull String value) {
		if (isSymbols(value)) {
			return getString(R.string.pref_custom_key_opens_symbols);
		}

		final String[] actions = SoftKeyCustomChar.parse(value);
		return actions[1].isEmpty() ?
			getString(R.string.pref_custom_key_tap, actions[0])
			: getString(R.string.pref_custom_key_tap_hold, actions[0], actions[1]);
	}
}
