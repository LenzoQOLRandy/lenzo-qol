package de.blazetracker;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/** Erkennt „Du hast das Kit … abgeholt“ (egal welches Kit) und startet den Kit-Timer. */
public final class KitTracker {
	static final String TRIGGER = "du hast das kit";

	private KitTracker() {}

	public static void onMessage(Component message) {
		String text = ChatFormatting.stripFormatting(message.getString());
		if (text == null) return;
		String name = parse(text);
		if (name == null) return;
		BlazeConfig cfg = BlazeConfig.get();
		cfg.kitName = name;
		cfg.kitEnd = System.currentTimeMillis() + cfg.kitSeconds * 1000L;
		cfg.save();
	}

	/** Name des Kits ("" wenn unbekannt) oder null, wenn die Nachricht nicht passt. */
	static String parse(String text) {
		String lower = text.toLowerCase(Locale.ROOT);
		int i = lower.indexOf(TRIGGER);
		if (i < 0) return null;
		String rest = text.substring(i + TRIGGER.length());
		int end = rest.toLowerCase(Locale.ROOT).indexOf("abgeholt");
		if (end >= 0) rest = rest.substring(0, end);
		return rest.replaceAll("[^\\p{L}\\p{N} ]", "").trim();
	}

	public static long remainingMs() {
		return Math.max(0, BlazeConfig.get().kitEnd - System.currentTimeMillis());
	}
}
