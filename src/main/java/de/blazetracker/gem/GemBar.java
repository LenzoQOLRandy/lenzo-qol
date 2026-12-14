package de.blazetracker.gem;

import de.blazetracker.Areas;
import de.blazetracker.BlazeConfig;
import de.blazetracker.FontChoice;
import de.blazetracker.HudBox;
import de.blazetracker.Perf;
import de.blazetracker.ui.UiDraw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix3x2fStack;

import java.util.List;

/**
 * 3.5: Die Gem-Ziel-Leiste oben in der Mitte: „45,0 Mio / 121,4 Mio“ im Balken, darunter „37,1 %“ und „noch 76,4 Mio“.
 * Eine HUD-Box wie die anderen (verschiebbar mit J, Größe 50–250 %, eigenes Aussehen, Sichtbarkeit je Bereich).
 * Auf der Standard-Position (oben mittig) rutscht sie weich unter sichtbare Bossleisten.
 * <p>Rein optisch – liest nur, was der Spieler rechts im Scoreboard sowieso sieht.
 */
public final class GemBar extends HudBox {
	public static final GemBar INSTANCE = new GemBar();
	/** Breite bei 100 % in GUI-Pixeln. */
	public static final int WIDTH = 200;
	static final int BAR_H = 14;
	/** Höhe des Balkens (für Platz in der Menü-Vorschau). */
	public static final int BAR_HEIGHT = BAR_H;
	/** Abstand des Regen-Starts unter der Box (etwa halbe Item-Höhe). */
	static final int RAIN_GAP = 6;
	/** Abstand zum oberen Rand auf der Standard-Position. */
	static final int TOP = 2;
	public static final float MIN = 0.5f, MAX = 2.5f;
	static final int GOLD_TEXT = 0xFFD54A;

	/** Farbschemata: dunkel → hell (Verlauf), Textfarbe, Rahmen. */
	public enum Scheme {
		GOLD("Gold", 0x9C6A08, 0xFFE070, 0xFFD54A, 0x5E430B),
		EMERALD("Smaragd", 0x0A6B33, 0x7CFFA8, 0x55FF8A, 0x0A4523),
		DIAMOND("Diamant", 0x0B6F86, 0x9AF8FF, 0x62E9FF, 0x0A4352),
		RAINBOW("Regenbogen", 0xFF5555, 0x55FFFF, 0xFFFFFF, 0x3A3A44),
		CUSTOM("Eigene Farbe", 0, 0, 0, 0);

		public final String label;
		final int dark, light, text, border;

		Scheme(String label, int dark, int light, int text, int border) {
			this.label = label;
			this.dark = dark;
			this.light = light;
			this.text = text;
			this.border = border;
		}

		public static Scheme of(String s) {
			for (Scheme x : values()) if (x.name().equals(s)) return x;
			return GOLD;
		}

		public Scheme next() {
			return values()[(ordinal() + 1) % values().length];
		}
	}

	/** Text, der nur bei Änderung neu gebaut wird (auch mit eigener Schrift aus dem Aussehen). */
	private static final class Txt {
		private String s;
		private FontChoice font;
		private Component c;

		Component get(String text, FontChoice fc) {
			if (c == null || !text.equals(s) || fc != font) {
				s = text;
				font = fc;
				c = fc.font == null ? Component.literal(text) : Component.literal(text).withStyle(st -> st.withFont(fc.font));
			}
			return c;
		}
	}

	private final Txt headTxt = new Txt(), barTxt = new Txt(), pctTxt = new Txt(), restTxt = new Txt(), plusTxt = new Txt(),
			minusTxt = new Txt(), bannerTxt = new Txt(), banner2Txt = new Txt(), reachedTxt = new Txt();
	// Zahlen-Texte nur neu formatieren, wenn sich die Zahl ändert
	private long barV = Long.MIN_VALUE, barG = Long.MIN_VALUE, restV = Long.MIN_VALUE, plusV = Long.MIN_VALUE, minusV = Long.MIN_VALUE;
	private int pctV = Integer.MIN_VALUE, bannerV = Integer.MIN_VALUE;
	/** Unterkante von „+X“ bzw. Banner, wenn sie unter der Box stehen (sonst 0) – der Regen startet darunter. */
	private float belowBottom;
	private String barS = "", pctS = "", restS = "", plusS = "", minusS = "", bannerS = "";
	private boolean restOver;
	private int restFlags = -1;
	private final int[] size = new int[2];
	private static ItemStack[] icons;

	private GemBar() {}

	@Override
	public String name() {
		return "Gem-Ziel";
	}

	@Override
	public String key() {
		return "gemgoal";
	}

	@Override
	protected BlazeConfig.HudPos pos() {
		return BlazeConfig.get().gemGoalHud;
	}

