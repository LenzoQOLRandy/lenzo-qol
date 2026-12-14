package de.blazetracker;

import de.blazetracker.ui.UiDraw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.List;

/** Eine verschiebbare, skalierbare Anzeige auf dem Bildschirm. */
public abstract class HudBox {
	public static final int PADDING = 4;

	/** Rolle eines Textstücks – bestimmt die Farbe. */
	public enum Role { LABEL, VALUE, MUTED, SUCCESS, WARN, TIME, NAME }

	public record Seg(String text, Role role, int rgb) {
		/** Farbe nach Rolle (aus dem Aussehen-Menü). */
		public Seg(String text, Role role) {
			this(text, role, -1);
		}
	}

	public abstract String name();

	/** Schlüssel für die Einstellung „pro Bereich sichtbar“ (siehe {@link Areas#FEATURES}). */
	public abstract String key();

	protected abstract BlazeConfig.HudPos pos();

	/** Position/Größe/eigenes Aussehen (für das Menü). */
	public BlazeConfig.HudPos hudPos() {
		return pos();
	}

	/** Aussehen dieser Anzeige: eigenes, sonst das globale. */
	public BlazeConfig.Style style() {
		BlazeConfig.Style s = pos().style;
		return s != null ? s : BlazeConfig.get().style;
	}

	/** Jede Zeile besteht aus farbigen Stücken. */
	public abstract List<List<Seg>> lines(Minecraft mc);

	/** Im aktuellen Bereich (Mine, Angelmine, Warzone …) eingeschaltet? */
	public boolean enabled() {
		return Areas.visible(key(), pos().visible);
	}

	/** Soll gerade im Spiel gezeichnet werden? (Kann z. B. bei Inaktivität ausblenden.) */
	public boolean visible() {
		return enabled();
	}

	public float scale() {
		return pos().scale;
	}

	/** Kleinste/größte Größe dieser Anzeige (Editor, Mausrad, Regler). */
	public float minScale() {
		return BlazeConfig.MIN_SCALE;
	}

	public float maxScale() {
		return BlazeConfig.MAX_SCALE;
	}

	public void changeScale(float delta) {
		BlazeConfig.HudPos p = pos();
		p.scale = Math.round((p.scale + delta) * 10f) / 10f;
		p.clamp();
		p.scale = Math.clamp(p.scale, minScale(), maxScale());
	}

	public void resetPos() {
		pos().reset();
	}

	private int colorOf(Role role) {
		BlazeConfig.Style s = style();
		return switch (role) {
			case LABEL -> s.labelColor;
			case VALUE -> s.valueColor;
			case MUTED -> s.mutedColor;
			case SUCCESS -> s.successColor;
			case WARN -> s.warnColor;
			case TIME -> s.timeColor;
			case NAME -> 0x55FFFF;
		};
	}

	// Zeilen + Größe zwischenspeichern: lines() wird höchstens alle 150 ms (Leistungsmodus 300 ms) neu gebaut
	private List<Component> cachedLines;
	private int[] cachedSize;
	private long cachedAt;
	private Object cachedStyle;

	private List<Component> components(Minecraft mc) {
		long now = System.currentTimeMillis();
		BlazeConfig.Style st = style();
		if (cachedLines != null && now - cachedAt < (Perf.low() ? 300 : 150) && cachedStyle == st) return cachedLines;
		cachedLines = buildComponents(mc);
		cachedSize = null;
		cachedAt = now;
		cachedStyle = st;
		return cachedLines;
	}

	/** Nach Stil-Änderungen im Menü sofort neu bauen. */
	public void invalidate() {
		cachedLines = null;
	}

	private List<Component> buildComponents(Minecraft mc) {
		FontChoice fc = FontChoice.values()[Math.clamp(style().font, 0, FontChoice.values().length - 1)];
		List<Component> out = new ArrayList<>();
		for (List<Seg> line : lines(mc)) {
			MutableComponent c = Component.empty();
			for (Seg seg : line) {
				int color = seg.rgb() >= 0 ? seg.rgb() : colorOf(seg.role());
				c.append(Component.literal(seg.text()).withStyle(st -> {
					st = st.withColor(color);
					return fc.font != null ? st.withFont(fc.font) : st;
				}));
			}
			out.add(c);
		}
		return out;
	}

	/** {breite, höhe} in unskalierten GUI-Pixeln. */
	public int[] unscaledSize(Minecraft mc) {
		Font font = mc.font;
		List<Component> lines = components(mc);
		if (cachedSize != null) return cachedSize;
		int w = 0;
		for (Component l : lines) w = Math.max(w, font.width(l));
		int h = lines.size() * (font.lineHeight + 2) - 2;
		int pad = style().padding;
		cachedSize = new int[]{w + pad * 2, h + pad * 2};
		return cachedSize;
	}

	/** {x, y, breite, höhe} der skalierten Box auf dem Bildschirm. */
	public int[] bounds(Minecraft mc, int screenW, int screenH) {
		BlazeConfig.HudPos p = pos();
		int[] size = unscaledSize(mc);
		int w = Math.round(size[0] * p.scale);
		int h = Math.round(size[1] * p.scale);
		int x = Math.max(0, Math.min(Math.round(p.x * screenW), screenW - w));
		int y = Math.max(0, Math.min(Math.round(p.y * screenH), screenH - h));
		return new int[]{x, y, w, h};
	}

	/** Setzt die Position (GUI-Pixel) und speichert sie relativ zur Bildschirmgröße. */
	public void setPixelPos(Minecraft mc, double px, double py, int screenW, int screenH) {
		int[] b = bounds(mc, screenW, screenH);
		px = Math.max(0, Math.min(px, screenW - b[2]));
		py = Math.max(0, Math.min(py, screenH - b[3]));
		BlazeConfig.HudPos p = pos();
		p.x = (float) (px / screenW);
		p.y = (float) (py / screenH);
	}

	/** Zeichnet die Box an ihrer gespeicherten Position. */
	public void draw(GuiGraphicsExtractor g, Minecraft mc, boolean editMode) {
		int[] b = bounds(mc, g.guiWidth(), g.guiHeight());
		drawAt(g, mc, b[0], b[1], pos().scale, editMode);
	}

	/** Zeichnet die Box an beliebiger Stelle (z. B. als Vorschau im Menü). */
	public void drawAt(GuiGraphicsExtractor g, Minecraft mc, int x, int y, float scale, boolean editMode) {
		BlazeConfig.Style s = style();
		Font font = mc.font;
		List<Component> lines = components(mc);
		int[] size = unscaledSize(mc);

		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(scale, scale);
		int alpha = editMode ? Math.max(s.bgAlpha, 30) : s.bgAlpha;
		if (alpha > 0) UiDraw.box(g, 0, 0, size[0], size[1], UiDraw.argb(s.bgColor, alpha), s.rounded);
		if (s.border) UiDraw.boxOutline(g, 0, 0, size[0], size[1], UiDraw.opaque(s.borderColor), s.rounded);
		int ty = s.padding;
		for (Component l : lines) {
			g.text(font, l, s.padding, ty, 0xFFFFFFFF, s.shadow);
			ty += font.lineHeight + 2;
		}
		g.pose().popMatrix();
	}
}
