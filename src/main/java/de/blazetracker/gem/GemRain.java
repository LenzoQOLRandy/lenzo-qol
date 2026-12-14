package de.blazetracker.gem;

import java.util.Random;

/**
 * 3.5: Fester Vorrat fallender Gold-, Smaragd- und Diamant-Items für die Gem-Leiste – nur float-Felder, nach dem
 * Start keine neuen Objekte, ohne Minecraft-Klassen (Selbsttest). Einheiten: GUI-Pixel (absolut) und Sekunden.
 *
 * <p>Die Items kommen über eine kurze Zeit verteilt aus der Leiste (Regen statt Explosion), bekommen einen kleinen
 * Schwung nach oben bzw. zur Seite, fallen dann, drehen sich, werden beim Fallen etwas größer und schrumpfen am Ende
 * weg (Items können nicht durchsichtig werden). Die Bildschirmmitte (Fadenkreuz) bleibt frei.
 */
public final class GemRain {
	/** Obergrenze gleichzeitig. */
	public static final int MAX = 80;
	/** Obergrenze im Leistungsmodus. */
	public static final int MAX_LOW = 20;
	/** Arten: 0 Goldbarren, 1 Smaragd, 2 Diamant, 3 Goldnugget, 4 Goldblock, 5 Smaragdblock, 6 Diamantblock. */
	public static final int KINDS = 7;
	public static final int FIRST_BLOCK = 4;
	public static final float GRAVITY = 380f;
	/** Halbe Breite/Höhe der freien Zone ums Fadenkreuz. */
	public static final float CROSSHAIR = 40f;

	public enum Fall { SHORT, HALF, FULL }

	public final float[] x = new float[MAX], y = new float[MAX], vx = new float[MAX], vy = new float[MAX];
	public final float[] rot = new float[MAX], vrot = new float[MAX], size = new float[MAX];
	public final float[] age = new float[MAX], life = new float[MAX], limit = new float[MAX], fade = new float[MAX];
	/** Glitzer-Stern: Zeitpunkt (s nach dem Start des Items), -1 = keiner. */
	public final float[] sparkle = new float[MAX];
	public final int[] kind = new int[MAX];
	public final boolean[] alive = new boolean[MAX];
	private final Random rnd;

	// ---- Quelle (absolute GUI-Koordinaten)
	private float srcX0, srcX1, srcY, screenW, screenH, k = 1f;
	private Fall fall = Fall.SHORT;
	private boolean protectCenter = true;
	private int cap = MAX;
	// ---- Nachschub: wartende Items, verteilt über die Regen-Zeit
	private int pendingItems, pendingBlocks;
	private boolean pendingWide;
	private float rate, acc;
	private int spawnedTotal;

	public GemRain(long seed) {
		rnd = new Random(seed);
	}

	/** Wo der Regen herkommt: Leiste von {@code x0} bis {@code x1} auf Höhe {@code y}; {@code k} = Größe der Leiste. */
	public void source(float x0, float x1, float y, float screenW, float screenH, float k) {
		this.srcX0 = x0;
		this.srcX1 = Math.max(x0 + 1, x1);
		this.srcY = y;
		this.screenW = screenW;
		this.screenH = screenH;
		this.k = Math.clamp(k, 0.6f, 1.8f);
	}

	public void fall(Fall f) {
		fall = f;
	}

	/** Fadenkreuz frei halten (nur ohne offenes Menü sinnvoll). */
	public void protectCenter(boolean on) {
		protectCenter = on;
	}

	/** Obergrenze gleichzeitig ({@link #MAX} bzw. {@link #MAX_LOW}). */
	public void cap(int c) {
		cap = Math.clamp(c, 0, MAX);
	}

	/**
	 * Regen bestellen: {@code items} Stück, davon {@code blocks} Blöcke, über {@code seconds} verteilt.
	 * Läuft schon ein Regen, kommen sie dazu (kein Neustart).
	 */
	public void queue(int items, int blocks, boolean wide, float seconds) {
		if (items <= 0) return;
		pendingItems += items - Math.min(blocks, items);
		pendingBlocks += Math.min(blocks, items);
		pendingWide |= wide;
		rate = Math.max(rate, (pendingItems + pendingBlocks) / Math.max(0.2f, seconds));
	}

	/** Alles weg (Weltwechsel, F1 …). */
	public void clear() {
		java.util.Arrays.fill(alive, false);
		pendingItems = pendingBlocks = 0;
		pendingWide = false;
		rate = acc = 0;
	}

