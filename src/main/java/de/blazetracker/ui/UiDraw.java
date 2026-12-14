package de.blazetracker.ui;

import de.blazetracker.BlazeConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Kleine Zeichen-Helfer für ein flaches, modernes Aussehen. */
public final class UiDraw {
	private UiDraw() {}

	// 3.0: RandyMC-Look (dunkles Blaugrau, Türkis-Akzent, goldene Überschriften)
	public static final int TEXT = 0xFFE9EEF3;
	public static final int TEXT_DIM = 0xFF9AA4B2;
	public static final int SURFACE = 0xFF232D38;
	public static final int SURFACE_HOVER = 0xFF2D3A48;
	public static final int SURFACE_DARK = 0xFF141A21;
	/** Überschriften wie die Enchant-Namen im Wiki. */
	public static final int GOLD = 0xFFF2C94C;
	public static final int CARD = 0xFF1A222B;
	public static final int BORDER = 0xFF2A3440;
	public static final int GREEN = 0xFF4ADE80;
	public static final int RED = 0xFFFF5C5C;
	public static final int CYAN = 0xFF3FE0FF;

	public static int argb(int rgb, int alphaPercent) {
		int a = Math.round(Math.clamp(alphaPercent, 0, 100) * 2.55f);
		return (a << 24) | (rgb & 0xFFFFFF);
	}

	public static int opaque(int rgb) {
		return 0xFF000000 | (rgb & 0xFFFFFF);
	}

	public static int accent() {
		return opaque(BlazeConfig.get().style.accentColor);
	}

	/** Akzentfarbe, abgedunkelt (für gewählte Knöpfe). */
	public static int accentDim() {
		int c = BlazeConfig.get().style.accentColor;
		int r = ((c >> 16) & 0xFF) * 45 / 100, gg = ((c >> 8) & 0xFF) * 45 / 100, b = (c & 0xFF) * 45 / 100;
		return 0xFF000000 | (r << 16) | (gg << 8) | b;
	}

	/** Gefülltes Rechteck mit (leicht) abgerundeten Ecken. */
	public static void round(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		if (w <= 2 || h <= 2) { g.fill(x, y, x + w, y + h, color); return; }
		g.fill(x + 1, y, x + w - 1, y + h, color);
		g.fill(x, y + 1, x + 1, y + h - 1, color);
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
	}

	/** Gefülltes Rechteck mit runderen Ecken (2 px), für Panel, Karten und Pills. */
	public static void round2(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		if (w <= 4 || h <= 4) { round(g, x, y, w, h, color); return; }
		g.fill(x + 2, y, x + w - 2, y + 1, color);
		g.fill(x + 1, y + 1, x + w - 1, y + 2, color);
		g.fill(x, y + 2, x + w, y + h - 2, color);
		g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, color);
		g.fill(x + 2, y + h - 1, x + w - 2, y + h, color);
	}

	/** Rahmen zu {@link #round2}. */
	public static void round2Outline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		if (w <= 4 || h <= 4) { roundOutline(g, x, y, w, h, color); return; }
		g.fill(x + 2, y, x + w - 2, y + 1, color);
		g.fill(x + 2, y + h - 1, x + w - 2, y + h, color);
		g.fill(x, y + 2, x + 1, y + h - 2, color);
		g.fill(x + w - 1, y + 2, x + w, y + h - 2, color);
		g.fill(x + 1, y + 1, x + 2, y + 2, color);
		g.fill(x + w - 2, y + 1, x + w - 1, y + 2, color);
		g.fill(x + 1, y + h - 2, x + 2, y + h - 1, color);
		g.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, color);
	}

	/** Farbe mit anderem Alpha (0..255). */
	public static int alpha(int argb, int a) {
		return (Math.clamp(a, 0, 255) << 24) | (argb & 0xFFFFFF);
	}

	/** Zwischen zwei Farben mischen (t = 0..1, inkl. Alpha). */
	public static int mix(int a, int b, float t) {
		t = Math.clamp(t, 0f, 1f);
		int r = 0;
		for (int sh = 0; sh <= 24; sh += 8) {
			int ca = (a >>> sh) & 0xFF, cb = (b >>> sh) & 0xFF;
			r |= (Math.round(ca + (cb - ca) * t) & 0xFF) << sh;
		}
		return r;
	}

	/** Rahmen mit abgerundeten Ecken (1 px). */
	public static void roundOutline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		g.fill(x + 1, y, x + w - 1, y + 1, color);
		g.fill(x + 1, y + h - 1, x + w - 1, y + h, color);
		g.fill(x, y + 1, x + 1, y + h - 1, color);
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
	}

	public static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int color, boolean rounded) {
		if (rounded) round(g, x, y, w, h, color);
		else g.fill(x, y, x + w, y + h, color);
	}

	public static void boxOutline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color, boolean rounded) {
		if (rounded) roundOutline(g, x, y, w, h, color);
		else g.outline(x, y, w, h, color);
	}

	/** Parst "#RRGGBB" / "RRGGBB", sonst -1. */
	public static int parseHex(String s) {
		s = s.trim();
		if (s.startsWith("#")) s = s.substring(1);
		if (s.length() != 6) return -1;
		try {
			return Integer.parseInt(s, 16);
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	public static String hex(int rgb) {
		return String.format("#%06X", rgb & 0xFFFFFF);
	}
}
