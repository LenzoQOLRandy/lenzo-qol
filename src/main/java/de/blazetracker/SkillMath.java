package de.blazetracker;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reine Rechenlogik des Skill-XP-Trackers (ohne Minecraft, damit testbar). */
public final class SkillMath {
	public static final Pattern LEVEL = Pattern.compile("(?i)Aktuelles Level:\\s*(\\d+)");
	public static final Pattern EXP = Pattern.compile("(?i)EXP:\\s*([\\d.]+)\\s*/\\s*([\\d.]+)");

	private SkillMath() {}

	/** Ein gelesener Stand: Level, EXP im Level, benötigte EXP bis zum nächsten Level. */
	public record Reading(int level, long exp, long need) {}

	/** Ergebnis einer Differenz: gewonnene XP und ob dafür geschätzt werden musste („≈“). */
	public record Gain(long xp, boolean estimated) {}

	/** „120.947“ → 120947 (Punkte sind Tausendertrenner), sonst -1. */
	public static long num(String s) {
		String d = s.replace(".", "").strip();
		if (d.isEmpty() || d.length() > 15) return -1;
		for (int i = 0; i < d.length(); i++) if (!Character.isDigit(d.charAt(i))) return -1;
		return Long.parseLong(d);
	}

	/** Liest Level und EXP aus Tooltip-Zeilen (Farbcodes schon entfernt), sonst null. */
	public static Reading parse(List<String> lines) {
		int level = -1;
		long exp = -1, need = -1;
		for (String raw : lines) {
			String l = raw.replace(' ', ' ');
			Matcher m = LEVEL.matcher(l);
			if (level < 0 && m.find()) level = Integer.parseInt(m.group(1));
			m = EXP.matcher(l);
			if (exp < 0 && m.find()) {
				exp = num(m.group(1));
				need = num(m.group(2));
			}
		}
		if (level < 0 || exp < 0 || need <= 0) return null;
		return new Reading(level, exp, need);
	}

	/**
	 * Benötigte EXP für ein Level: bekannter Wert aus der Tabelle, sonst der nächste bekannte darunter
	 * (bzw. darüber), sonst {@code fallback}. {@code est[0]} wird true, wenn geschätzt.
	 */
	public static long needFor(Map<Integer, Long> needs, int level, long fallback, boolean[] est) {
		Long v = needs.get(level);
		if (v != null && v > 0) return v;
		est[0] = true;
		long best = -1;
		int bestDist = Integer.MAX_VALUE;
		for (var e : needs.entrySet()) {
			if (e.getValue() == null || e.getValue() <= 0) continue;
			int dist = Math.abs(e.getKey() - level);
			// bei gleichem Abstand den Wert darunter nehmen (= „letzter bekannter Bedarf“)
			if (dist < bestDist || (dist == bestDist && e.getKey() < level)) { bestDist = dist; best = e.getValue(); }
		}
		return best > 0 ? best : fallback;
	}

	/**
	 * Gewonnene XP zwischen zwei Messpunkten. Bei Level-Up:
	 * (benötigt_alt − exp_alt) + Summe der Zwischenlevel + exp_neu; unbekannte Zwischenlevel werden geschätzt.
	 */
	public static Gain gained(Reading old, Reading now, Map<Integer, Long> needs) {
		if (old == null || now == null) return new Gain(0, false);
		if (now.level == old.level) return new Gain(Math.max(0, now.exp - old.exp), false);
		if (now.level < old.level) return new Gain(0, false);     // Reset/Prestige: nicht rechnen
		boolean[] est = {false};
		long sum = Math.max(0, old.need - old.exp);
		for (int l = old.level + 1; l < now.level; l++) sum += needFor(needs, l, old.need, est);
		sum += now.exp;
		return new Gain(sum, est[0]);
	}

	/** EXP bis zum Ziel-Level (inklusive Rest im aktuellen Level), {@code est[0]} = geschätzt. */
	public static long toTarget(Reading cur, int target, Map<Integer, Long> needs, boolean[] est) {
		if (cur == null || target <= cur.level) return 0;
		long sum = Math.max(0, cur.need - cur.exp);
		for (int l = cur.level + 1; l < target; l++) sum += needFor(needs, l, cur.need, est);
		return sum;
	}

	/** Millisekunden bis zu {@code xp} bei {@code perHour}, oder -1. */
	public static long msFor(long xp, double perHour) {
		if (perHour <= 0) return -1;
		double h = xp / perHour;
		return h > 10_000 ? -1 : (long) (h * 3_600_000L);
	}

	/** XP pro Stunde. */
	public static double perHour(long xp, long ms) {
		return ms < 60_000 || xp <= 0 ? 0 : xp * 3_600_000.0 / ms;
	}
}
