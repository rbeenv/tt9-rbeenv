package io.github.sspanak.tt9.ui.main;

import android.graphics.Paint;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.LinkedHashSet;

/**
 * TT9 Plus: the contents of the symbol panel, in rows of 9.
 */
public final class SymbolSets {
	public static final int TAB_RECENT = 0;
	public static final int TAB_SYMBOLS = 1;
	public static final int TAB_SMILEYS = 2;
	public static final int TAB_NATURE = 3;
	public static final int TAB_OBJECTS = 4;
	public static final int TAB_TRAVEL = 5;
	public static final int TAB_SHAPES = 6;

	public static final String NEW_LINE = "⏎";
	private static final String NEW_LINE_FALLBACK = "↵";
	private static final String EMOJI_VARIATION = "\uFE0F";

	private static final Paint paint = new Paint();

	private static final String SYMBOLS =
		", . \" ' - ? : ! ; "
		+ "@ _ / ~ ( ) [ ] ⏎ "
		+ "* # + ^ < = > \\ % "
		+ "& $ £ € ₽ ₱ ₹ ₪ ¥ "
		+ "₩ ₺ ¿ ¡ « » ± × ÷ "
		+ "• ° ` ´ … — „ “ ” "
		+ "{ } | § ¶ © ® ™ ª "
		+ "º ’ ‘ ‚ – · ‹ › ¢ "
		+ "≠ ≈ ≤ ≥ √ π ∞ µ ¬ "
		+ "¹ ² ³ ¼ ½ ¾ ‰ ¦ ∑ "
		+ "← → ↑ ↓ ↔ ✓ ✗ ♥ ★ "
		+ "α β Δ Ω † ‡ № ♪ ☺";

	private static final String SMILEYS =
		"😀 😃 😄 😁 😆 😅 😂 🤣 😊 "
		+ "😇 🙂 🙃 😉 😌 😍 🥰 😘 😗 "
		+ "😙 😚 😋 😛 😜 🤪 😝 🤑 🤗 "
		+ "🤭 🤫 🤔 🤐 🤨 😐 😑 😶 😏 "
		+ "😒 🙄 😬 🤥 😔 😪 🤤 😴 😷 "
		+ "🤒 🤕 🤢 🤮 🤧 🥵 🥶 🥴 😵 "
		+ "🤯 🤠 🥳 😎 🤓 🧐 😕 😟 🙁 "
		+ "😮 😯 😲 😳 🥺 😦 😧 😨 😰 "
		+ "😥 😢 😭 😱 😖 😣 😞 😓 😩 "
		+ "😫 🥱 😤 😡 😠 🤬 😈 👿 💀 "
		+ "💩 🤡 👹 👺 👻 👽 👾 🤖 😺 "
		+ "😸 😹 😻 😼 😽 🙀 😿 😾 🙈 "
		+ "🙉 🙊 👋 🤚 ✋ 🖖 👌 🤏 ✌️ "
		+ "🤞 🤟 🤘 🤙 👈 👉 👆 👇 ☝️ "
		+ "🖕 👍 👎 ✊ 👊 🤛 🤜 👏 🙌 "
		+ "👐 🤲 🤝 🙏 💅 🤳 💪 👀 👅 "
		+ "👄 💋 👂 👃 🧠 👶 👦 👧 👨 "
		+ "👩 👴 👵 👮 👷 👸 🤴 🎅 🧙 "
		+ "🙋 🤷 🤦 🙇 🙅 🙆 💃 🕺 🏃 "
		+ "❤️ 🧡 💛 💚 💙 💜 🖤 🤍 💔 "
		+ "💕 💞 💓 💗 💖 💘 💝 💟 💯 "
		+ "💢 💥 💫 💦 💨 💣 💬 💭 💤";

