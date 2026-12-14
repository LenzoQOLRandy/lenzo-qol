package de.blazetracker.gem;

/**
 * 3.5: Gems aus dem Scoreboard stabil übernehmen – ohne Fehlauslöser. Ohne Minecraft-Klassen (Selbsttest mit
 * Test-Uhr). Zeiten in Millisekunden.
 *
 * <ul>
 *   <li>Ein neuer Wert gilt erst, wenn er zweimal hintereinander gleich gelesen wurde und mindestens
 *       {@link #STABLE_MS} besteht (Scoreboard-Animationen und flackernde Zeilen lösen nichts aus).</li>
 *   <li>Unplausible Sprünge (Faktor 10 und mehr) werden erst nach {@link #IMPLAUSIBLE_MS} Stabilität übernommen.</li>
 *   <li>Erste Lesung, Welt-/Server-Wechsel und eine lange Lücke ohne Gems-Zeile (Lobby) melden {@link Event#FIRST}:
 *       Die Leiste springt direkt, ohne Animation.</li>
 * </ul>
 */
public final class GemTracker {
	public static final long STABLE_MS = 500;
	public static final long IMPLAUSIBLE_MS = 3000;
	/** So lange ohne Gems-Zeile (Lobby, Ladebildschirm) → die nächste Lesung zählt wie die erste. */
	public static final long MISSING_REBASE_MS = 5000;
	/** Ab so langer Lücke zeigt die Leiste den letzten Wert grau mit „zuletzt“. */
	public static final long STALE_MS = 1500;

	public enum Event { NONE, FIRST, GAIN, LOSS }

	private long value = -1;
	private long candidate = -1;
	private long candidateSince;
	private long missingSince = -1;
	private boolean rebase = true;
	private Object context;
	private long from = -1, to = -1;
	private boolean stale;
	private int rejected;

	/**
	 * Eine Lesung verarbeiten.
	 * @param reading gelesener Wert, {@code < 0} = keine Gems-Zeile
	 * @param ctx     Welt/Server (Wechsel = neu anfangen); nur die Identität zählt
	 */
	public Event update(long now, long reading, Object ctx) {
		if (ctx != context) {
			context = ctx;
			rebase = true;
			candidate = -1;
		}
		if (reading < 0) {
			if (missingSince < 0) missingSince = now;
			candidate = -1;
			if (now - missingSince >= MISSING_REBASE_MS) rebase = true;
			stale = now - missingSince >= STALE_MS;
			return Event.NONE;
		}
		missingSince = -1;
		stale = false;
		if (reading == value && !rebase) {
			candidate = -1;                         // Flackern vorbei, alter Wert gilt weiter
			return Event.NONE;
		}
		if (reading != candidate) {
			candidate = reading;
			candidateSince = now;
			return Event.NONE;
		}
		boolean jump = value >= 0 && !rebase && implausible(value, reading);
		if (now - candidateSince < (jump ? IMPLAUSIBLE_MS : STABLE_MS)) return Event.NONE;
		if (jump) rejected++;
		from = value;
		to = reading;
		value = reading;
		candidate = -1;
		if (from < 0 || rebase) {
			rebase = false;
			return Event.FIRST;
		}
		return to > from ? Event.GAIN : Event.LOSS;
	}

	/** Faktor 10 oder mehr (ab 10.000 Gems, damit kleine Startwerte nicht stören). */
	public static boolean implausible(long a, long b) {
		long lo = Math.min(a, b), hi = Math.max(a, b);
		return hi > 10_000 && (lo <= 0 || hi / 10 >= lo);
	}

	/** Alles vergessen (Config neu geladen): Die nächste Lesung zählt wie die erste. */
	public void reset() {
		value = -1;
		candidate = -1;
		missingSince = -1;
		rebase = true;
		stale = false;
		context = null;
	}

	/** Übernommener Wert, {@code -1} = noch nie gelesen. */
	public long value() {
		return value;
	}

	/** Wert vor der letzten Änderung. */
	public long from() {
		return from;
	}

	/** Neuer Wert der letzten Änderung. */
	public long to() {
		return to;
	}

	/** Gems-Zeile seit {@link #STALE_MS} nicht im Scoreboard (Lobby …). */
	public boolean stale() {
		return stale;
	}

	/** Wartet gerade ein neuer Wert auf Bestätigung? */
	public boolean pending() {
		return candidate >= 0;
	}

	/** Wie oft ein unplausibler Sprung erst nach 3 s übernommen wurde (Diagnose). */
	public int rejectedJumps() {
		return rejected;
	}
}