	/** Wird nicht als Text gezeichnet (eigene Zeichnung), nur für Listen. */
	@Override
	public List<List<Seg>> lines(Minecraft mc) {
		return List.of(List.of(new Seg("Gem-Ziel", Role.LABEL)));
	}

	/** Nur mit eingetragenem Preis, eingeschaltet und im Bereich sichtbar. */
	@Override
	public boolean enabled() {
		BlazeConfig cfg = BlazeConfig.get();
		return cfg.gemGoalOn && cfg.gemGoalPrice > 0 && Areas.visible(key(), pos().visible);
	}

	@Override
	public float minScale() {
		return MIN;
	}

	@Override
	public float maxScale() {
		return MAX;
	}

	/** Steht auf der Standard-Position (oben mittig) → weicht Bossleisten aus. */
	public boolean autoPos() {
		BlazeConfig.HudPos p = pos();
		return p.x == 0.5f && p.y == 0f;
	}

	/** Größe auf dem Bildschirm: nie breiter als der Bildschirm. */
	public float effectiveScale(int screenW) {
		return Math.max(0.3f, Math.min(pos().scale, (screenW - 4f) / WIDTH));
	}

	@Override
	public int[] unscaledSize(Minecraft mc) {
		BlazeConfig cfg = BlazeConfig.get();
		int pad = style().padding;
		int h = pad + (cfg.gemShowHeader ? 10 : 0) + BAR_H;
		if (GemGoal.reachedForView(System.nanoTime())) h += 3 + 11 + (cfg.gemShowRest ? 8 : 0);
		else if (cfg.gemShowPercent || cfg.gemShowRest) h += 3 + 11;
		size[0] = WIDTH;
		size[1] = h + pad;
		return size;
	}

	/** x = Mitte der Leiste (gespeichert als Anteil der Breite); oben mittig unter den Bossleisten. */
	@Override
	public int[] bounds(Minecraft mc, int screenW, int screenH) {
		BlazeConfig.HudPos p = pos();
		float k = effectiveScale(screenW);
		int[] s = unscaledSize(mc);
		int w = Math.round(s[0] * k), h = Math.round(s[1] * k);
		int x = Math.round(p.x * screenW - w / 2f);
		int y = autoPos() ? Math.round(TOP + GemGoal.bossOffset()) : Math.round(p.y * screenH);
		x = Math.max(0, Math.min(x, screenW - w));
		y = Math.max(0, Math.min(y, screenH - h));
		return new int[]{x, y, w, h};
	}

	@Override
	public void setPixelPos(Minecraft mc, double px, double py, int screenW, int screenH) {
		int[] b = bounds(mc, screenW, screenH);
		px = Math.max(0, Math.min(px, screenW - b[2]));
		py = Math.max(0, Math.min(py, screenH - b[3]));
		BlazeConfig.HudPos p = pos();
		p.x = (float) ((px + b[2] / 2.0) / screenW);
		p.y = (float) (py / screenH);
		// genau oben mittig eingerastet → wieder automatische Position (weicht Bossleisten aus)
		if (Math.abs(px + b[2] / 2.0 - screenW / 2.0) < 1 && py <= TOP) {
			p.x = 0.5f;
			p.y = 0f;
		}
	}

	@Override
	public void draw(GuiGraphicsExtractor g, Minecraft mc, boolean editMode) {
		GemGoal.updateBossOffset(mc, g.guiHeight());
		int[] b = bounds(mc, g.guiWidth(), g.guiHeight());
		drawAt(g, mc, b[0], b[1], effectiveScale(g.guiWidth()), editMode);
	}

	// ================================================================== Zeichnen

