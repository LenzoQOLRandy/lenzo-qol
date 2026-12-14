package de.blazetracker.gem;

/**
 * 3.5: Was die Leiste gerade zeigt – zeitbasiert ({@code System.nanoTime()}), ohne Minecraft-Klassen.
 * Zahl und Prozent zählen weich hoch (1,2 s, ease-out), Abnahme 0,6 s, Ziel-Wechsel 0,4 s, „Pop“ 0,25 s,
 * „+X“-Text, „−X“, Meilenstein-Banner und „Ziel erreicht“. Die Vorschau-Knöpfe nutzen dieselbe Anzeige,
 * ändern aber nie den echten Wert: Nach der Vorschau geht die Leiste ruhig auf den echten Stand zurück.
 */
public final class GemDisplay {
	public static final long NS = 1_000_000_000L;
	public static final long COUNT_UP = 1_200_000_000L;
	public static final long DOWN = 600_000_000L;
	public static final long GOAL_CHANGE = 400_000_000L;
	public static final long POP = 250_000_000L;
	public static final long PLUS_LIFE = 1_500_000_000L;
	public static final long MINUS_LIFE = 1_200_000_000L;
	public static final long BANNER = 2_000_000_000L;
	public static final long GOAL_BANNER = 3_600_000_000L;
	public static final long RAYS = 1_800_000_000L;
	/** Wie lange eine Vorschau steht, bevor die Leiste zum echten Wert zurückgeht. */
	public static final long PREVIEW_HOLD = 3_400_000_000L;

	// Wert-Spur (Zahl im Balken)
	private double vFrom, vTo;
	private long vStart, vDur = 1;
	// Ziel-Spur (für die Füllung bei Ziel-Wechsel)
	private double gFrom, gTo;
	private long gStart, gDur = 1;
	private boolean known;

	private long popAt = Long.MIN_VALUE;
	private boolean counting;
	// „+X“
	private long plusAmount;
	private long plusFirst = Long.MIN_VALUE, plusLast = Long.MIN_VALUE;
	// „−X“
	private long minusAmount;
	private long minusAt = Long.MIN_VALUE;
	// Banner: Meilenstein (Prozent) oder Ziel erreicht
	private int bannerPct;
	private long bannerAt = Long.MIN_VALUE;
	private boolean goalBanner;
	private long raysAt = Long.MIN_VALUE;
	// Vorschau
	private long previewUntil = Long.MIN_VALUE;
	private boolean preview;

	// ------------------------------------------------------------------ Ereignisse

	/** Direkt auf den Wert springen (erste Lesung, Welt-Wechsel, F1, Animation aus). */
	public void snap(long value, long goal, long now) {
		vFrom = vTo = value;
		vStart = now;
		vDur = 1;
		gFrom = gTo = Math.max(1, goal);
		gStart = now;
		gDur = 1;
		known = value >= 0;
		counting = false;
	}

	/** Anstieg: zählt vom aktuellen Anzeigewert hoch, „Pop“, „+X“ (innerhalb von 1 s zusammengefasst). */
	public void gain(long to, long gainAmount, boolean merged, long now) {
		vFrom = value(now);
		vTo = to;
		vStart = now;
		vDur = COUNT_UP;
		known = true;
		counting = true;
		popAt = now;
		if (merged && now - plusLast <= PLUS_LIFE) {
			plusAmount += gainAmount;
		} else {
			plusAmount = gainAmount;
			plusFirst = now;
		}
		plusLast = now;
	}

	/** Abnahme: ruhig zurück (0,6 s), ohne Regen; optional kurz „−X“. */
	public void loss(long to, long lossAmount, boolean showMinus, long now) {
		vFrom = value(now);
		vTo = to;
		vStart = now;
		vDur = DOWN;
		known = true;
		counting = false;
		if (showMinus) {
			minusAmount = lossAmount;
			minusAt = now;
		}
	}

	/** Neues Ziel: keine Geld-Animation, die Füllung gleitet in 0,4 s auf den neuen Stand. */
	public void goal(long goal, long now) {
		gFrom = goalShown(now);
		gTo = Math.max(1, goal);
		gStart = now;
		gDur = GOAL_CHANGE;
	}

	/** Ziel ohne Gleiten setzen (vorher gab es keins). */
	public void setGoalNow(long goal, long now) {
		gFrom = gTo = Math.max(1, goal);
		gStart = now;
		gDur = 1;
	}

	/** Vorschau abbrechen (ein echtes Ereignis kommt dazwischen). */
	public void cancelPreview() {
		preview = false;
	}

	/** Meilenstein-Banner (25/50/75/90) bzw. „Ziel erreicht“ (100) und Strahlenkranz. */
	public void milestone(int pct, long now) {
		bannerPct = pct;
		bannerAt = now;
		goalBanner = pct >= 100;
		raysAt = now;
	}

	/** Vorschau starten: Die Anzeige springt auf {@code from} und zählt dann wie bei einem echten Anstieg. */
	public void previewStart(long from, long goal, long now) {
		snap(from, goal, now);
		preview = true;
		previewUntil = now + PREVIEW_HOLD;
	}

	/** Läuft eine Vorschau, die jetzt zu Ende ist? Dann geht die Anzeige auf den echten Wert zurück. */
	public boolean previewOver(long now) {
		return preview && now >= previewUntil;
	}

	public void previewEnd(long realValue, long realGoal, long now) {
		preview = false;
		if (realValue < 0) {
			snap(-1, realGoal, now);
			return;
		}
		vFrom = value(now);
		vTo = realValue;
		vStart = now;
		vDur = DOWN;
		gFrom = goalShown(now);
		gTo = Math.max(1, realGoal);
		gStart = now;
		gDur = GOAL_CHANGE;
		known = true;
		counting = false;
	}