	private static final String NATURE =
		"🐶 🐱 🐭 🐹 🐰 🦊 🐻 🐼 🐨 "
		+ "🐯 🦁 🐮 🐷 🐽 🐸 🐵 🐒 🐔 "
		+ "🐧 🐦 🐤 🐣 🐥 🦆 🦅 🦉 🦇 "
		+ "🐺 🐗 🐴 🦄 🐝 🐛 🦋 🐌 🐞 "
		+ "🐜 🦟 🕷️ 🦂 🐢 🐍 🦎 🐙 🦑 "
		+ "🦐 🦀 🐡 🐠 🐟 🐬 🐳 🐋 🦈 "
		+ "🐊 🐅 🐆 🦓 🦍 🐘 🐪 🦒 🐂 "
		+ "🐄 🐎 🐖 🐑 🐐 🦌 🐕 🐈 🐓 "
		+ "🦃 🕊️ 🐇 🐁 🐀 🐿️ 🦔 🐾 🌵 "
		+ "🎄 🌲 🌳 🌴 🌱 🌿 ☘️ 🍀 🍂 "
		+ "🍁 🍄 🌾 💐 🌷 🌹 🥀 🌺 🌸 "
		+ "🌼 🌻 🌞 🌝 🌚 🌙 ⭐ 🌟 ✨ "
		+ "⚡ 🔥 🌈 ☀️ ⛅ ☁️ ❄️ ⛄ 💧 "
		+ "🍏 🍎 🍐 🍊 🍋 🍌 🍉 🍇 🍓 "
		+ "🍈 🍒 🍑 🥭 🍍 🥥 🥝 🍅 🍆 "
		+ "🥑 🥦 🥒 🌶️ 🌽 🥕 🥔 🧄 🧅 "
		+ "🥐 🍞 🥖 🧀 🥚 🍳 🥞 🥓 🥩 "
		+ "🍗 🍖 🌭 🍔 🍟 🍕 🥪 🌮 🌯 "
		+ "🥗 🥘 🍝 🍜 🍲 🍣 🍤 🍚 🍦 "
		+ "🍨 🍩 🍪 🎂 🍰 🧁 🍫 🍬 🍭 "
		+ "🍯 🥛 ☕ 🍵 🥤 🍺 🍻 🥂 🍷 "
		+ "🥃 🍸 🍹 🍾 🧊 🥄 🍴 🍽️ 🧂";

	private static final String OBJECTS =
		"👑 🎉 🎊 🎈 🎁 🎀 🎂 🎆 🎇 "
		+ "🏆 🥇 🥈 🥉 🏅 ⚽ 🏀 🏈 ⚾ "
		+ "🎾 🏐 🏉 🎱 🏓 🏸 🥅 ⛳ 🎣 "
		+ "🥊 🥋 🎿 🎯 🎮 🎲 🧩 🎨 🎬 "
		+ "🎤 🎧 🎼 🎹 🥁 🎷 🎺 🎸 🎻 "
		+ "🎵 🎶 📱 💻 ⌨️ 🖨️ 💾 💿 📷 "
		+ "📹 📺 📻 📞 ☎️ 🔋 🔌 💡 🔦 "
		+ "🕯️ 💸 💵 💶 💰 💳 💎 ⚖️ 🔧 "
		+ "🔨 🔩 ⚙️ 🔫 🔪 💊 💉 🧬 🔬 "
		+ "🔭 🚬 ⚰️ 🔮 📿 🧿 🚽 🚿 🛁 "
		+ "🧻 🧼 🧽 🔑 🚪 🛋️ 🛏️ 🧸 🛒 "
		+ "✉️ 📧 📦 📅 📈 📉 📋 📌 📍 "
		+ "📎 📏 ✂️ 📁 📰 📚 📖 📝 ✏️ "
		+ "🔍 🔒 🔓 ⏰ ⌚ ⏳ 👓 🕶️ 👔 "
		+ "👕 👖 👗 👙 👠 👟 👞 🎩 🧢 "
		+ "🎓 👜 🎒 💼 ☂️ 💄 💍 🔔 📣";

