package de.blazetracker.anim;

/**
 * 3.3: Zeitablauf der Buch-Animation – ohne Minecraft-Klassen (Selbsttest).
 * Grundlage sind 3,5 s; bei anderer Dauer wird alles gleichmäßig gestreckt bzw. gestaucht.
 * <pre>
 *   0,00–0,35  Buch springt herein (leicht über 100 %, dann zurück)
 *   0,35–0,60  Buch klappt auf
 *   0,50–1,00  Seiten blättern
 *   0,50       Titel „+ II Löwenherz“ springt herein, 0,90–1,50 Glanz-Streifen über den Titel
 *   0,80 / 1,25 / 1,70  Items fliegen heraus (drei Wellen)
 *   3,00–3,50  Buch klappt zu, alles blendet aus
 * </pre>
 */
public final class AnimTimeline {
	public static final double BASE = 3.5;
	/** Zeitpunkte (in der 3,5-s-Grundlage) der drei Item-Wellen und ihr Anteil an allen Items. */
	public static final double[] BURST_AT = {0.80, 1.25, 1.70};
	public static final double[] BURST_SHARE = {0.5, 0.3, 0.2};
	/** Bei so vielen wartenden Animationen wird jede auf {@link #FAST_SECONDS} gekürzt. */
	public static final int FAST_WHEN_WAITING = 3;
	public static final double FAST_SECONDS = 2.0;
	public static final int MAX_QUEUE = 5;

	private AnimTimeline() {}

	/**
	 * Ein Bild der Animation.
	 * @param bookScale  Größe des Buchs (0 … ~1,15 … 1)
	 * @param open       aufgeklappt (0 … 1)
	 * @param flip       Blätter-Fortschritt (wächst; jede ganze Zahl = eine Seite)
	 * @param titleAlpha Sichtbarkeit des Titels (0 … 1)
	 * @param titleScale Größe des Titels (Sprung herein)
	 * @param shine      Glanz-Streifen 0 … 1 über den Titel, -1 = keiner
	 * @param alpha      Gesamt-Sichtbarkeit (Ausblenden am Ende)
	 * @param done       Animation vorbei
	 */
	public record Frame(double bookScale, double open, double flip, double titleAlpha, double titleScale,
	                    double shine, double alpha, boolean done) {}

	/** Bild zur Zeit {@code t} (Sekunden seit Start) bei Gesamtdauer {@code duration} (Sekunden). */
	public static Frame at(double t, double duration) {
		if (duration <= 0) duration = BASE;
		if (t >= duration) return new Frame(0, 0, 0, 0, 0, -1, 0, true);
		double b = Math.max(0, t) * BASE / duration;           // Zeit in der 3,5-s-Grundlage
		double bookScale;
		if (b < 0.35) bookScale = easeOutBack(b / 0.35);
		else if (b < 3.0) bookScale = 1.0;
		else bookScale = 1.0 - 0.35 * smooth((b - 3.0) / 0.5);
		double open;
		if (b < 0.35) open = 0;
		else if (b < 0.60) open = smooth((b - 0.35) / 0.25);
		else if (b < 3.0) open = 1;
		else open = 1 - smooth((b - 3.0) / 0.4);
		double flip = 2.5 * smooth(clamp01((b - 0.5) / 0.5));
		double titleAlpha = b < 0.5 ? 0 : Math.min(1, (b - 0.5) / 0.15);
		double titleScale = b < 0.5 ? 0 : easeOutBack(clamp01((b - 0.5) / 0.3));
		double shine = b >= 0.9 && b <= 1.5 ? (b - 0.9) / 0.6 : -1;
		double alpha = b < 3.0 ? 1 : 1 - smooth((b - 3.0) / 0.5);
		return new Frame(bookScale, open, flip, titleAlpha, titleScale, shine, alpha, false);
	}

	/** Zeitpunkt (Sekunden) der Item-Welle {@code i} bei Dauer {@code duration}. */
	public static double burstTime(int i, double duration) {
		return BURST_AT[i] * duration / BASE;
	}

	/** Wie viele Items Welle {@code i} bei insgesamt {@code total} bringt (Summe = total). */
	public static int burstCount(int i, int total) {
		if (i == BURST_AT.length - 1) {
			int used = 0;
			for (int k = 0; k < i; k++) used += burstCount(k, total);
			return Math.max(0, total - used);
		}
		return (int) Math.round(total * BURST_SHARE[i]);
	}

	/** Dauer einer Animation: eingestellt (Zehntelsekunden), bei vielen wartenden gekürzt. */
	public static double duration(int setTenths, int waiting) {
		double d = Math.clamp(setTenths, 20, 60) / 10.0;
		return waiting >= FAST_WHEN_WAITING ? Math.min(d, FAST_SECONDS) : d;
	}

	/** Items gesamt: Wenig / Normal / Viel; im Leistungsmodus höchstens 15. */
	public static int itemCount(String amount, boolean lowPerf) {
		int n = switch (amount == null ? "" : amount) {
			case "FEW" -> 15;
			case "MANY" -> Particles.MAX;
			default -> 40;
		};
		return lowPerf ? Math.min(n, 15) : n;
	}

	static double easeOutBack(double x) {
		x = clamp01(x);
		double c1 = 2.2, c3 = c1 + 1;               // etwa 15 % über das Ziel hinaus
		return 1 + c3 * Math.pow(x - 1, 3) + c1 * Math.pow(x - 1, 2);
	}

	static double smooth(double x) {
		x = clamp01(x);
		return x * x * (3 - 2 * x);
	}

	static double clamp01(double x) {
		return x < 0 ? 0 : x > 1 ? 1 : x;
	}
}
