package de.blazetracker.screen;

import de.blazetracker.BlazeConfig;
import de.blazetracker.HudBox;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;
import java.util.function.Supplier;

/**
 * Gemeinsame Zieh-/Skalier-Logik für den HUD-Editor (J) und das Bearbeiten im Chat/Esc-Menü:
 * Ziehen mit Einrasten (Bildschirmrand, -mitte, Kanten anderer Anzeigen; Shift = frei), Mausrad = Größe.
 */
public final class HudDragController {
	public static final float SCALE_STEP = 0.1f;
	/** Einrast-Abstand in GUI-Pixeln. */
	private static final int SNAP = 4;
	private static final int NONE = Integer.MIN_VALUE;

	private final Supplier<List<HudBox>> boxes;
	private HudBox dragging;
	private double grabX, grabY;
	private int guideX = NONE, guideY = NONE;
	private boolean moved;

	public HudDragController(Supplier<List<HudBox>> boxes) {
		this.boxes = boxes;
	}

	public List<HudBox> boxes() {
		return boxes.get();
	}

	public HudBox dragging() {
		return dragging;
	}

	public boolean isDragging() {
		return dragging != null;
	}

	/** Oberste Anzeige unter der Maus, oder null. */
	public HudBox boxAt(Minecraft mc, double mx, double my, int sw, int sh) {
		List<HudBox> list = boxes();
		for (int i = list.size() - 1; i >= 0; i--) {
			int[] b = list.get(i).bounds(mc, sw, sh);
			if (mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3]) return list.get(i);
		}
		return null;
	}

	/** Ziehen beginnen. */
	public void start(Minecraft mc, HudBox box, double mx, double my, int sw, int sh) {
		int[] b = box.bounds(mc, sw, sh);
		dragging = box;
		grabX = mx - b[0];
		grabY = my - b[1];
		moved = false;
		guideX = guideY = NONE;
	}

	public boolean drag(Minecraft mc, double mx, double my, int sw, int sh, boolean freeMove) {
		if (dragging == null) return false;
		int[] b = dragging.bounds(mc, sw, sh);
		double nx = mx - grabX, ny = my - grabY;
		guideX = guideY = NONE;
		if (!freeMove) {
			double[] sx = snapAxis(mc, nx, b[2], sw, true, sh);
			double[] sy = snapAxis(mc, ny, b[3], sh, false, sw);
			nx = sx[0];
			ny = sy[0];
			guideX = (int) sx[1];
			guideY = (int) sy[1];
		}
		dragging.setPixelPos(mc, nx, ny, sw, sh);
		moved = true;
		return true;
	}

	/**
	 * Einrasten auf einer Achse: Bildschirmrand (Kante), Bildschirmmitte (Mitte), Kanten/Mitte anderer Anzeigen.
	 * Rückgabe {neue Position, Hilfslinie oder NONE}.
	 */
	private double[] snapAxis(Minecraft mc, double pos, int size, int screen, boolean xAxis, int other) {
		double best = SNAP + 1, bestPos = pos;
		int line = NONE;
		// {Linie, Versatz der eigenen Kante: 0 = Anfang, 1 = Mitte, 2 = Ende}
		int[][] cand = new int[3 + boxes().size() * 3][];
		int n = 0;
		cand[n++] = new int[]{0, 0};
		cand[n++] = new int[]{screen, 2};
		cand[n++] = new int[]{screen / 2, 1};
		for (HudBox o : boxes()) {
			if (o == dragging) continue;
			int[] ob = xAxis ? o.bounds(mc, screen, other) : o.bounds(mc, other, screen);
			int s = xAxis ? ob[0] : ob[1], len = xAxis ? ob[2] : ob[3];
			cand[n++] = new int[]{s, -1};             // an Anfang der anderen: eigene Anfang- oder Endkante
			cand[n++] = new int[]{s + len, -1};
			cand[n++] = new int[]{s + len / 2, 1};
		}
		for (int i = 0; i < n; i++) {
			int l = cand[i][0];
			int[] offs = cand[i][1] == -1 ? new int[]{0, size} : new int[]{cand[i][1] == 0 ? 0 : cand[i][1] == 1 ? size / 2 : size};
			for (int o : offs) {
				double d = Math.abs(pos + o - l);
				if (d < best) { best = d; bestPos = l - o; line = l; }
			}
		}
		return new double[]{bestPos, line};
	}

	/** Loslassen: Position speichern (gebündelt). Rückgabe: es wurde gezogen. */
	public boolean release() {
		if (dragging == null) return false;
		dragging = null;
		guideX = guideY = NONE;
		if (moved) BlazeConfig.get().saveLater();
		return true;
	}

	/** Mausrad über einer Anzeige: Größe ändern (gleiche Grenzen wie im Editor). */
	public boolean scroll(HudBox box, double scrollY) {
		if (box == null || scrollY == 0) return false;
		box.changeScale(scrollY > 0 ? SCALE_STEP : -SCALE_STEP);
		BlazeConfig.get().saveLater();
		return true;
	}

	/** Hilfslinien beim Einrasten. */
	public void drawGuides(GuiGraphicsExtractor g, int sw, int sh, int color) {
		if (dragging == null) return;
		if (guideX != NONE) g.fill(Math.clamp(guideX, 0, sw - 1), 0, Math.clamp(guideX, 0, sw - 1) + 1, sh, color);
		if (guideY != NONE) g.fill(0, Math.clamp(guideY, 0, sh - 1), sw, Math.clamp(guideY, 0, sh - 1) + 1, color);
	}
}
