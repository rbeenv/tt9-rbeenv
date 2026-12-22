package io.github.sspanak.tt9.colors;

import android.content.Context;
import android.graphics.Color;

import androidx.annotation.NonNull;

import io.github.sspanak.tt9.R;

/**
 * TT9 Plus: dark keys with a turquoise Enter key, like the TouchPal / TyNi keyboards.
 */
public class ColorSchemeTouchPal extends AbstractColorScheme {
	public static final int ID = 100;

	public ColorSchemeTouchPal(@NonNull Context context) {
		super(context, R.style.TTheme, true);

		keyboardBackground = Color.parseColor("#17181a");
		keyboardText = Color.parseColor("#f1f2f4");

		suggestionSelectedBackground = Color.parseColor("#00c9db");
		suggestionSelectedColor = Color.parseColor("#062a30");
		suggestionSeparatorColor = Color.parseColor("#3a3c40");

		keyBackground = Color.parseColor("#2c2d31");
		keyBorder = Color.TRANSPARENT;
		keyRipple = Color.parseColor("#4a4c52");
		keyText = Color.parseColor("#f1f2f4");
		keyAlternativeText = Color.parseColor("#9a9ea6");

		keyFnBackground = Color.parseColor("#222326");
		keyFnBorder = Color.TRANSPARENT;
		keyFnRipple = Color.parseColor("#4a4c52");
		keyFnText = Color.parseColor("#f1f2f4");
		keyFnAlternativeText = Color.parseColor("#9a9ea6");

		keyLf4Background = keyFnBackground;
		keyLf4Border = Color.TRANSPARENT;
		keyLf4Ripple = keyFnRipple;
		keyLf4Text = keyFnText;
		keyLf4AlternativeText = keyFnAlternativeText;

		keyOkBackground = Color.parseColor("#00d3e3");
		keyOkBorder = Color.TRANSPARENT;
		keyOkRipple = Color.parseColor("#00a9b6");
		keyOkText = Color.parseColor("#062a30");
	}

	@Override public int getId() { return ID; }
	@Override public int getName() { return R.string.pref_color_scheme_touchpal; }
}
