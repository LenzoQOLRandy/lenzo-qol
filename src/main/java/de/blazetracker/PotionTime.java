package de.blazetracker;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Trank-Dauer aus Text lesen und kurz anzeigen – ohne Minecraft-Klassen (für die Selbsttests). */
public final class PotionTime {
	private PotionTime() {}

	/** „(16:00)“, „(1:30)“, „(1:02:00)“ – so schreibt Minecraft die Dauer hinter den Effekt. */
	private static final Pattern CLOCK = Pattern.compile("\\(\\s*(?:(\\d{1,2}):)?(\\d{1,3}):(\\d{2})\\s*\\)");
	/** „16 Min“, „16 Minuten“, „16min“, „30 Sek“ – falls der Server die Dauer selbst ausschreibt. */
	private static final Pattern WORDS = Pattern.compile("(\\d{1,3})\\s*(min(?:uten?|s)?|m|sek(?:unden)?|sec(?:onds?)?|s)\\b",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

	/** Dauer in Sekunden aus einer Textzeile, oder -1. */
	public static int parseSeconds(String text) {
		if (text == null || text.isEmpty()) return -1;
		Matcher m = CLOCK.matcher(text);
		if (m.find()) {
			int h = m.group(1) == null ? 0 : Integer.parseInt(m.group(1));
			int min = Integer.parseInt(m.group(2));
			int s = Integer.parseInt(m.group(3));
			if (s >= 60) return -1;
			return h * 3600 + min * 60 + s;
		}
		Matcher w = WORDS.matcher(text);
		if (w.find()) {
			int n = Integer.parseInt(w.group(1));
			String unit = w.group(2).toLowerCase(Locale.ROOT);
			return unit.startsWith("m") ? n * 60 : n;
		}
		return -1;
	}

	/** Kurz für den Slot: „16m“, „1:30“, „45s“; unbekannt oder ∞ → "". */
	public static String label(int seconds) {
		if (seconds <= 0) return "";
		if (seconds < 60) return seconds + "s";
		if (seconds % 60 == 0) return (seconds / 60) + "m";
		if (seconds >= 600) return Math.round(seconds / 60f) + "m";   // „12:30“ wäre zu breit
		return (seconds / 60) + ":" + String.format(Locale.ROOT, "%02d", seconds % 60);
	}

	/** Ticks (20 pro Sekunde) in Sekunden, wie Minecraft im Tooltip (abgerundet). */
	public static int ticksToSeconds(int ticks) {
		return ticks <= 0 ? 0 : ticks / 20;
	}
}
