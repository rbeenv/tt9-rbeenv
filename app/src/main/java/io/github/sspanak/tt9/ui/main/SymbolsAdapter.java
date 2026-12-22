package io.github.sspanak.tt9.ui.main;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.function.Consumer;

import io.github.sspanak.tt9.R;

/**
 * TT9 Plus: the cells of the symbol panel.
 */
class SymbolsAdapter extends RecyclerView.Adapter<SymbolsAdapter.ViewHolder> {
	private static final int VISIBLE_ROWS = 6;
	private static final int COLUMNS = 9;
	private static final int MIN_ROW_HEIGHT = 32; // dp
	private static final int RIPPLE_COLOR = 0x50FFFFFF;
	private static final float TEXT_SIZE_RATIO = 0.58f; // of the cell size

	@NonNull private final Consumer<String> onClick;
	@NonNull private ArrayList<String> symbols = new ArrayList<>();
	private RecyclerView grid;
	private boolean soundEffectsEnabled = true;


	SymbolsAdapter(@NonNull Consumer<String> onClick) {
		this.onClick = onClick;
	}


	@SuppressLint("NotifyDataSetChanged")
	void setSymbols(@NonNull ArrayList<String> newSymbols) {
		symbols = newSymbols;
		notifyDataSetChanged();
	}


	void setSoundEffectsEnabled(boolean yes) {
		soundEffectsEnabled = yes;
	}


	@Override
	public void onAttachedToRecyclerView(@NonNull RecyclerView recyclerView) {
		grid = recyclerView;
	}


	@Override
	public int getItemCount() {
		return symbols.size();
	}


	@NonNull
	@Override
	public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
		final Context context = parent.getContext();

		final TextView cell = new TextView(context);
		cell.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, getRowHeight(context)));
		cell.setGravity(Gravity.CENTER);
		cell.setIncludeFontPadding(false);
		cell.setSingleLine(true);
		cell.setTextColor(Color.WHITE);
		cell.setHapticFeedbackEnabled(false); // the panel vibrates according to our settings
		cell.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE_COLOR), null, new ColorDrawable(Color.WHITE)));

		return new ViewHolder(cell);
	}


	@Override
	public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
		final String symbol = symbols.get(position);
		final TextView cell = holder.cell;
		final Context context = cell.getContext();

		// the keyboard could have been resized since the cell was created
		final int height = getRowHeight(context);
		final ViewGroup.LayoutParams layout = cell.getLayoutParams();
		if (layout.height != height) {
			layout.height = height;
			cell.setLayoutParams(layout);
		}

		final int width = grid != null ? grid.getWidth() / COLUMNS : 0;
		final int size = width > 0 ? Math.min(width, height) : height;
		cell.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * TEXT_SIZE_RATIO);

		cell.setText(SymbolSets.toLabel(symbol));
		cell.setContentDescription(SymbolSets.NEW_LINE.equals(symbol) ? context.getString(R.string.char_newline) : symbol);
		cell.setSoundEffectsEnabled(soundEffectsEnabled);
		cell.setOnClickListener(v -> onClick.accept(symbol));
	}


	private int getRowHeight(@NonNull Context context) {
		final int minHeight = Math.round(MIN_ROW_HEIGHT * context.getResources().getDisplayMetrics().density);
		return Math.max(grid != null ? grid.getHeight() / VISIBLE_ROWS : 0, minHeight);
	}


	static class ViewHolder extends RecyclerView.ViewHolder {
		@NonNull final TextView cell;

		ViewHolder(@NonNull TextView cell) {
			super(cell);
			this.cell = cell;
		}
	}
}
