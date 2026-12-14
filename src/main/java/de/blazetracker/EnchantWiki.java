package de.blazetracker;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Enchant-Daten aus https://randymc.de/wiki/enchants.md: Text, Seltenheit, Max. Stufe, Auslösechance je Stufe,
 * „Wirkt immer“, Sockel und „Wirkt in“. Dazu die errechneten Werte je Stufe bei „Wirkt immer“ (mit „≈“).
 */
public final class EnchantWiki {
	private EnchantWiki() {}

	private static final String[] ROMAN = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X",
			"XI", "XII", "XIII", "XIV", "XV", "XVI", "XVII", "XVIII", "XIX", "XX"};

	public static String roman(int n) {
		return n >= 0 && n < ROMAN.length ? ROMAN[n] : String.valueOf(n);
	}

	/** Römische Zahl (I–XX) bzw. Ziffern → Wert, sonst 0. */
	public static int fromRoman(String s) {
		if (s == null) return 0;
		String u = s.trim().toUpperCase(Locale.ROOT);
		if (u.matches("\\d{1,3}")) return Integer.parseInt(u);
		for (int i = 1; i < ROMAN.length; i++) if (ROMAN[i].equals(u)) return i;
		return 0;
	}

	/** „3,2“ → 3.2 (Punkt = Tausender, Komma = Dezimal). */
	public static double num(String s) {
		return Double.parseDouble(s.trim().replace(".", "").replace(",", "."));
	}

	// ------------------------------------------------------------------ Markdown lesen

	public static final class Parsed {
		public String category, name, desc = "", rarity = "";
		public int maxLevel;
		public double[] chances;
		public boolean always;
		public Boolean usesSocket;
		public final List<String> places = new ArrayList<>();
	}

	private static final Pattern CHANCE = Pattern.compile("\\b([IVX]+)\\s+(\\d+(?:[.,]\\d+)?)\\s*%");
	private static final Pattern LINK_TEXT = Pattern.compile("\\[([^\\]]*)\\]\\([^)]*\\)");

	/** Alle Enchants aus enchants.md in Reihenfolge (Kategorie = Überschrift „###“). */
	public static List<Parsed> parseMd(String md) {
		List<Parsed> out = new ArrayList<>();
		String cat = null;
		Parsed cur = null;
		boolean inProps = false;
		for (String raw : md.replace("\r", "").replace('\u00A0', ' ').replace('\u202F', ' ').split("\n")) {
			String ln = raw.strip();
			if (ln.startsWith("#### ")) {
				cur = new Parsed();
				cur.category = cat;
				cur.name = ln.substring(5).strip();
				out.add(cur);
				inProps = false;
				continue;
			}
			if (ln.startsWith("### ")) { cat = ln.substring(4).strip(); cur = null; continue; }
			if (ln.startsWith("#") || cur == null) continue;
			if (ln.startsWith("- ")) {
				inProps = true;
				String p = ln.substring(2).strip();
				if (p.startsWith("Seltenheit:")) cur.rarity = p.substring(11).strip();
				else if (p.startsWith("Max. Stufe:")) cur.maxLevel = Integer.parseInt(p.replaceAll("\\D", "").isEmpty() ? "0" : p.replaceAll("\\D", ""));
				else if (p.startsWith("Auslösechance")) {
					double[] ch = new double[ROMAN.length];
					int max = 0;
					Matcher m = CHANCE.matcher(p.substring(p.indexOf(':') + 1));
					while (m.find()) {
						int lv = fromRoman(m.group(1));
						if (lv <= 0 || lv >= ch.length) continue;
						ch[lv] = num(m.group(2));
						max = Math.max(max, lv);
					}
					if (max > 0) {
						cur.chances = new double[max];
						for (int i = 1; i <= max; i++) cur.chances[i - 1] = ch[i];
					}
				} else if (p.equals("Wirkt immer")) cur.always = true;
				else if (p.equals("Belegt einen Sockel")) cur.usesSocket = true;
				else if (p.equals("Belegt keinen Sockel")) cur.usesSocket = false;
				else if (p.startsWith("Wirkt in:")) {
					Matcher m = Pattern.compile("\\[([^\\]]+)\\]").matcher(p);
					while (m.find()) cur.places.add(m.group(1));
				}
				continue;
			}
			if (!ln.isEmpty() && !inProps) {
				String t = LINK_TEXT.matcher(ln).replaceAll("$1");
				cur.desc = cur.desc.isEmpty() ? t : cur.desc + "\n" + t;
			}
		}
		for (Parsed p : out) if (p.maxLevel == 0 && p.chances != null) p.maxLevel = p.chances.length;
		return out;
	}

	// ------------------------------------------------------------------ Werte je Stufe

	private static final Pattern PER_LEVEL = Pattern.compile(
			"(je\\s+)?(\\d+(?:,\\d+)?)\\s*(%|Sekunden?|Herzen|Blöcke|Blöcken)((?:\\s+[\\wäöüÄÖÜß-]+){0,3}?)\\s+pro Stufe( und Armor-Teil)?");
	private static final Pattern FROM_TO = Pattern.compile(
			"von (\\d+(?:,\\d+)?)\\s*([\\wäöüÄÖÜß]+) auf bis zu (\\d+(?:,\\d+)?)\\s*([\\wäöüÄÖÜß]+) auf Stufe ([IVX]+)");
	private static final Pattern I_TO_X = Pattern.compile(
			"(\\d+(?:,\\d+)?)\\s*([^\\d,.]*?)\\s*auf Stufe I bis (?:zu )?(\\d+(?:,\\d+)?)\\s*([^\\d,.]*?)\\s*auf Stufe ([IVX]+)");

	/** Ergebnis für eine Stufe: Text (z. B. „35,4 %“, „≈18 %“, „bis Stufe V“) und ob errechnet (≈). */
	public record Value(String text, boolean estimated) {}

	/**
	 * Wert eines Enchants auf Stufe {@code level}: Auslösechance aus dem Wiki, sonst bei „Wirkt immer“ der aus der
	 * Beschreibung errechnete Wert (mit „≈“), bei Siegel „bis Stufe n“ und bei Sockel „n Plätze“. null = nichts Sicheres.
	 */
	public static Value value(WikiData.Enchant e, int level) {
		if (level <= 0) return null;
		if (e.chances != null) {
			if (level > e.chances.length) return null;
			return new Value(Fmt.pct(e.chances[level - 1]), false);
		}
		String n = e.name.toLowerCase(Locale.ROOT);
		if (n.equals("siegel")) return new Value("bis Stufe " + roman(level), false);
		if (n.equals("sockel")) return new Value(level + (level == 1 ? " Platz" : " Plätze"), false);
		if (!e.always) return null;
		return computed(e.desc == null ? "" : e.desc, level, Math.max(1, e.maxLevel));
	}

	/** Errechneter Wert aus der Beschreibung (nur lineare Angaben), sonst null. */
	static Value computed(String desc, int level, int maxLevel) {
		String d = desc.replace('\n', ' ').replace('\u00A0', ' ').replace('\u202F', ' ');
		Matcher m = FROM_TO.matcher(d);
		if (m.find()) {
			int top = fromRoman(m.group(5));
			if (top > 0) {
				double a = num(m.group(1)), b = num(m.group(3));
				double v = a + (b - a) * level / top;
				return new Value("≈" + Fmt.dec(v, decimals((b - a) / top)) + " " + unit(m.group(4), v), true);
			}
		}
		m = I_TO_X.matcher(d);
		if (m.find()) {
			int top = fromRoman(m.group(5));
			if (top > 1) {
				double a = num(m.group(1)), b = num(m.group(3));
				double v = a + (b - a) * (level - 1) / (top - 1);
				String u = m.group(4).isBlank() ? m.group(2).strip() : m.group(4).strip();
				return new Value("≈" + Fmt.dec(v, decimals((b - a) / (top - 1))) + (u.isEmpty() ? "" : " " + unit(u, v)), true);
			}
		}
		m = PER_LEVEL.matcher(d);
		if (m.find()) {
			double v = num(m.group(2)) * level;
			String u = m.group(3);
			String shown = u.equals("%") ? " %" : u.startsWith("Sekunde") ? " s" : " " + unit(u, v);
			if (m.group(5) != null) shown += " je Teil";                       // „pro Stufe und Armor-Teil“
			else if (m.group(1) != null && d.contains("Mitglied")) shown += " je Mitglied";
			return new Value("≈" + Fmt.dec(v, 2) + shown, true);
		}
		return null;
	}

	private static int decimals(double step) {
		return Math.abs(step) < 0.1 ? 2 : 1;
	}

	private static String unit(String u, double v) {
		return switch (u) {
			case "Blöcken", "Blöcke", "Block" -> v == 1 ? "Block" : "Blöcke";
			case "Herzen", "Herz" -> v == 1 ? "Herz" : "Herzen";
			default -> u;
		};
	}

	// ------------------------------------------------------------------ Suche im Wiki-Index

	/** Enchant zu einem Namen (ohne Stufe); bei mehreren gleichnamigen entscheidet die Farbe (Erfahrung: Mining/Angeln). */
	public static WikiData.Enchant find(String name, Integer color) {
		String n = name.toLowerCase(Locale.ROOT).strip();
		WikiData.Enchant best = null;
		int bd = Integer.MAX_VALUE;
		for (WikiData.EnchantCategory c : WikiData.enchants()) {
			for (WikiData.Enchant e : c.enchants) {
				if (!e.name.toLowerCase(Locale.ROOT).equals(n)) continue;
				int d = color == null ? 0 : dist(color & 0xFFFFFF, e.color & 0xFFFFFF);
				if (best == null || d < bd) { best = e; bd = d; }
			}
		}
		return best;
	}

	private static int dist(int a, int b) {
		int dr = (a >> 16 & 255) - (b >> 16 & 255), dg = (a >> 8 & 255) - (b >> 8 & 255), db = (a & 255) - (b & 255);
		return dr * dr + dg * dg + db * db;
	}
}