	private static final String TRAVEL =
		"🚗 🚕 🚙 🚌 🚎 🏎️ 🚓 🚑 🚒 "
		+ "🚐 🚚 🚛 🚜 🛴 🚲 🛵 🏍️ 🚨 "
		+ "🚔 🚍 🚘 🚖 🚡 🚠 🚃 🚋 🚝 "
		+ "🚄 🚅 🚈 🚂 🚆 🚇 🚊 🚉 ✈️ "
		+ "🛫 🛬 💺 🚀 🛸 🚁 ⛵ 🚤 🛳️ "
		+ "🚢 ⚓ ⛽ 🚧 🚦 🚥 🚏 🗺️ 🗿 "
		+ "🗽 🗼 🏰 🏯 🏟️ 🎡 🎢 🎠 ⛲ "
		+ "🏖️ 🏝️ 🌋 ⛰️ 🏔️ 🗻 🏕️ ⛺ 🏠 "
		+ "🏡 🏗️ 🏭 🏢 🏬 🏥 🏦 🏨 🏪 "
		+ "🏫 🏩 💒 ⛪ 🕌 🌅 🌄 🌇 🌃 "
		+ "🌉 🌌 🌍 🌎 🌏 🧭 🧳 🎫 🛂 "
		+ "🇪🇸 🇬🇧 🇺🇸 🇫🇷 🇩🇪 🇮🇹 🇵🇹 🇲🇽 🇦🇷";

	private static final String SHAPES =
		"■ □ ▪ ▫ ▲ △ ▼ ▽ ◆ "
		+ "◇ ○ ● ◎ ◉ ◐ ◑ ★ ☆ "
		+ "♠ ♣ ♥ ♦ ♤ ♧ ♡ ♢ ♪ "
		+ "♫ ♩ ♭ ♯ ☀ ☁ ☂ ☎ ☯ "
		+ "← → ↑ ↓ ↔ ↕ ↖ ↗ ↘ "
		+ "↙ ⇐ ⇒ ⇑ ⇓ ⇔ ↩ ↪ ▶ "
		+ "◀ ✓ ✔ ✗ ✘ ✦ ✧ ✿ ❀ "
		+ "① ② ③ ④ ⑤ ⑥ ⑦ ⑧ ⑨ "
		+ "─ │ ┌ ┐ └ ┘ ├ ┤ ┼ "
		+ "═ ║ ░ ▒ ▓ █ ▄ ▀ ▬ "
		+ "🔴 🟠 🟡 🟢 🔵 🟣 ⚫ ⚪ 🟤 "
		+ "🔺 🔻 🔸 🔹 🔶 🔷 🔳 🔲 💠 "
		+ "✅ ❌ ❎ ⭕ ⛔ 🚫 ❓ ❗ ‼️ "
		+ "⚠️ ♻️ ➕ ➖ ➗ ✖️ ♾️ 💲 🔞 "
		+ "🔝 🔙 🔛 🔜 🆗 🆕 🆒 🆓 🆘";

	private static final String[] SETS = { "", SYMBOLS, SMILEYS, NATURE, OBJECTS, TRAVEL, SHAPES };
	@SuppressWarnings("unchecked")
	private static final ArrayList<String>[] cache = new ArrayList[SETS.length];


	private SymbolSets() {}


	/**
	 * Returns the characters for the given tab, without the ones the phone has no picture for.
	 */
	@NonNull
	static ArrayList<String> get(int tab) {
		if (tab < 0 || tab >= SETS.length) {
			return new ArrayList<>();
		}

		if (cache[tab] == null) {
			final LinkedHashSet<String> available = new LinkedHashSet<>();
			for (String symbol : SETS[tab].split(" ")) {
				if (!symbol.isEmpty() && (NEW_LINE.equals(symbol) || isDrawable(symbol))) {
					available.add(symbol);
				}
			}
			cache[tab] = new ArrayList<>(available);
		}

		return cache[tab];
	}


	private static boolean isDrawable(@NonNull String symbol) {
		return
			paint.hasGlyph(symbol)
			|| (symbol.endsWith(EMOJI_VARIATION) && paint.hasGlyph(symbol.substring(0, symbol.length() - EMOJI_VARIATION.length())));
	}


	/** What to display on the panel. */
	@NonNull
	static String toLabel(@NonNull String symbol) {
		return NEW_LINE.equals(symbol) && !isDrawable(NEW_LINE) ? NEW_LINE_FALLBACK : symbol;
	}


	/** What to type in the text field. */
	@NonNull
	static String toText(@NonNull String symbol) {
		return NEW_LINE.equals(symbol) ? "\n" : symbol;
	}
}