	/** Weiterrechnen um {@code dt} Sekunden (auf 0,05 s begrenzt, damit ein Ruckler nichts wegschleudert). */
	public void step(float dt) {
		if (dt <= 0) return;
		dt = Math.min(dt, 0.05f);
		// Nachschub
		int pending = pendingItems + pendingBlocks;
		if (pending > 0) {
			acc += rate * dt;
			while (acc >= 1f && pendingItems + pendingBlocks > 0) {
				acc -= 1f;
				boolean block = rnd.nextInt(pendingItems + pendingBlocks) < pendingBlocks;
				if (block) pendingBlocks--;
				else pendingItems--;
				spawn(block);                         // Vorrat voll → dieses Item fällt weg (Obergrenze)
			}
			if (pendingItems + pendingBlocks == 0) {
				pendingWide = false;
				rate = acc = 0;
			}
		}
		float cx = screenW / 2f, cy = screenH / 2f;
		float drag = (float) Math.pow(0.55, dt);
		for (int i = 0; i < MAX; i++) {
			if (!alive[i]) continue;
			age[i] += dt;
			vy[i] += GRAVITY * k * dt;
			vx[i] *= drag;
			x[i] += vx[i] * dt;
			y[i] += vy[i] * dt;
			rot[i] += vrot[i] * dt;
			float lim = limit[i];
			// Fadenkreuz: Items, die in die Mitte fallen würden, schon davor ausblenden
			if (protectCenter && Math.abs(x[i] - cx) < CROSSHAIR + 10 * k && lim > cy - CROSSHAIR) lim = cy - CROSSHAIR;
			float f = Math.clamp((lim - y[i]) / (20f * k), 0f, 1f);
			// nur kleiner werden, nie wieder wachsen (z. B. wenn ein Item seitlich aus der Mitte driftet)
			fade[i] = Math.min(fade[i], f);
			if (fade[i] <= 0.02f || age[i] >= life[i] || y[i] > screenH + 24 || x[i] < -24 || x[i] > screenW + 24) alive[i] = false;
		}
	}

	private void spawn(boolean block) {
		if (aliveCount() >= cap) return;
		for (int i = 0; i < MAX; i++) {
			if (alive[i]) continue;
			boolean wide = pendingWide;
			float x0 = wide ? 8 : srcX0, x1 = wide ? screenW - 8 : srcX1;
			x[i] = x0 + rnd.nextFloat() * (x1 - x0);
			if (block) {
				kind[i] = FIRST_BLOCK + rnd.nextInt(3);
				size[i] = 1.05f + rnd.nextFloat() * 0.35f;
			} else {
				float r = rnd.nextFloat();
				kind[i] = r < 0.34f ? 0 : r < 0.60f ? 1 : r < 0.86f ? 2 : 3;   // Nuggets als kleinster Glitzer
				size[i] = kind[i] == 3 ? 0.55f + rnd.nextFloat() * 0.2f : 0.7f + rnd.nextFloat() * 0.3f;
			}
			// direkt unter der Leiste: der obere Rand (auch gedreht) startet unter der Box,
			// damit Zahl und Prozent beim Hochzählen lesbar bleiben
			y[i] = srcY + (size[i] * 10 + rnd.nextFloat() * 4) * k;
			// kleiner Schwung nach oben (höchstens ~5 px) bzw. zur Seite (Blöcke etwas träger)
			float up = block ? 10 + rnd.nextFloat() * 30 : 15 + rnd.nextFloat() * 45;
			vx[i] = (rnd.nextFloat() * 2 - 1) * (block ? 55 : 90) * k;
			vy[i] = -up * k;
			rot[i] = (float) (rnd.nextFloat() * Math.PI * 2);
			vrot[i] = (rnd.nextFloat() * 2 - 1) * (block ? 3.5f : 6.5f);
			// großer Regen über die ganze Breite (Ziel erreicht) fällt mindestens bis zur Hälfte
			Fall f = wide && fall == Fall.SHORT ? Fall.HALF : fall;
			float dist = switch (f) {
				case SHORT -> screenH * 0.25f;
				case HALF -> screenH * 0.5f;
				case FULL -> screenH - srcY + 30;
			};
			limit[i] = srcY + dist * (0.85f + rnd.nextFloat() * 0.3f);
			age[i] = 0;
			life[i] = 4.5f;
			fade[i] = 1f;
			sparkle[i] = rnd.nextFloat() < 0.3f ? 0.15f + rnd.nextFloat() * 0.5f : -1f;
			alive[i] = true;
			spawnedTotal++;
			return;
		}
	}