	@Override
	public void drawAt(GuiGraphicsExtractor g, Minecraft mc, int x, int y, float scale, boolean editMode) {
		long now = System.nanoTime();
		BlazeConfig cfg = BlazeConfig.get();
		BlazeConfig.Style st = style();
		FontChoice fc = FontChoice.values()[Math.clamp(st.font, 0, FontChoice.values().length - 1)];
		Font font = mc.font;
		boolean low = Perf.low();
		GemDisplay d = GemGoal.display();
		long goal = GemGoal.goalForView();
		boolean known = GemGoal.knownForView();
		boolean stale = GemGoal.staleForView();
		double value = GemGoal.valueForView(now);
		double fill = GemGoal.fillForView(now);
		boolean reached = GemGoal.reachedForView(now);
		Scheme sc = Scheme.of(cfg.gemScheme);
		int[] s = unscaledSize(mc);
		int w = s[0], h = s[1];
		int pad = st.padding;
		double t = Math.floorMod(now, 3_600_000_000_000L) / 1e9;
		int by = pad + (cfg.gemShowHeader ? 10 : 0);

		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(scale, scale);
		float pop = d.pop(now);
		if (pop != 1f) {
			pose.translate(w / 2f, h / 2f);
			pose.scale(pop, pop);
			pose.translate(-w / 2f, -h / 2f);
		}
		// Strahlenkranz hinter der Leiste (Meilensteine, nicht im Leistungsmodus)
		float rays = d.rays(now);
		if (rays > 0 && !low) drawRays(g, pose, w / 2f, by + BAR_H / 2f, rays, t, d.goalBanner(), light(sc, cfg, 0.5f, t));

		int alpha = editMode ? Math.max(st.bgAlpha, 30) : st.bgAlpha;
		if (alpha > 0) UiDraw.box(g, 0, 0, w, h, UiDraw.argb(st.bgColor, alpha), st.rounded);
		if (st.border) UiDraw.boxOutline(g, 0, 0, w, h, UiDraw.opaque(st.borderColor), st.rounded);

		if (cfg.gemShowHeader) drawHeader(g, font, fc, st, pose, sc, w, pad, stale);
		drawBar(g, font, fc, pose, sc, cfg, pad, by, w - 2 * pad, fill, value, goal, known, stale, reached, d, now, t, low);
		int ly = by + BAR_H + 3;
		if (reached) drawReached(g, font, fc, st, pose, cfg, w, ly, value, goal, stale);
		else if (cfg.gemShowPercent || cfg.gemShowRest) drawPercent(g, font, fc, st, pose, sc, cfg, w, ly, value, goal, known, stale, t);
		pose.popMatrix();

		drawOverlays(g, font, fc, pose, cfg, d, x, y, scale, w, h, by, now, low);
		// Regen fällt unten aus der Box heraus – bzw. unter dem Banner –, damit Zahlen und Text lesbar bleiben
		float srcY = y + (h + RAIN_GAP) * scale;
		if (belowBottom > 0) srcY = Math.max(srcY, belowBottom + RAIN_GAP * scale);
		GemGoal.source(x + pad * scale, x + (w - pad) * scale, srcY, scale, g.guiWidth(), g.guiHeight());
		GemGoal.barDrawNs += System.nanoTime() - now;
		GemGoal.barDrawFrames++;
	}

	private void drawHeader(GuiGraphicsExtractor g, Font font, FontChoice fc, BlazeConfig.Style st, Matrix3x2fStack pose,
	                        Scheme sc, int w, int pad, boolean stale) {
		Component c = headTxt.get(GemGoal.headerText(), fc);
		float k = 0.75f;
		float tw = font.width(c) * k;
		float total = 10 + tw;
		float x0 = w / 2f - total / 2f;
		pose.pushMatrix();
		pose.translate(x0, pad);
		pose.scale(0.5f, 0.5f);
		g.item(icon(sc), 0, 0);
		pose.popMatrix();
		pose.pushMatrix();
		pose.translate(x0 + 10, pad + 1);
		pose.scale(k, k);
		g.text(font, c, 0, 0, stale ? 0xFF9A9A9A : UiDraw.opaque(st.labelColor), st.shadow);
		pose.popMatrix();
	}

