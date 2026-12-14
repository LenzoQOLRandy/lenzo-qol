package de.blazetracker;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Bereiche auf RandyMC, erkannt am Biom:
 * randy:mine/… = Mine, …fish… = Angelmine, …island… = Island, …plot… = Plotwelt, minecraft:plains („Ebene“) = Warzone.
 * Für jeden Bereich kann man einstellen, welche Anzeigen sichtbar sind.
 */
public final class Areas {
	public enum Area {
		MINE("Mine"), FISHMINE("Angelmine"), ISLAND("Island"), PLOT("Plotwelt"), WARZONE("Warzone"), OTHER("Sonstiges");

		public final String label;

		Area(String label) {
			this.label = label;
		}
	}

	/** Alle Anzeigen/Funktionen, die pro Bereich geschaltet werden können (Schlüssel → Name). */
	public static final Map<String, String> FEATURES = new java.util.LinkedHashMap<>();

	static {
		FEATURES.put("booster", "Chest-Booster");
		FEATURES.put("boostertimers", "Booster-Timer");
		FEATURES.put("kit", "Kit-Timer");
		FEATURES.put("session", "Mining-Session");
		FEATURES.put("durability", "Haltbarkeit");
		FEATURES.put("inventory", "Inventarwert");
		FEATURES.put("presence", "Meldungen (Chat 2)");
		FEATURES.put("cases", "Case-Tracker");
		FEATURES.put("chesthistory", "Chest-Booster-History");
		FEATURES.put("fishing", "Angel-Tracker");
		FEATURES.put("island", "Island-Tracker");
		FEATURES.put("waypoints", "Waypoints");
		FEATURES.put("blocks", "Block-Highlight");
		FEATURES.put("waves", "Wellen-Tracker");
		FEATURES.put("skillxp", "Skill-XP");
		FEATURES.put("gemgoal", "Gem-Ziel");
	}

	private static Area detected = Area.OTHER;
	private static String biomeId = "";

	private Areas() {}

	public static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null) return;
		Holder<Biome> h = mc.level.getBiome(mc.player.blockPosition());
		biomeId = h.unwrapKey().map(k -> k.identifier().toString()).orElse("");
		detected = classify(biomeId);
	}

	static Area classify(String id) {
		String s = id.toLowerCase(Locale.ROOT);
		int c = s.indexOf(':');
		String ns = c < 0 ? "minecraft" : s.substring(0, c), path = c < 0 ? s : s.substring(c + 1);
		if (path.contains("fish") || path.contains("angel")) return Area.FISHMINE;
		if (path.contains("island") || path.contains("insel")) return Area.ISLAND;
		if (path.contains("plot")) return Area.PLOT;
		if (!ns.equals("minecraft") && (path.startsWith("mine") || path.contains("mine/"))) return Area.MINE;
		if (s.equals("minecraft:plains")) return Area.WARZONE;
		return Area.OTHER;
	}

	public static Area detected() {
		return detected;
	}

	public static String biomeId() {
		return biomeId;
	}

	/** Aktiver Bereich: automatisch erkannt oder fest eingestellt. */
	public static Area current() {
		String o = BlazeConfig.get().areaOverride;
		if (o != null && !o.equals("AUTO")) {
			try {
				return Area.valueOf(o);
			} catch (IllegalArgumentException ignored) {
			}
		}
		return detected;
	}

	/** Standardwert, wenn für einen Bereich noch nichts eingestellt ist: die bisherige globale Einstellung. */
	public static boolean fallback(String key) {
		BlazeConfig c = BlazeConfig.get();
		return switch (key) {
			case "booster" -> c.boosterHud.visible;
			case "boostertimers" -> c.boosterTimersHud.visible;
			case "kit" -> c.kitHud.visible;
			case "session" -> c.sessionHud.visible;
			case "durability" -> c.durabilityHud.visible;
			case "inventory" -> c.inventoryHud.visible;
			case "presence" -> c.presenceHud.visible;
			case "cases" -> c.caseHud.visible;
			case "chesthistory" -> c.chestHistoryHud.visible;
			case "fishing" -> c.fishHud.visible;
			case "island" -> c.islandHud.visible;
			case "waves" -> c.waveHud.visible;
			case "skillxp" -> c.skillHud.visible;
			case "gemgoal" -> c.gemGoalHud.visible;
			default -> true;
		};
	}

	/** Sichtbarkeit, solange im Bereich nichts eingestellt ist (Standard je Anzeige). */
	public static boolean defaultVisible(Area area, String key) {
		return switch (key) {
			// Case-Tracker standardmäßig nur in der Warzone, Angel-/Island-Tracker nur in ihrem Bereich
			case "cases" -> area == Area.WARZONE && fallback(key);
			case "fishing" -> area == Area.FISHMINE && fallback(key);
			// 3.0: Wellen-Tracker nur auf der Island, Skill-XP in Mine, Angelmine und Island
			case "island", "waves" -> area == Area.ISLAND && fallback(key);
			case "skillxp" -> (area == Area.MINE || area == Area.FISHMINE || area == Area.ISLAND) && fallback(key);
			default -> fallback(key);
		};
	}

	public static boolean visible(Area area, String key) {
		return visible(area, key, defaultVisible(area, key));
	}

	public static void toggle(Area area, String key) {
		set(area, key, !visible(area, key));
	}

	public static boolean visible(Area area, String key, boolean fallback) {
		Map<String, Boolean> m = BlazeConfig.get().areaVisible.get(area.name());
		if (m == null) return fallback;
		Boolean b = m.get(key);
		return b == null ? fallback : b;
	}

	/** Im aktuellen Bereich sichtbar? */
	public static boolean visible(String key, boolean fallback) {
		if (key.equals("cases") || key.equals("fishing") || key.equals("island")
				|| key.equals("waves") || key.equals("skillxp")) return visible(current(), key);
		return visible(current(), key, fallback);
	}

	public static void set(Area area, String key, boolean value) {
		BlazeConfig.get().areaVisible.computeIfAbsent(area.name(), k -> new HashMap<>()).put(key, value);
		BlazeConfig.get().save();
	}

	public static void copyToAll(Area from) {
		for (Area a : Area.values()) {
			if (a == from) continue;
			for (String key : FEATURES.keySet()) {
				BlazeConfig.get().areaVisible.computeIfAbsent(a.name(), k -> new HashMap<>()).put(key, visible(from, key));
			}
		}
		BlazeConfig.get().save();
	}
}