	/** Zeichengröße (Faktor auf 16 px): kurz aufploppen, beim Fallen etwas größer, am Ende wegschrumpfen. */
	public float drawScale(int i) {
		float pop = Math.min(1f, age[i] / 0.08f);
		float grow = 1f + 0.35f * Math.min(1f, age[i] / 1.4f);
		return size[i] * k * (0.4f + 0.6f * pop) * grow * fade[i];
	}

	/** Glitzer-Stern gerade sichtbar? 0 = nein, sonst Stärke bis 1. */
	public float sparkleAmount(int i) {
		if (sparkle[i] < 0) return 0;
		float t = (age[i] - sparkle[i]) / 0.35f;
		if (t <= 0 || t >= 1) return 0;
		return (float) Math.sin(t * Math.PI);
	}

	public int aliveCount() {
		int c = 0;
		for (int i = 0; i < MAX; i++) if (alive[i]) c++;
		return c;
	}

	/** Noch wartende Items. */
	public int pending() {
		return pendingItems + pendingBlocks;
	}

	/** Seit dem Start insgesamt erzeugt (für Tests). */
	public int spawnedTotal() {
		return spawnedTotal;
	}

	public boolean active() {
		return pending() > 0 || aliveCount() > 0;
	}

	// ================================================================== Menge

	/** Art der Feier. */
	public enum Kind { GAIN, MILESTONE, GOAL }

	/** Wie viel regnet: Anzahl (inkl. Blöcke), davon Blöcke, über die ganze Breite? */
	public record Plan(int items, int blocks, boolean wide) {}

	/** Stützpunkte der Grundmenge: Anteil am Ziel → Anzahl (dazwischen logarithmisch). */
	private static final double[] SHARE = {0.001, 0.01, 0.05, 0.1};
	private static final double[] COUNT = {6, 15, 35, 60};

	/** Grundmenge ohne Einstellungen: wenig (&lt; 0,1 %): 4–6, 1 % ≈ 15, 5 % ≈ 35, ab 10 % ≈ 60. */
	public static int baseItems(double share) {
		if (!(share > 0)) return 0;
		if (share < SHARE[0]) return 4 + (int) Math.min(2, Math.floor(share / SHARE[0] * 3));
		if (share >= SHARE[SHARE.length - 1]) return (int) COUNT[COUNT.length - 1];
		int i = 0;
		while (share >= SHARE[i + 1]) i++;
		double t = Math.log(share / SHARE[i]) / Math.log(SHARE[i + 1] / SHARE[i]);
		return (int) Math.round(COUNT[i] * Math.pow(COUNT[i + 1] / COUNT[i], t));
	}

	/** Blöcke: selten – keine bei sehr kleinem Gewinn, etwa jedes zehnte Item sonst. */
	public static int baseBlocks(int items, double share) {
		if (share < 0.001 || items < 6) return 0;
		return Math.round(items * 0.1f);
	}

	public static float amountFactor(String amount) {
		return switch (amount == null ? "" : amount) {
			case "FEW" -> 0.5f;
			case "MANY" -> 1.6f;
			default -> 1f;
		};
	}

	/**
	 * Regen für einen Gewinn ({@code share} = Gewinn ÷ Ziel). Meilenstein: doppelt so viel mit mehr Blöcken; Ziel
	 * erreicht: großer Regen über die ganze Breite. Bei offenem Menü halb so viel, Obergrenze 80 (Leistungsmodus 20).
	 */
	public static Plan plan(double share, Kind kind, String amount, boolean low, boolean menu) {
		int items = baseItems(share), blocks = baseBlocks(items, share);
		boolean wide = share >= 0.1;
		if (kind == Kind.MILESTONE) {
			items = Math.max(items * 2, 24);
			blocks = blocks * 2 + 2;
		} else if (kind == Kind.GOAL) {
			items = Math.max(items * 2, 72);
			blocks = Math.max(blocks * 2, 12);
			wide = true;
		}
		float f = amountFactor(amount) * (menu ? 0.5f : 1f);
		items = Math.max(items > 0 ? 1 : 0, Math.round(items * f));
		blocks = Math.round(blocks * f);
		int cap = low ? MAX_LOW : MAX;
		items = Math.min(items, cap);
		blocks = Math.min(blocks, items / 2);
		return new Plan(items, blocks, wide);
	}
}
