package de.blazetracker;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Erkennt Chat-Nachrichten wie „Booster » 0Lenzo0 hat den Chest Booster aktiviert!“. */
public final class BoosterTracker {
	/** Spielername (3–16 Zeichen) + „hat den … aktiviert“. */
	static final Pattern PATTERN = Pattern.compile("([A-Za-z0-9_]{3,16}) hat den (.+?) aktiviert");

	private BoosterTracker() {}

	/** Alle Booster-Nachrichten werden in {@link BoosterTimers} ausgewertet (Chest-Booster füllt auch diese Anzeige). */
	public static void onMessage(Component message) {
		BoosterTimers.onMessage(message);
	}

	/** {Name, Booster-Art} oder null. */
	static String[] parse(String text) {
		if (!text.contains("Booster")) return null;
		Matcher m = PATTERN.matcher(text);
		if (!m.find()) return null;
		String type = m.group(2).replaceAll("[^\\p{L}\\p{N} ]", "").trim();
		return new String[]{m.group(1), type};
	}

	/** Verbleibende Millisekunden (0, wenn abgelaufen). */
	public static long remainingMs() {
		return Math.max(0, BlazeConfig.get().boosterEnd - System.currentTimeMillis());
	}

	public static boolean active() {
		return remainingMs() > 0;
	}

	public static boolean seen() {
		return BlazeConfig.get().boosterEnd > 0;
	}
}