	public boolean previewing() {
		return preview;
	}

	/** Alles Laufende beenden (Welt-Wechsel). */
	public void stopEffects() {
		popAt = plusFirst = plusLast = minusAt = bannerAt = raysAt = Long.MIN_VALUE;
		counting = false;
	}

	// ------------------------------------------------------------------ Abfragen

	private static double ease(double t) {
		t = Math.clamp(t, 0, 1);
		double u = 1 - t;
		return 1 - u * u * u;
	}

	private static double lerp(double a, double b, long start, long dur, long now) {
		if (dur <= 1 || now - start >= dur) return b;
		if (now <= start) return a;
		return a + (b - a) * ease((double) (now - start) / dur);
	}

	/** Gezeigter Wert (zählt hoch). */
	public double value(long now) {
		return lerp(vFrom, vTo, vStart, vDur, now);
	}

	/** Ziel, mit dem die Füllung gerade rechnet (gleitet bei Ziel-Wechsel). */
	public double goalShown(long now) {
		return lerp(gFrom, gTo, gStart, gDur, now);
	}

	/** Endwert, auf den die Anzeige gerade zuläuft. */
	public long target() {
		return Math.round(vTo);
	}

	public boolean known() {
		return known;
	}

	/** Füllung 0..1. */
	public double fill(long now) {
		double g = goalShown(now);
		return g <= 0 ? 0 : Math.clamp(value(now) / g, 0, 1);
	}

	/** Zählt gerade hoch (Vorderkante sprüht Funken). */
	public boolean counting(long now) {
		if (counting && now - vStart >= vDur) counting = false;
		return counting;
	}

	/** Größe durch den „Pop“: 1 → 1,06 → 1 in 0,25 s. */
	public float pop(long now) {
		long t = now - popAt;
		if (t < 0 || t >= POP) return 1f;
		return 1f + 0.06f * (float) Math.sin(Math.PI * t / POP);
	}

	/** „+X“: Anteil der Lebenszeit 0..1, oder -1 = nicht sichtbar. Steigt seit dem ersten, lebt ab dem letzten Anstieg. */
	public float plusAge(long now) {
		if (plusFirst == Long.MIN_VALUE || now - plusLast >= PLUS_LIFE) return -1;
		return Math.clamp((float) (now - plusFirst) / PLUS_LIFE, 0f, 1f);
	}

	/** Deckkraft des „+X“: voll, bis 0,6 s nach dem letzten Anstieg, dann ausblenden. */
	public float plusAlpha(long now) {
		if (plusFirst == Long.MIN_VALUE) return 0;
		long t = now - plusLast;
		if (t >= PLUS_LIFE) return 0;
		long fadeStart = PLUS_LIFE - 900_000_000L;
		return t <= fadeStart ? 1f : 1f - (float) (t - fadeStart) / (PLUS_LIFE - fadeStart);
	}

	public long plusAmount() {
		return plusAmount;
	}

	/** „−X“: Deckkraft 0..1. */
	public float minusAlpha(long now) {
		long t = now - minusAt;
		if (minusAt == Long.MIN_VALUE || t < 0 || t >= MINUS_LIFE) return 0;
		return t < MINUS_LIFE / 2 ? 1f : 1f - (float) (t - MINUS_LIFE / 2) / (MINUS_LIFE / 2);
	}

	public long minusAmount() {
		return minusAmount;
	}

	/** Banner: Zeit seit Start in s, oder -1 = keins. */
	public double bannerTime(long now) {
		long t = now - bannerAt;
		if (bannerAt == Long.MIN_VALUE || t < 0 || t >= (goalBanner ? GOAL_BANNER : BANNER)) return -1;
		return t / 1e9;
	}

	public double bannerDuration() {
		return (goalBanner ? GOAL_BANNER : BANNER) / 1e9;
	}

	public int bannerPct() {
		return bannerPct;
	}

	public boolean goalBanner() {
		return goalBanner;
	}

	/** Strahlenkranz: Stärke 0..1 (ein-/ausblenden), 0 = keiner. */
	public float rays(long now) {
		long t = now - raysAt;
		long dur = goalBanner ? RAYS + RAYS / 2 : RAYS;
		if (raysAt == Long.MIN_VALUE || t < 0 || t >= dur) return 0;
		double x = (double) t / dur;
		return (float) (x < 0.15 ? x / 0.15 : x > 0.6 ? (1 - x) / 0.4 : 1);
	}

	/**
	 * So viele Bossleisten zeichnet Minecraft (Vanilla-Regel): Leiste i steht bei y = 12 + 19·i, nach jeder Leiste ist
	 * Schluss, sobald ein Drittel der Bildschirmhöhe erreicht ist. Die letzte endet bei 19·n − 2.
	 */
	public static int visibleBossBars(int size, int screenH) {
		int n = 0, j = 12;
		for (int i = 0; i < size; i++) {
			n++;
			j += 19;
			if (j >= screenH / 3) break;
		}
		return n;
	}

	/** Abstand der Leiste nach unten, damit sie mit 3 px Luft unter n Bossleisten steht (0 = keine). */
	public static int bossOffset(int bars) {
		return bars <= 0 ? 0 : 19 * bars - 1;
	}

	/** Irgendetwas läuft noch (dann jedes Bild neu zeichnen). */
	public boolean busy(long now) {
		return now - vStart < vDur || now - gStart < gDur || pop(now) != 1f || plusAge(now) >= 0 || minusAlpha(now) > 0
				|| bannerTime(now) >= 0 || rays(now) > 0 || preview;
	}
}
