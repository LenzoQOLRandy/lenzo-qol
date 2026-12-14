package de.blazetracker;

import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Zustandsautomat der Insel-Wellen (BEREIT → WELLE(n) → … → GESCHAFFT → BEREIT) – ohne Minecraft, damit er testbar ist.
 * Alle Zeiten sind Nanosekunden einer Uhr, die beim pausierten Spiel stehen bleibt.
 * <p>
 * Mob-Zahl „3/5 Mobs“: Die Screenshots zeigen „3/5“, „5/5“ und „3/3“ – daraus allein ist nicht sicher, ob die erste Zahl
 * die <b>übrigen</b> oder die <b>getöteten</b> Mobs zählt. Deshalb wird es am Verlauf innerhalb einer Welle erkannt:
 * wird die Zahl kleiner, zählt sie die übrigen Mobs, wird sie größer, die getöteten ({@link #mobsCountDown()}).
 * Die Zahl wird nur angezeigt und nie für die Zeitmessung benutzt.
 */
public final class WaveMachine {
	public static final Pattern WAVE = Pattern.compile("(?i)Welle\\s*(\\d+)\\s*/\\s*(\\d+)\\s*[»>]+\\s*(\\d+)\\s*/\\s*(\\d+)\\s*Mobs");
	public static final Pattern DONE = Pattern.compile("(?i)Geschafft\\s*[»>]+\\s*Neuer Kampf in\\s*(\\d+):(\\d{2})");
	public static final Pattern CHAT = Pattern.compile("(?i)Welle\\s*(\\d+)\\s*beginnt");

	public static final long SEC = 1_000_000_000L;
	/** So lange darf die Wellen-Leiste fehlen, bevor der Run als abgebrochen gilt. */
	public static final long BAR_GONE_ABORT = 20 * SEC;
	public static final int MAX_WAVES = 10;

	public enum State { BEREIT, WELLE, GESCHAFFT }

	/** Ereignisse für die Statistik. */
	public interface Listener {
		/** Welle n (1-basiert) in {@code nanos} geschafft. */
		default void waveDone(int n, long nanos) {}
		/** Run komplett: Gesamtzeit und Zeit je Welle (Index 0 = Welle 1). */
		default void runDone(long nanos, long[] waveNanos) {}
		default void aborted(String reason) {}
		/** Wartezeit von „Geschafft“ bis zum Start der nächsten Welle 1. */
		default void waited(long nanos) {}
	}

	private final Listener listener;
	private State state = State.BEREIT;
	private int wave, total, mobsLeft = -1, mobsTotal = -1;
	private boolean partial;                 // mitten im Run dazugekommen → zählt nicht
	private long runStart, waveStart, lastWaveBar, doneAt = -1, nextInSeenAt;
	private int nextInSec = -1;
	private final long[] waveNanos = new long[MAX_WAVES];
	private long lastRunNanos = -1;
	/**
	 * Bedeutung der Mob-Zahl „3/5“: Auf den Screenshots steht zu Beginn einer Welle „5/5“ bzw. „3/3“ (Welle 3) –
	 * die erste Zahl sind also die noch <b>übrigen</b> Mobs (zählt herunter). Zur Sicherheit wird es am Verlauf
	 * geprüft: true = fällt (übrig), false = steigt (getötet), null = noch unbekannt. Nur für die Anzeige.
	 */
	private Boolean mobsCountDown;

	public WaveMachine(Listener listener) {
		this.listener = listener;
	}

	public State state() { return state; }
	public int wave() { return wave; }
	public int total() { return total; }
	public int mobsLeft() { return mobsLeft; }
	public int mobsTotal() { return mobsTotal; }
	public boolean partial() { return partial; }
	public long lastRunNanos() { return lastRunNanos; }
	public Boolean mobsCountDown() { return mobsCountDown; }

	/** Laufzeit der aktuellen Welle bzw. des Runs (0 wenn keiner läuft). */
	public long waveElapsed(long now) { return state == State.WELLE ? now - waveStart : 0; }
	public long runElapsed(long now) { return state == State.WELLE && !partial ? now - runStart : 0; }

	/** Sekunden bis zum nächsten Kampf (geschätzt aus dem letzten Countdown), -1 = unbekannt. */
	public int nextInSec(long now) {
		if (state != State.GESCHAFFT || nextInSec < 0) return -1;
		return (int) Math.max(0, nextInSec - (now - nextInSeenAt) / SEC);
	}

	/** Text einer Bossleiste (ohne Farbcodes). Rückgabe: true, wenn es eine Wellen-Leiste war. */
	public boolean onBar(String text, long now) {
		Matcher m = WAVE.matcher(text);
		if (m.find()) {
			int n = Integer.parseInt(m.group(1)), x = Integer.parseInt(m.group(2));
			lastWaveBar = now;
			if (state != State.WELLE || n != wave) startWave(n, x, now);
			total = x;
			int left = Integer.parseInt(m.group(3));
			if (mobsLeft >= 0 && left != mobsLeft && mobsTotal == Integer.parseInt(m.group(4))) mobsCountDown = left < mobsLeft;
			mobsLeft = left;
			mobsTotal = Integer.parseInt(m.group(4));
			return true;
		}
		m = DONE.matcher(text);
		if (m.find()) {
			if (state == State.WELLE) finishRun(now);
			else if (state == State.BEREIT) { state = State.GESCHAFFT; doneAt = -1; }   // erst beim Countdown dazugekommen
			nextInSec = Integer.parseInt(m.group(1)) * 60 + Integer.parseInt(m.group(2));
			nextInSeenAt = now;
			lastWaveBar = now;
			return true;
		}
		return false;
	}

	/** Chat-Zeile (ohne Farbcodes): „Welle 3 beginnt!“ ist oft etwas früher als die Leiste. */
	public void onChat(String text, long now) {
		Matcher m = CHAT.matcher(text);
		if (!m.find()) return;
		int n = Integer.parseInt(m.group(1));
		if (state == State.WELLE && n == wave) return;
		startWave(n, total, now);
		lastWaveBar = now;
	}

	private void startWave(int n, int x, long now) {
		if (n < 1 || n > MAX_WAVES) return;
		if (state == State.WELLE) {
			if (n == wave + 1) {
				finishWave(now);
			} else if (n == 1) {
				abort("neuer Run ohne „Geschafft“");
			} else {
				// Welle übersprungen/unklar → Zeit dieser Welle unbekannt
				if (n > wave) finishWave(now);
				else partial = true;
			}
		}
		if (state != State.WELLE) {
			// neuer Run (oder mitten hinein)
			if (state == State.GESCHAFFT && doneAt >= 0 && n == 1) listener.waited(now - doneAt);
			partial = n != 1;
			runStart = now;
			Arrays.fill(waveNanos, 0);
		}
		state = State.WELLE;
		wave = n;
		if (x > 0) total = x;
		waveStart = now;
		mobsLeft = mobsTotal = -1;
	}

	private void finishWave(long now) {
		long d = now - waveStart;
		if (wave >= 1 && wave <= MAX_WAVES) waveNanos[wave - 1] = d;
		if (!partial) listener.waveDone(wave, d);
	}

	private void finishRun(long now) {
		finishWave(now);
		if (!partial) {
			lastRunNanos = now - runStart;
			listener.runDone(lastRunNanos, Arrays.copyOf(waveNanos, Math.max(wave, total)));
		}
		state = State.GESCHAFFT;
		doneAt = now;
		partial = false;
	}

	/**
	 * Jeden (zweiten) Tick: Wellen-Leiste gerade sichtbar? Noch auf der Island? Tot?
	 * Leiste &gt; 20 s weg, Island verlassen oder Tod = Run abgebrochen.
	 */
	public void tick(long now, boolean waveBarVisible, boolean onIsland, boolean dead) {
		if (waveBarVisible) lastWaveBar = now;
		if (state == State.WELLE) {
			if (dead) abort("gestorben");
			else if (!onIsland) abort("Island verlassen");
			else if (!waveBarVisible && now - lastWaveBar > BAR_GONE_ABORT) abort("Wellen-Leiste weg");
		} else if (state == State.GESCHAFFT && !waveBarVisible && now - lastWaveBar > 60 * SEC) {
			state = State.BEREIT;
			doneAt = -1;
		}
	}

	/** Run abbrechen (z. B. Verbindung getrennt). */
	public void abort(String reason) {
		if (state == State.WELLE && !partial) listener.aborted(reason);
		state = State.BEREIT;
		wave = 0;
		partial = false;
		doneAt = -1;
		mobsLeft = mobsTotal = -1;
	}
}
