package io.github.sspanak.tt9.ui.main;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.SoundEffectConstants;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;

import io.github.sspanak.tt9.R;
import io.github.sspanak.tt9.commands.CmdBackspace;
import io.github.sspanak.tt9.ime.TraditionalT9;
import io.github.sspanak.tt9.preferences.settings.SettingsStore;
import io.github.sspanak.tt9.ui.Vibration;

/**
 * TT9 Plus: the panel with symbols and emojis, like on TouchPal / TyNi. It takes the place of the keys
 * and stays open while typing, until closed with the keyboard tab or Back.
 */
class SymbolPanel {
	private static final int COLUMNS = 9;
	private static final int TAB_COLOR = 0xFF8A8A8A;
	private static final int TAB_COLOR_SELECTED = Color.WHITE;

	// the index is one of SymbolSets.TAB_*
	private static final int[] TABS = {
		R.id.symbol_tab_recent,
		R.id.symbol_tab_symbols,
		R.id.symbol_tab_smileys,
		R.id.symbol_tab_nature,
		R.id.symbol_tab_objects,
		R.id.symbol_tab_travel,
		R.id.symbol_tab_shapes
	};

	@NonNull private final TraditionalT9 tt9;
	@NonNull private final Vibration vibration;

	@NonNull private final View panel;
	@NonNull private final RecyclerView grid;
	@NonNull private final View emptyMessage;
	@NonNull private final SymbolsAdapter adapter;

	@NonNull private final Handler backspaceHandler = new Handler(Looper.getMainLooper());
	private int backspaceRepeat = 0;
	private boolean isShown = false;


	SymbolPanel(@NonNull TraditionalT9 tt9, @NonNull View mainView) {
		this.tt9 = tt9;

		panel = mainView.findViewById(R.id.symbol_panel);
		grid = panel.findViewById(R.id.symbol_grid);
		emptyMessage = panel.findViewById(R.id.symbol_grid_empty);
		vibration = new Vibration(tt9.getSettings(), panel);

		adapter = new SymbolsAdapter(this::onSymbolClick);
		grid.setLayoutManager(new GridLayoutManager(panel.getContext(), COLUMNS));
		grid.setHasFixedSize(true);
		grid.setItemAnimator(null);
		grid.setAdapter(adapter);

		initTabs();
		initBackspace();
	}


	private void initTabs() {
		final ImageView back = panel.findViewById(R.id.symbol_tab_back);
		back.setColorFilter(TAB_COLOR_SELECTED);
		back.setOnClickListener(v -> {
			vibration.vibrate();
			tt9.hideSymbolPanel();
		});

		for (int i = 0; i < TABS.length; i++) {
			final int tab = i;
			panel.findViewById(TABS[i]).setOnClickListener(v -> {
				vibration.vibrate();
				selectTab(tab);
			});
		}
	}


	/**
	 * Deletes on touch and keeps deleting while held, same as the Backspace key.
	 */
	@SuppressLint("ClickableViewAccessibility")
	private void initBackspace() {
		final ImageView backspace = panel.findViewById(R.id.symbol_tab_backspace);
		backspace.setColorFilter(TAB_COLOR_SELECTED);

		// only the accessibility services get here, because the touch listener consumes all touches
		backspace.setOnClickListener(v -> CmdBackspace.deleteText(tt9, 0));

		backspace.setOnTouchListener((v, event) -> {
			switch (event.getActionMasked()) {
				case MotionEvent.ACTION_DOWN:
					stopBackspace();
					v.setPressed(true);
					v.playSoundEffect(SoundEffectConstants.CLICK);
					vibration.vibrate();
					CmdBackspace.deleteText(tt9, 0);
					backspaceHandler.postDelayed(this::repeatBackspace, ViewConfiguration.getLongPressTimeout());
					break;
				case MotionEvent.ACTION_UP:
				case MotionEvent.ACTION_CANCEL:
					v.setPressed(false);
					stopBackspace();
					break;
			}
			return true;
		});
	}


	private void repeatBackspace() {
		CmdBackspace.deleteText(tt9, ++backspaceRepeat);
		backspaceHandler.postDelayed(this::repeatBackspace, SettingsStore.SOFT_KEY_REPEAT_DELAY);
	}


	private void stopBackspace() {
		backspaceHandler.removeCallbacksAndMessages(null);
		backspaceRepeat = 0;
	}


	private void onSymbolClick(@NonNull String symbol) {
		vibration.vibrate();
		if (tt9.onSymbol(SymbolSets.toText(symbol))) {
			tt9.getSettings().addRecentSymbol(symbol);
		}
	}


	private void selectTab(int tab) {
		for (int i = 0; i < TABS.length; i++) {
			final ImageView tabView = panel.findViewById(TABS[i]);
			tabView.setSelected(i == tab);
			tabView.setColorFilter(i == tab ? TAB_COLOR_SELECTED : TAB_COLOR);
		}

		// The recent ones are loaded only when opening the tab, to prevent them from moving under the finger.
		final ArrayList<String> symbols = tab == SymbolSets.TAB_RECENT ? tt9.getSettings().getRecentSymbols() : SymbolSets.get(tab);
		emptyMessage.setVisibility(symbols.isEmpty() ? View.VISIBLE : View.GONE);
		adapter.setSymbols(symbols);
		grid.scrollToPosition(0);
	}


	void show(int tab) {
		final boolean allowSound = tt9.getSettings().getAllowSystemTapSound();
		adapter.setSoundEffectsEnabled(allowSound);
		panel.findViewById(R.id.symbol_tab_back).setSoundEffectsEnabled(allowSound);
		panel.findViewById(R.id.symbol_tab_backspace).setSoundEffectsEnabled(allowSound);
		for (int id : TABS) {
			panel.findViewById(id).setSoundEffectsEnabled(allowSound);
		}

		isShown = true;
		panel.setVisibility(View.VISIBLE);
		selectTab(tab >= 0 && tab < TABS.length ? tab : SymbolSets.TAB_SYMBOLS);
	}


	void hide() {
		stopBackspace();
		isShown = false;
		panel.setVisibility(View.GONE);
	}


	boolean isShown() {
		return isShown;
	}
}
