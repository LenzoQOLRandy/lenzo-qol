package de.blazetracker.books;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

import java.util.Locale;
import java.util.Optional;

/**
 * 3.3: Farbe der Schrift auf einem Buch – für die römische Zahl im Slot und den Titel der Buch-Animation.
 * <p>Gesucht wird die Farbe des <b>ersten Buchstabens des Verzauberungsnamens</b> in der Zeile, in der er steht
 * (bei Farbverläufen also die Farbe des ersten Buchstabens). Farbcodes mit „§“ im Text werden mitgelesen.
 */
public final class BookColor {
	private BookColor() {}

	/** Farbe ohne Angabe (RGB). */
	public static final int NONE = -1;
	/** Das Grau, in dem Minecraft Verzauberungen im Tooltip zeigt (ChatFormatting.GRAY). */
	public static final int VANILLA_GRAY = 0xAAAAAA;

	/**
	 * Farbe (RGB) des ersten Buchstabens von {@code name} in {@code line}. Steht der Name nicht in der Zeile,
	 * zählt der erste sichtbare Buchstabe. {@link #NONE}, wenn dort keine Farbe gesetzt ist.
	 */
	public static int firstLetterColor(Component line, String name) {
		if (line == null) return NONE;
		String plain = ChatFormatting.stripFormatting(line.getString());
		if (plain == null) return NONE;
		int target = name == null || name.isBlank() ? -1 : plain.toLowerCase(Locale.ROOT).indexOf(name.strip().toLowerCase(Locale.ROOT));
		if (target < 0) {
			target = 0;
			while (target < plain.length() && Character.isWhitespace(plain.charAt(target))) target++;
			if (target >= plain.length()) return NONE;
		}
		final int want = target;
		int[] seen = {0};
		Optional<Integer> o = line.visit((Style st, String text) -> {
			TextColor base = st.getColor();
			int color = base == null ? NONE : base.getValue();
			for (int i = 0; i < text.length(); i++) {
				char ch = text.charAt(i);
				ChatFormatting f = ch == '§' && i + 1 < text.length() ? ChatFormatting.getByCode(text.charAt(i + 1)) : null;
				if (f != null) {
					if (f == ChatFormatting.RESET) color = base == null ? NONE : base.getValue();
					else {
						TextColor legacy = TextColor.fromLegacyFormat(f);
						if (legacy != null) color = legacy.getValue();
					}
					i++;
					continue;
				}
				if (seen[0] == want) return Optional.of(color);
				seen[0]++;
			}
			return Optional.empty();
		}, Style.EMPTY);
		return o.orElse(NONE);
	}

	/** Erste gesetzte Farbe eines Textes (z. B. Item-Name), sonst {@link #NONE}. */
	public static int firstColor(Component c) {
		return firstLetterColor(c, null);
	}

	/** Relative Helligkeit 0…1 (sRGB, wie WCAG). */
	public static double luminance(int rgb) {
		double r = lin((rgb >> 16 & 255) / 255.0), g = lin((rgb >> 8 & 255) / 255.0), b = lin((rgb & 255) / 255.0);
		return 0.2126 * r + 0.7152 * g + 0.0722 * b;
	}

	private static double lin(double c) {
		return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
	}

	/** Sehr dunkle Farbe (z. B. §0, §1, §8): statt Schatten eine helle Kontur zeichnen. */
	public static boolean isDark(int rgb) {
		return rgb >= 0 && luminance(rgb & 0xFFFFFF) < 0.15;
	}

	/** Farb-Modus der Buch-Stufe. */
	public enum Mode {
		BOOK("Wie das Buch"), RARITY("Seltenheitsfarbe"), WHITE("Weiß");

		public final String label;

		Mode(String label) {
			this.label = label;
		}

		public static Mode of(String s) {
			if (s != null) for (Mode m : values()) if (m.name().equalsIgnoreCase(s)) return m;
			return BOOK;
		}

		public Mode next() {
			return values()[(ordinal() + 1) % values().length];
		}
	}

	/**
	 * Farbe der Zahl (RGB) je Modus: „Wie das Buch“ nimmt die Schriftfarbe, ersatzweise die Seltenheitsfarbe,
	 * zuletzt weiß; „Seltenheitsfarbe“ wie 3.2; „Weiß“ immer weiß.
	 */
	public static int pick(Mode mode, int textColor, int rarityColor) {
		return switch (mode) {
			case WHITE -> 0xFFFFFF;
			case RARITY -> rarityColor >= 0 ? rarityColor : 0xFFFFFF;
			case BOOK -> textColor >= 0 ? textColor : rarityColor >= 0 ? rarityColor : 0xFFFFFF;
		};
	}
}
