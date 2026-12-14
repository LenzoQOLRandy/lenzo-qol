package de.blazetracker;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Timer für alle Booster. Erkennt im Chat z. B.
 * „Booster » HeLovesCannabis hat einen Minen-Booster aktiviert! (30 Min)“ und
 * „Booster » Der Minen-Booster ist abgelaufen. …“.
 */
public final class BoosterTimers {
	public enum Type {
		MINE("Minen-Booster", "Minen", 0xFFFF55, 30),
		FISHING("Angel-Booster", "Angeln", 0x55FFFF, 30),
		ISLAND("Insel-Booster", "Inseln", 0x55FF55, 30),
		XP("Doppel-XP Booster", "Doppel-XP", 0xFF55FF, 30),
		CHEST("Chest Booster", "Chest", 0xFFAA00, 3);

		public final String label, shortLabel;
		public final int color, defaultMinutes;

		Type(String label, String shortLabel, int color, int defaultMinutes) {
			this.label = label;
			this.shortLabel = shortLabel;
			this.color = color;
			this.defaultMinutes = defaultMinutes;
		}
	}

	static final Pattern ACTIVATED = Pattern.compile(
			"([A-Za-z0-9_]{3,16}) hat (?:den|einen|eine|das|die) (.+?) aktiviert!?(?:\\s*\\((\\d+)\\s*Min)?");
	static final Pattern EXPIRED = Pattern.compile("(?:Der|Die|Das) (.+?) ist abgelaufen");

	private BoosterTimers() {}

	public static Type typeOf(String name) {
		String s = name.toLowerCase(Locale.ROOT);
		if (s.contains("chest") || s.contains("kiste")) return Type.CHEST;
		if (s.contains("xp") || s.contains("exp") || s.contains("erfahrung")) return Type.XP;
		if (s.contains("angel") || s.contains("fish")) return Type.FISHING;
		if (s.contains("insel") || s.contains("island")) return Type.ISLAND;
		if (s.contains("mine") || s.contains("mining")) return Type.MINE;
		return null;
	}

	public static void onMessage(Component message) {
		String text = ChatFormatting.stripFormatting(message.getString());
		if (text == null || !text.contains("Booster")) return;
		BlazeConfig cfg = BlazeConfig.get();

		Matcher m = ACTIVATED.matcher(text);
		if (m.find()) {
			Type t = typeOf(m.group(2));
			if (t == null) return;
			long now = System.currentTimeMillis();
			long dur = m.group(3) != null ? Long.parseLong(m.group(3)) * 60_000L
					: (t == Type.CHEST ? cfg.boosterSeconds * 1000L : t.defaultMinutes * 60_000L);
			cfg.boosterTimerEnds.put(t.name(), now + dur);
			cfg.boosterTimerBy.put(t.name(), m.group(1));
			if (t == Type.CHEST) {          // große Chest-Booster-Anzeige + History
				ChestHistoryHud.record(m.group(1), m.group(2).replaceAll("[^\\p{L}\\p{N} -]", "").trim());
				cfg.boosterBy = m.group(1);
				cfg.boosterType = t.label;
				cfg.boosterEnd = now + dur;
			}
			cfg.save();
			return;
		}
		Matcher e = EXPIRED.matcher(text);
		if (e.find()) {
			Type t = typeOf(e.group(1));
			if (t == null) return;
			Long end = cfg.boosterTimerEnds.get(t.name());
			if (end != null && end > System.currentTimeMillis()) {
				cfg.boosterTimerEnds.put(t.name(), System.currentTimeMillis());
				if (t == Type.CHEST) cfg.boosterEnd = System.currentTimeMillis();
				cfg.save();
			}
		}
	}

	public static long remainingMs(Type t) {
		Long end = BlazeConfig.get().boosterTimerEnds.get(t.name());
		return end == null ? 0 : Math.max(0, end - System.currentTimeMillis());
	}

	public static String by(Type t) {
		return BlazeConfig.get().boosterTimerBy.getOrDefault(t.name(), "?");
	}

	public static List<Type> active() {
		List<Type> l = new ArrayList<>();
		for (Type t : Type.values()) if (remainingMs(t) > 0) l.add(t);
		return l;
	}

	public static String mmss(long ms) {
		long s = (ms + 999) / 1000;
		if (s >= 3600) return String.format("%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60);
		return String.format("%02d:%02d", s / 60, s % 60);
	}

	/** Welche Booster laut Tab-Liste („Aktuell sind folgende Booster aktiv: Minen, Angeln“) laufen. */
	public static List<Type> fromTabFooter(String footer) {
		List<Type> l = new ArrayList<>();
		if (footer == null) return l;
		String s = ChatFormatting.stripFormatting(footer);
		int i = s == null ? -1 : s.indexOf("Booster aktiv");
		if (i < 0) return l;
		String rest = s.substring(i + "Booster aktiv".length()).replace(":", " ");
		for (String part : rest.split("[,\\n]")) {
			Type t = typeOf(part.trim());
			if (t != null && !l.contains(t)) l.add(t);
		}
		return l;
	}
}
