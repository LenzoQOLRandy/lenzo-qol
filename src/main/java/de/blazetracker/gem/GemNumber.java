package de.blazetracker.gem;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 3.5: Gem-Zahlen lesen und schreiben – für das Eingabefeld (Mine-Preis) und für die Gems-Zeile im Scoreboard,
 * mit genau derselben Logik. Ohne Minecraft-Klassen (Selbsttest).
 *
 * <p>Erlaubt: {@code 121,4 Mio}, {@code 121.4M}, {@code 121.400.000}, {@code 121400000}, {@code 121 400 000},
 * {@code 1,2 Mrd}, {@code 1.2B}, {@code 500k}, {@code 500 Tsd}. Ein Punkt oder Komma mit genau drei Ziffern danach
 * ist ein Tausendertrenner; ein einzelnes Komma oder ein einzelner Punkt vor einer Einheit ist ein Dezimalzeichen.
 */
public final class GemNumber {
	/** Nicht lesbar. */
	public static final long INVALID = -1;
	/** Größter erlaubter Wert (1 Billiarde) – schützt vor Überlauf und Unsinn. */
	public static final long MAX = 1_000_000_000_000_000L;

	/** Zahl (Ziffern mit Trennern dazwischen) und optional eine Einheit – das ganze Eingabefeld. */
	private static final Pattern INPUT = Pattern.compile("([0-9](?:[0-9]|[ .,'](?=[0-9]))*)\\s*([a-zäöü]+\\.?)?");
	/** Dasselbe als Stück einer Zeile, ab einer Stelle. */
	private static final Pattern NUMBER_AT = Pattern.compile("([0-9](?:[0-9]|[ .,'](?=[0-9]))*)(?:\\s*([a-zäöü]+\\.?))?",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
	/** Zahl mit Einheit, nach der in der Zeile bis zum Gems-Wort nur noch Zeichen ohne Buchstaben/Ziffern kommen. */
	private static final Pattern NUMBER_AT_END = Pattern.compile("([0-9](?:[0-9]|[ .,'](?=[0-9]))*)(?:\\s*([a-zäöü]+\\.?))?[^\\p{L}\\p{N}]*$",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
	/**
	 * Das Wort „Gems“ / „Gem“ (Groß/klein egal), nicht als Teil eines anderen Worts („Gemeinschaft“) und nicht
	 * in „Gem-Booster“ oder „Gems/h“.
	 */
	static final Pattern GEM_WORD = Pattern.compile("(?<![\\p{L}\\p{N}])gems?(?![\\p{L}\\p{N}/-])",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

	private GemNumber() {}

	// ================================================================== Lesen

	/** Eingabe oder reine Zahl lesen; {@link #INVALID} bei Unsinn. Ein „Gems“ am Ende ist erlaubt. */
	public static long parse(String text) {
		if (text == null) return INVALID;
		String s = clean(text).strip().toLowerCase(Locale.ROOT);
		if (s.endsWith("gems")) s = s.substring(0, s.length() - 4).strip();
		else if (s.endsWith("gem")) s = s.substring(0, s.length() - 3).strip();
		if (s.isEmpty()) return INVALID;
		Matcher m = INPUT.matcher(s);
		if (!m.matches()) return INVALID;
		long unit = unitFactor(m.group(2));
		if (unit < 0) return INVALID;
		return value(m.group(1), unit);
	}

	/** Einheit → Faktor; {@code -1} = unbekannt. */
	static long unitFactor(String unit) {
		if (unit == null || unit.isEmpty()) return 1;
		String u = unit.toLowerCase(Locale.ROOT);
		if (u.endsWith(".")) u = u.substring(0, u.length() - 1);
		return switch (u) {
			case "" -> 1;
			case "k", "tsd", "tausend" -> 1_000L;
			case "m", "mio", "mil", "mill", "million", "millionen", "mn", "kk" -> 1_000_000L;
			case "b", "bn", "mrd", "md", "mld", "milliarde", "milliarden" -> 1_000_000_000L;
			default -> -1;
		};
	}

	/**
	 * Ziffern mit Trennern (Leerzeichen, Apostroph, Punkt, Komma) × Einheit. Prüft die Tausender-Gruppen
	 * (immer genau drei Ziffern) und erlaubt Nachkommastellen nur, wenn eine Einheit dabei ist.
	 */
	static long value(String num, long unit) {
		int n = num.length();
		// in Gruppen zerlegen: Ziffernfolgen und je ein Trenner dazwischen
		int groups = 1;
		for (int i = 0; i < n; i++) if (!Character.isDigit(num.charAt(i))) groups++;
		int[] start = new int[groups], end = new int[groups];
		char[] sep = new char[groups];        // sep[i] = Trenner vor Gruppe i (sep[0] ungenutzt)
		int gi = 0;
		start[0] = 0;
		for (int i = 0; i < n; i++) {
			char c = num.charAt(i);
			if (Character.isDigit(c)) continue;
			end[gi] = i;
			gi++;
			sep[gi] = c == '\'' ? ' ' : c;
			start[gi] = i + 1;
		}
		end[gi] = n;
		for (int i = 0; i < groups; i++) if (end[i] <= start[i]) return INVALID;   // zwei Trenner hintereinander

		// Dezimaltrenner bestimmen
		int dec = -1;                          // Index der Gruppe NACH dem Dezimaltrenner
		boolean dot = false, comma = false;
		int dots = 0, commas = 0;
		for (int i = 1; i < groups; i++) {
			if (sep[i] == '.') { dot = true; dots++; }
			if (sep[i] == ',') { comma = true; commas++; }
		}
		if (dot && comma) {
			char last = sep[groups - 1];
			if (last != '.' && last != ',') return INVALID;
			if ((last == '.' ? dots : commas) != 1) return INVALID;
			dec = groups - 1;
		} else if (dot || comma) {
			int count = dot ? dots : commas;
			if (count == 1) {
				int k = -1;
				for (int i = 1; i < groups; i++) if (sep[i] == '.' || sep[i] == ',') k = i;
				boolean threeDigits = end[k] - start[k] == 3;
				// mit Einheit: Dezimalzeichen („121,4 Mio“); ohne: genau drei Ziffern = Tausender („121.400“)
				if (unit > 1 || !threeDigits) {
					if (k != groups - 1) return INVALID;          // nach dem Dezimalzeichen keine Tausender mehr
					dec = k;
				}
			}
		}

		// Ganzzahl-Teil: Gruppen vor dem Dezimaltrenner; ab der zweiten genau drei Ziffern
		int intGroups = dec < 0 ? groups : dec;
		if (intGroups > 1 && end[0] - start[0] > 3) return INVALID;
		for (int i = 1; i < intGroups; i++) if (end[i] - start[i] != 3) return INVALID;
		long intPart = 0;
		int digits = 0;
		for (int i = 0; i < intGroups; i++) {
			for (int j = start[i]; j < end[i]; j++) {
				if (++digits > 16) return INVALID;
				intPart = intPart * 10 + (num.charAt(j) - '0');
			}
		}
		long frac = 0, fracScale = 1;
		boolean fracNonZero = false;
		if (dec >= 0) {
			int len = end[dec] - start[dec];
			if (len > 9) return INVALID;
			for (int j = start[dec]; j < end[dec]; j++) {
				int d = num.charAt(j) - '0';
				frac = frac * 10 + d;
				fracScale *= 10;
				if (d != 0) fracNonZero = true;
			}
			if (unit == 1 && fracNonZero) return INVALID;    // Gems sind ganze Zahlen: „45,3“ ohne Einheit ist unklar
		}
		if (intPart > MAX / unit) return INVALID;
		long v = intPart * unit;
		if (frac > 0) v += (frac * unit * 2 + fracScale) / (2 * fracScale);   // kaufmännisch runden
		return v > MAX ? INVALID : v;
	}

	/** Geschützte und schmale Leerzeichen → normale, unsichtbare Zeichen weg. */
	public static String clean(String s) {
		if (s == null) return "";
		StringBuilder b = null;
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			char r = switch (c) {
				case ' ', ' ', ' ', ' ', ' ', ' ', ' ', ' ', ' ', ' ',
				     ' ', ' ', '　' -> ' ';
				case '​', '‌', '‍', '⁠', '﻿' -> '\0';
				default -> c;
			};
			if (r != c && b == null) b = new StringBuilder(s.substring(0, i));
			if (b != null && r != '\0') b.append(r);
		}
		return b == null ? s : b.toString();
	}

	// ================================================================== Scoreboard

	/** Ergebnis der Suche: gelesener Wert (oder {@link #INVALID}), die Zeile(n) dazu und der Index der Gems-Zeile. */
	public record Found(long value, String line, int index) {
		public boolean ok() {
			return value >= 0;
		}
	}

	/**
	 * Die erste Gems-Zeile mit lesbarer Zahl: Zahl dahinter („Gems: 45.312.884“), davor („45,3M Gems“) oder allein
	 * in der nächsten Zeile („Gems:“ / „45.312.884“). {@code null} = keine Zeile mit dem Wort „Gems“;
	 * {@link Found#ok()} == false = Zeile gefunden, aber keine Zahl.
	 */
	public static Found find(List<String> lines) {
		if (lines == null) return null;
		Found firstWithoutNumber = null;
		for (int i = 0; i < lines.size(); i++) {
			String raw = lines.get(i);
			if (raw == null) continue;
			String l = clean(raw);
			Matcher m = GEM_WORD.matcher(l);
			if (!m.find()) continue;
			long v = numberAfter(l, m.end());
			if (v < 0) v = numberBefore(l, m.start());
			if (v >= 0) return new Found(v, raw.strip(), i);
			if (i + 1 < lines.size() && lines.get(i + 1) != null) {
				String next = clean(lines.get(i + 1));
				if (!GEM_WORD.matcher(next).find()) {
					long nv = onlyNumber(next);
					if (nv >= 0) return new Found(nv, raw.strip() + " ⏎ " + next.strip(), i);
				}
			}
			if (firstWithoutNumber == null) firstWithoutNumber = new Found(INVALID, raw.strip(), i);
		}
		return firstWithoutNumber;
	}

	/** Zahl direkt hinter dem Gems-Wort (dazwischen nur Zeichen wie „:“, „»“, „✦“, keine Wörter). */
	static long numberAfter(String l, int from) {
		int i = from;
		while (i < l.length()) {
			char c = l.charAt(i);
			if (Character.isDigit(c)) break;
			if (Character.isLetter(c)) return INVALID;
			i++;
		}
		if (i >= l.length()) return INVALID;
		Matcher m = NUMBER_AT.matcher(l);
		m.region(i, l.length());
		if (!m.lookingAt()) return INVALID;
		String unitText = m.group(2);
		long unit = unitFactor(unitText);
		if (unit < 0) {
			// Wort hinter der Zahl ist keine Einheit („Gems: 45 Punkte“) → ohne Einheit lesen
			unit = 1;
		} else if (unitText != null && m.end() < l.length() && Character.isLetter(l.charAt(m.end()))) {
			unit = 1;
		}
		return value(m.group(1), unit);
	}

	/** Zahl direkt vor dem Gems-Wort („45,3M Gems“, „⛃ 45.312.884 Gems“) – davor dürfen keine Wörter stehen. */
	static long numberBefore(String l, int to) {
		String prefix = l.substring(0, to);
		Matcher m = NUMBER_AT_END.matcher(prefix);
		if (!m.find()) return INVALID;
		for (int i = 0; i < m.start(); i++) if (Character.isLetter(prefix.charAt(i))) return INVALID;
		long unit = unitFactor(m.group(2));
		if (unit < 0) return INVALID;
		return value(m.group(1), unit);
	}

	/** Zeile, die nur aus einer Zahl besteht (Zeichen wie „»“ oder „✦“ davor/dahinter erlaubt). */
	static long onlyNumber(String l) {
		int a = 0, b = l.length();
		while (a < b && !Character.isLetterOrDigit(l.charAt(a))) a++;
		while (b > a && !Character.isLetterOrDigit(l.charAt(b - 1))) b--;      // „Mio.“ → „Mio“ (gleicher Faktor)
		if (a >= b) return INVALID;
		return parse(l.substring(a, b));
	}

	// ================================================================== Schreiben

	/** „45,0 Mio“, „121,4 Mio“, „1,25 Mrd“, „1,2 Mrd“, „812 Tsd“, „4,5 Tsd“, „950“. */
	public static String format(long v) {
		if (v < 0) return "–";
		if (v < 1_000) return Long.toString(v);
		if (v < 9_950) {
			long tenths = (v + 50) / 100;
			return group(tenths / 10) + "," + (tenths % 10) + " Tsd";
		}
		if (v < 999_500) return group((v + 500) / 1_000) + " Tsd";
		if (v < 999_950_000L) {
			long tenths = (v + 50_000) / 100_000;
			return group(tenths / 10) + "," + (tenths % 10) + " Mio";
		}
		long hundredths = (v + 5_000_000L) / 10_000_000L;
		long f = hundredths % 100;
		String frac = f % 10 == 0 ? String.valueOf(f / 10) : (f < 10 ? "0" + f : String.valueOf(f));
		return group(hundredths / 100) + "," + frac + " Mrd";
	}

	/** Mit Vorzeichen: „+2,4 Mio“. */
	public static String plus(long v) {
		return "+" + format(Math.max(0, v));
	}

	/** Volle Zahl mit Punkten: „121.400.000“. */
	public static String full(long v) {
		return v < 0 ? "–" : group(v);
	}

	/** Tausender-Punkte ohne Locale (überall gleich). */
	static String group(long v) {
		String s = Long.toString(v);
		if (s.length() <= 3) return s;
		StringBuilder b = new StringBuilder(s.length() + s.length() / 3);
		int first = s.length() % 3;
		if (first > 0) b.append(s, 0, first);
		for (int i = first; i < s.length(); i += 3) {
			if (b.length() > 0) b.append('.');
			b.append(s, i, i + 3);
		}
		return b.toString();
	}

	/**
	 * Anteil in Zehntel-Prozent (0–1000). Unter dem Ziel nie 1000 (kein „100,0 %“, solange es nicht reicht),
	 * nie über 1000.
	 */
	public static int permille(double fraction, boolean reached) {
		if (!(fraction > 0)) return 0;
		long p = Math.round(fraction * 1000);
		if (reached) return 1000;
		return Math.clamp(p, 0, 999);
	}

	/** „37,1 %“. */
	public static String percent(int permille) {
		int p = Math.clamp(permille, 0, 1000);
		return (p / 10) + "," + (p % 10) + " %";
	}

	/** „37,1 %“ für Wert/Ziel. */
	public static String percent(long value, long goal) {
		if (goal <= 0) return "–";
		return percent(permille((double) value / goal, value >= goal));
	}
}