	private static ItemStack icon(Scheme sc) {
		if (icons == null) icons = new ItemStack[]{new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.EMERALD),
				new ItemStack(Items.DIAMOND), new ItemStack(Items.NETHER_STAR), new ItemStack(Items.AMETHYST_SHARD)};
		return icons[sc.ordinal()];
	}

	private void drawBar(GuiGraphicsExtractor g, Font font, FontChoice fc, Matrix3x2fStack pose, Scheme sc, BlazeConfig cfg,
	                     int x0, int y0, int bw, double fill, double value, long goal, boolean known, boolean stale,
	                     boolean reached, GemDisplay d, long now, double t, boolean low) {
		int y1 = y0 + BAR_H;
		int border = stale ? 0xFF3A3A3A : 0xFF000000 | borderColor(sc, cfg);
		// Ziel erreicht: sanft goldenes Pulsieren um den Balken
		float pulse = reached && !stale ? 0.5f + 0.5f * (float) Math.sin(t * Math.PI * 2 / 1.6) : 0f;
		if (reached && !stale) UiDraw.round2Outline(g, x0 - 1, y0 - 1, bw + 2, BAR_H + 2, argb(0.25f + 0.5f * pulse, GOLD_TEXT));
		UiDraw.round2(g, x0, y0, bw, BAR_H, border);
		UiDraw.round2(g, x0 + 1, y0 + 1, bw - 2, BAR_H - 2, 0xF20E1014);

		int fx = x0 + 1, iw = bw - 2, fy0 = y0 + 1, fy1 = y1 - 1;
		int fw = known ? (int) Math.round(iw * Math.clamp(fill, 0, 1)) : 0;
		if (fw > 0) {
			if (fw <= 2) {
				g.fill(fx, fy0 + 1, fx + fw, fy1 - 1, fillColor(sc, cfg, 0, t, stale));
			} else {
				g.fill(fx, fy0 + 1, fx + 1, fy1 - 1, fillColor(sc, cfg, 0, t, stale));
				int step = low ? 8 : 3;
				for (int sx = 1; sx < fw - 1; sx += step) {
					int sw = Math.min(step, fw - 1 - sx);
					g.fill(fx + sx, fy0, fx + sx + sw, fy1, fillColor(sc, cfg, (sx + sw * 0.5f) / iw, t, stale));
				}
				g.fill(fx + fw - 1, fy0 + 1, fx + fw, fy1 - 1, fillColor(sc, cfg, (fw - 0.5f) / iw, t, stale));
				// Glanz oben, Schatten unten
				g.fillGradient(fx + 1, fy0, fx + fw - 1, fy0 + 5, 0x58FFFFFF, 0x06FFFFFF);
				g.fill(fx + 1, fy1 - 2, fx + fw - 1, fy1, 0x2A000000);
				if (pulse > 0) g.fill(fx + 1, fy0, fx + fw - 1, fy1, argb(0.14f * pulse, 0xFFFFFF));
				// langsam laufender Glanz-Streifen (alle 4 s, nicht im Leistungsmodus)
				if (!low && !stale && fw > 8) {
					double cyc = t % 4.0;
					if (cyc < 1.1) {
						float c = (float) (fx - 12 + cyc / 1.1 * (fw + 24));
						for (int k = -6; k <= 6; k++) {
							int a = Math.round(85 * (1 - Math.abs(k) / 7f));
							int s0 = Math.max(fx + 1, Math.round(c + k * 2)), s1 = Math.min(fx + fw - 1, Math.round(c + k * 2) + 2);
							if (s1 > s0 && a > 4) g.fill(s0, fy0, s1, fy1, (a << 24) | 0xFFFFFF);
						}
					}
				}
			}
			// heller Leuchtpunkt an der Vorderkante, beim Hochzählen mit Funken
			if (fill < 0.999 && !stale) {
				int ex = fx + fw;
				int lc = light(sc, cfg, (float) fill, t);
				g.fill(ex - 3, fy0, ex + 2, fy1, argb(0.30f, lc));
				g.fill(ex - 1, y0, ex + 1, y1, 0xF0FFFFFF);
				float tw = 0.75f + 0.25f * (float) Math.sin(t * 7);
				star(g, pose, ex, y0 + BAR_H / 2f, 0.55f * tw, argb(0.9f, 0xFFF8D0));
				if (d.counting(now) && !low) edgeSparks(g, ex, y0 + BAR_H / 2f, t, lc);
			}
		}

		if (cfg.gemShowNumber || !known) {
			String text;
			if (!known) {
				text = "Gems nicht im Scoreboard";
			} else {
				long v = Math.round(value);
				if (v != barV || goal != barG) {
					barV = v;
					barG = goal;
					barS = GemNumber.format(v) + " / " + GemNumber.format(goal);
				}
				text = barS;
			}
			Component c = barTxt.get(text, fc);
			int tw = font.width(c);
			float k = tw > bw - 8 ? (bw - 8f) / tw : 1f;
			int col = !known || stale ? 0xFFC4C4C4 : UiDraw.opaque(style().valueColor);
			pose.pushMatrix();
			pose.translate(x0 + bw / 2f, y0 + BAR_H / 2f - 4 * k + 0.5f);
			pose.scale(k, k);
			int tx = -tw / 2;
			if (!low) {
				int halo = 0xB0000000;
				g.text(font, c, tx - 1, 0, halo, false);
				g.text(font, c, tx + 1, 0, halo, false);
				g.text(font, c, tx, -1, halo, false);
				g.text(font, c, tx, 1, halo, false);
				g.text(font, c, tx, 0, col, false);
			} else {
				g.text(font, c, tx, 0, col, true);
			}
			pose.popMatrix();
		}
	}

	private void drawPercent(GuiGraphicsExtractor g, Font font, FontChoice fc, BlazeConfig.Style st, Matrix3x2fStack pose,
	                         Scheme sc, BlazeConfig cfg, int w, int ly, double value, long goal, boolean known,
	                         boolean stale, double t) {
		Component pct = null, rest = null;
		float kp = 1.25f, kr = 0.75f;
		if (cfg.gemShowPercent) {
			int pm = known ? GemNumber.permille(value / Math.max(1, goal), false) : -1;
			if (pm != pctV) {
				pctV = pm;
				pctS = pm < 0 ? "– %" : GemNumber.percent(pm);
			}
			pct = pctTxt.get(pctS, fc);
		}
		if (cfg.gemShowRest || stale) {
			long r = known ? Math.max(0, goal - Math.round(value)) : -1;
			int flags = (stale ? 1 : 0) | (cfg.gemShowRest ? 2 : 0);
			if (r != restV || restOver || flags != restFlags) {
				restV = r;
				restOver = false;
				restFlags = flags;
				String base = !cfg.gemShowRest ? "" : r < 0 ? "warte auf Scoreboard" : "noch " + GemNumber.format(r);
				restS = stale ? (base.isEmpty() ? "zuletzt" : base + " · zuletzt") : base;
			}
			if (!restS.isEmpty()) rest = restTxt.get(restS, fc);
		}
		float pw = pct == null ? 0 : font.width(pct) * kp;
		float rw = rest == null ? 0 : font.width(rest) * kr;
		float gap = pct != null && rest != null ? 5 : 0;
		float x0 = w / 2f - (pw + gap + rw) / 2f;
		int pctCol = stale || !known ? 0xFF9A9A9A : 0xFF000000 | textColor(sc, cfg, t);
		if (pct != null) {
			pose.pushMatrix();
			pose.translate(x0, ly);
			pose.scale(kp, kp);
			g.text(font, pct, 0, 0, pctCol, st.shadow);
			pose.popMatrix();
		}
		if (rest != null) {
			pose.pushMatrix();
			pose.translate(x0 + pw + gap, ly + 11 - 8 * kr - 1);
			pose.scale(kr, kr);
			g.text(font, rest, 0, 0, stale ? 0xFF8A8A8A : UiDraw.opaque(st.mutedColor), st.shadow);
			pose.popMatrix();
		}
		lastPctRight = x0 + pw + gap + rw;
		lastPctY = ly;
	}

	private float lastPctRight, lastPctY;

	private void drawReached(GuiGraphicsExtractor g, Font font, FontChoice fc, BlazeConfig.Style st, Matrix3x2fStack pose,
	                         BlazeConfig cfg, int w, int ly, double value, long goal, boolean stale) {
		Component c = reachedTxt.get(stale ? "Ziel erreicht! · zuletzt" : "Ziel erreicht!", fc);
		float k = 1.25f;
		float tw = font.width(c) * k;
		float total = 12 + tw;
		float x0 = w / 2f - total / 2f;
		int col = stale ? 0xFF9A9A9A : 0xFF000000 | GOLD_TEXT;
		pose.pushMatrix();
		pose.translate(x0, ly + 1);
		pose.scale(k, k);
		check(g, 0, 0, stale ? 0xFF9A9A9A : 0xFF55FF55);
		pose.popMatrix();
		pose.pushMatrix();
		pose.translate(x0 + 12, ly);
		pose.scale(k, k);
		g.text(font, c, 0, 0, col, st.shadow);
		pose.popMatrix();
		if (cfg.gemShowRest) {
			long over = Math.max(0, Math.round(value) - goal);
			if (over != restV || !restOver) {
				restV = over;
				restOver = true;
				restS = GemNumber.plus(over) + " über dem Ziel";
			}
			Component r = restTxt.get(restS, fc);
			float kr = 0.75f;
			float rw = font.width(r) * kr;
			pose.pushMatrix();
			pose.translate(w / 2f - rw / 2f, ly + 12);
			pose.scale(kr, kr);
			g.text(font, r, 0, 0, UiDraw.opaque(st.mutedColor), st.shadow);
			pose.popMatrix();
		}
		lastPctRight = x0 + total;
		lastPctY = ly;
	}

	/** „+X“, „−X“ und Banner – mit eigener Position, damit sie nicht aus dem Bild laufen. */
	private void drawOverlays(GuiGraphicsExtractor g, Font font, FontChoice fc, Matrix3x2fStack pose, BlazeConfig cfg,
	                          GemDisplay d, int x, int y, float scale, int w, int h, int by, long now, boolean low) {
		int sw = g.guiWidth(), sh = g.guiHeight();
		float boxW = w * scale, boxH = h * scale;
		float extraBelow = 0;
		belowBottom = 0;
		// „+2,4 Mio“ steigt in Goldschrift mit Glanz auf
		float age = d.plusAge(now);
		if (age >= 0) {
			long amount = d.plusAmount();
			if (amount != plusV) {
				plusV = amount;
				plusS = GemNumber.plus(amount);
			}
			Component c = plusTxt.get(plusS, fc);
			float a = d.plusAlpha(now);
			float e = 1 - (1 - age) * (1 - age);
			int tw = font.width(c);
			float k = 1.35f * scale;
			float ax, ay;
			float rightSpace = sw - (x + boxW) - 6;
			if (y >= 8 * k + 18 * scale) {                      // Platz über der Leiste
				ax = x + boxW / 2f;
				ay = y - 4 * k - 2 * scale - e * 14 * scale;
			} else if (rightSpace >= tw * 0.75f * scale + 4) {  // rechts daneben
				k = Math.min(k, (rightSpace - 4) / tw);
				ax = x + boxW + 6 + tw * k / 2f;
				ay = Math.max(4 * k, y + (by + BAR_H / 2f) * scale - e * 10 * scale);
			} else {                                             // darunter
				ax = x + boxW / 2f;
				ay = y + boxH + 4 * k + 3 + e * 6 * scale;
				extraBelow = 8 * k + 10;
				belowBottom = y + boxH + extraBelow;
			}
			shinyText(g, font, pose, c, ax, ay, k, a, GOLD_TEXT, age, !low);
		}
		// „−X“ klein rot neben der Prozentzahl
		float ma = d.minusAlpha(now);
		if (ma > 0 && cfg.gemShowLoss) {
			long amount = d.minusAmount();
			if (amount != minusV) {
				minusV = amount;
				minusS = "−" + GemNumber.format(amount);
			}
			Component c = minusTxt.get(minusS, fc);
			float k = 0.85f * scale;
			pose.pushMatrix();
			pose.translate(x + (lastPctRight + 4) * scale, y + (lastPctY + 2) * scale);
			pose.scale(k, k);
			g.text(font, c, 0, 0, argb(ma, 0xFF5555), true);
			pose.popMatrix();
		}
		// Banner unter der Leiste
		double bt = d.bannerTime(now);
		if (bt >= 0) {
			double dur = d.bannerDuration();
			float a = (float) (bt < 0.15 ? bt / 0.15 : bt > dur - 0.45 ? (dur - bt) / 0.45 : 1);
			float popIn = bt < 0.25 ? (float) (0.6 + 0.4 * Math.sin(bt / 0.25 * Math.PI / 2) + 0.12 * Math.sin(bt / 0.25 * Math.PI)) : 1f;
			float top = y + boxH + 4 * scale + extraBelow;
			float bh = d.goalBanner() ? drawGoalBanner(g, font, fc, pose, x + boxW / 2f, top, scale * popIn, a, bt, sh, y)
					: drawMilestoneBanner(g, font, fc, pose, d.bannerPct(), x + boxW / 2f, top, scale * popIn, a, bt, sh, y);
			// Unterkante in voller Größe (nicht die kleinere beim Aufploppen), damit die Quelle nicht springt
			if (bh > 0) belowBottom = Math.max(belowBottom, top + bh / popIn);
		}
	}

	/** @return Höhe des Banners, wenn es unter der Box steht, sonst 0 (über die Box ausgewichen). */
	private float drawMilestoneBanner(GuiGraphicsExtractor g, Font font, FontChoice fc, Matrix3x2fStack pose, int pct,
	                                 float cx, float top, float scale, float a, double bt, int sh, int boxY) {
		if (pct != bannerV) {
			bannerV = pct;
			bannerS = pct + " % erreicht!";
		}
		Component c = bannerTxt.get(bannerS, fc);
		float k = 1.4f * scale;
		int tw = font.width(c);
		float bw = tw * k + 34 * scale, bh = 9 * k + 8 * scale;
		boolean below = top + bh <= sh;
		if (!below) top = boxY - bh - 4 * scale;
		pill(g, cx - bw / 2f, top, bw, bh, a);
		float cy = top + bh / 2f;
		float spin = (float) Math.sin(bt * 5) * 0.15f;
		star(g, pose, cx - bw / 2f + 9 * scale, cy, (0.9f + spin) * scale, argb(a, GOLD_TEXT));
		star(g, pose, cx + bw / 2f - 9 * scale, cy, (0.9f - spin) * scale, argb(a, GOLD_TEXT));
		shinyText(g, font, pose, c, cx, cy, k, a, GOLD_TEXT, (float) Math.clamp((bt - 0.2) / 0.9, -1, 2), true);
		return below ? bh : 0;
	}

	/** @return Höhe des Banners, wenn es unter der Box steht, sonst 0 (über die Box ausgewichen). */
	private float drawGoalBanner(GuiGraphicsExtractor g, Font font, FontChoice fc, Matrix3x2fStack pose, float cx, float top,
	                            float scale, float a, double bt, int sh, int boxY) {
		Component c1 = bannerTxt.get("ZIEL ERREICHT!", fc);
		bannerV = Integer.MIN_VALUE;
		Component c2 = banner2Txt.get(GemGoal.goalReachedLine(), fc);
		float k1 = 2.0f * scale, k2 = 1.0f * scale;
		int tw1 = font.width(c1), tw2 = font.width(c2);
		float bw = Math.max(tw1 * k1 + 9 * k1 * 0.95f + 4 * scale, tw2 * k2) + 20 * scale, bh = 9 * k1 + 9 * k2 + 12 * scale;
		boolean below = top + bh <= sh;
		if (!below) top = boxY - bh - 4 * scale;
		pill(g, cx - bw / 2f, top, bw, bh, a);
		float y1 = top + 5 * scale + 4 * k1;
		float ck = k1 * 0.95f;
		float checkW = 9 * ck + 4 * scale;
		// großer Haken + „ZIEL ERREICHT!“
		float lineW = checkW + tw1 * k1;
		float lx = cx - lineW / 2f;
		pose.pushMatrix();
		pose.translate(lx, y1 - 3.5f * ck);
		pose.scale(ck, ck);
		check(g, 0, 0, argb(a, 0x55FF55));
		pose.popMatrix();
		shinyText(g, font, pose, c1, lx + checkW + tw1 * k1 / 2f, y1, k1, a, GOLD_TEXT, (float) Math.clamp((bt - 0.25) / 1.0, -1, 2), true);
		shinyText(g, font, pose, c2, cx, y1 + 4 * k1 + 3 * scale + 4 * k2, k2, a, 0xFFFFFF, -1, false);
		return below ? bh : 0;
	}

	/** Dunkle, runde Fläche hinter Bannern. */
	private static void pill(GuiGraphicsExtractor g, float x, float y, float w, float h, float a) {
		UiDraw.round2(g, Math.round(x), Math.round(y), Math.round(w), Math.round(h), argb(0.72f * a, 0x0E1014));
		UiDraw.round2Outline(g, Math.round(x), Math.round(y), Math.round(w), Math.round(h), argb(0.55f * a, GOLD_TEXT));
	}

	/**
	 * Text mittig bei (cx, cy) in Größe k; {@code shine} 0..1 = Position des Glanz-Streifens (sonst keiner).
	 * Der Glanz ist ein schmales Fenster (Scissor), in dem der Text fast weiß erscheint.
	 */
	private static void shinyText(GuiGraphicsExtractor g, Font font, Matrix3x2fStack pose, Component c, float cx, float cy,
	                              float k, float a, int rgb, float shine, boolean shadow) {
		int col = argb(a, rgb);
		if ((col >>> 24) == 0) return;
		int tw = font.width(c);
		pose.pushMatrix();
		pose.translate(cx, cy);
		pose.scale(k, k);
		g.text(font, c, -tw / 2, -4, col, shadow);
		pose.popMatrix();
		if (shine >= 0 && shine <= 1) {
			float full = tw * k, band = 5 * k;
			float bx = cx - full / 2f - band + shine * (full + 2 * band);
			g.enableScissor(Math.round(bx - band), Math.round(cy - 6 * k), Math.round(bx + band), Math.round(cy + 6 * k));
			pose.pushMatrix();
			pose.translate(cx, cy);
			pose.scale(k, k);
			g.text(font, c, -tw / 2, -4, argb(0.85f * a, 0xFFFFFF), false);
			pose.popMatrix();
			g.disableScissor();
		}
	}

	// ================================================================== Farben

	/** Füllfarbe an Stelle u (0 = links, 1 = rechts). */
	private static int fillColor(Scheme sc, BlazeConfig cfg, float u, double t, boolean stale) {
		if (stale) return 0xFF000000 | UiDraw.mix(0x4A4A4A, 0x9A9A9A, u);
		return 0xFF000000 | switch (sc) {
			case RAINBOW -> hsv((float) ((u * 0.8 + t * 0.08) % 1.0), 0.72f, 1f);
			case CUSTOM -> UiDraw.mix(scaleRgb(cfg.gemColor, 0.55f), lift(cfg.gemColor), u);
			default -> UiDraw.mix(sc.dark, sc.light, u);
		};
	}

	private static int light(Scheme sc, BlazeConfig cfg, float u, double t) {
		return switch (sc) {
			case RAINBOW -> hsv((float) ((u * 0.8 + t * 0.08) % 1.0), 0.45f, 1f);
			case CUSTOM -> lift(cfg.gemColor);
			default -> sc.light;
		};
	}

	private static int textColor(Scheme sc, BlazeConfig cfg, double t) {
		return switch (sc) {
			case RAINBOW -> hsv((float) ((t * 0.08 + 0.35) % 1.0), 0.55f, 1f);
			case CUSTOM -> lift(cfg.gemColor);
			default -> sc.text;
		};
	}

	private static int borderColor(Scheme sc, BlazeConfig cfg) {
		return switch (sc) {
			case CUSTOM -> scaleRgb(cfg.gemColor, 0.35f);
			default -> sc.border;
		};
	}

	private static int scaleRgb(int rgb, float f) {
		int r = Math.round(((rgb >> 16) & 255) * f), gg = Math.round(((rgb >> 8) & 255) * f), b = Math.round((rgb & 255) * f);
		return (Math.min(255, r) << 16) | (Math.min(255, gg) << 8) | Math.min(255, b);
	}

	/** Hellere Variante (für die rechte Seite des Verlaufs). */
	private static int lift(int rgb) {
		return UiDraw.mix(rgb & 0xFFFFFF, 0xFFFFFF, 0.35f) & 0xFFFFFF;
	}

	/** Farbton → RGB (ohne java.awt, das auf manchen Systemen mit dem Spielfenster kollidiert). */
	static int hsv(float h, float s, float v) {
		h = (h % 1f + 1f) % 1f * 6f;
		int i = (int) h;
		float f = h - i, p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f));
		float r, gg, b;
		switch (i) {
			case 0 -> { r = v; gg = t; b = p; }
			case 1 -> { r = q; gg = v; b = p; }
			case 2 -> { r = p; gg = v; b = t; }
			case 3 -> { r = p; gg = q; b = v; }
			case 4 -> { r = t; gg = p; b = v; }
			default -> { r = v; gg = p; b = q; }
		}
		return (Math.round(r * 255) << 16) | (Math.round(gg * 255) << 8) | Math.round(b * 255);
	}

	/** Farbe mit Deckkraft; sehr kleine Werte ganz weglassen (Minecraft würde sie sonst deckend zeichnen). */
	static int argb(float alpha, int rgb) {
		int al = Math.round(Math.clamp(alpha, 0f, 1f) * 255);
		if (al < 5) al = 0;
		return (al << 24) | (rgb & 0xFFFFFF);
	}

	// ================================================================== Formen (gezeichnet, keine Schriftzeichen)

	/** Vierzack-Stern (wie bei der Buch-Animation), Mitte (x, y), Größe k (1 = 10 px). */
	static void star(GuiGraphicsExtractor g, Matrix3x2fStack pose, float x, float y, float k, int argb) {
		if ((argb >>> 24) == 0 || k <= 0.02f) return;
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(k, k);
		g.fill(-1, -5, 1, 5, argb);
		g.fill(-5, -1, -1, 1, argb);
		g.fill(1, -1, 5, 1, argb);
		pose.rotate((float) (Math.PI / 4));
		g.fill(-2, -2, 2, 2, argb);
		pose.popMatrix();
	}

	/** Haken, 9 × 7 Einheiten ab (x, y). */
	static void check(GuiGraphicsExtractor g, int x, int y, int argb) {
		g.fill(x, y + 3, x + 2, y + 5, argb);
		g.fill(x + 2, y + 4, x + 3, y + 7, argb);
		g.fill(x + 3, y + 5, x + 4, y + 7, argb);
		g.fill(x + 4, y + 4, x + 5, y + 6, argb);
		g.fill(x + 5, y + 3, x + 6, y + 5, argb);
		g.fill(x + 6, y + 2, x + 7, y + 4, argb);
		g.fill(x + 7, y + 1, x + 8, y + 3, argb);
		g.fill(x + 8, y, x + 9, y + 2, argb);
	}

	/** Strahlen hinter der Leiste, langsam drehend (wie bei der Buch-Animation). */
	private static void drawRays(GuiGraphicsExtractor g, Matrix3x2fStack pose, float cx, float cy, float a, double t,
	                             boolean big, int rgb) {
		pose.pushMatrix();
		pose.translate(cx, cy);
		pose.rotate((float) (t * 0.6));
		int len = big ? 150 : 110;
		for (int i = 0; i < 14; i++) {
			pose.rotate((float) (Math.PI * 2 / 14));
			int half = i % 2 == 0 ? 8 : 4;
			g.fillGradient(-half, -len, half, 0, argb(0, rgb), argb(0.42f * a, rgb));
		}
		pose.popMatrix();
	}

	/** Kleine Funken an der Vorderkante (ohne Zustand, aus der Zeit berechnet). */
	private static void edgeSparks(GuiGraphicsExtractor g, float ex, float ey, double t, int rgb) {
		for (int i = 0; i < 7; i++) {
			double ph = (t * 2.4 + i * 0.143) % 1.0;
			double ang = -Math.PI / 2 + (((i * 0.618) % 1.0) - 0.5) * 2.4;
			double sp = 12 + (i % 3) * 6;
			int px = (int) Math.round(ex + Math.cos(ang) * sp * ph + 5 * ph);
			int py = (int) Math.round(ey + Math.sin(ang) * sp * ph + 16 * ph * ph);
			int a = (int) (230 * (1 - ph));
			if (a < 8) continue;
			g.fill(px, py, px + 1, py + 1, (a << 24) | (i % 2 == 0 ? 0xFFFFFF : rgb & 0xFFFFFF));
		}
	}
}
