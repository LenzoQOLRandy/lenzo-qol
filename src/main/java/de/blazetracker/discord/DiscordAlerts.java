package de.blazetracker.discord;

import de.blazetracker.BlazeConfig;
import de.blazetracker.BlazeTrackerClient;
import de.blazetracker.Waypoints;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Locale;

/**
 * 3.3: Discord-Booster-Meldung im Spiel. Liest nur Systemzeilen vom Server (nie Spieler-Chat, nie Actionbar),
 * nur auf RandyMC, und schickt erkannte Doppel-Booster als „Lenzo“ mit @everyone an den eingetragenen Webhook.
 * Netzwerk läuft im {@link WebhookSender} (Hintergrund-Thread), der Render-Thread wartet nie.
 */
public final class DiscordAlerts {
	private DiscordAlerts() {}

	private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm", Locale.GERMANY);
	private static final BoosterAlert.Gate GATE = new BoosterAlert.Gate();
	private static WebhookSender sender;
	private static DiscordSettings settings;
	private static Path file;

	/** Nur für den Client-Test: auch im Einzelspieler auswerten. */
	static boolean anyServer;

	/** Ein Eintrag im Verlauf (die letzten 10 erkannten Booster-Zeilen). */
	public static final class Entry {
		public final String time, kind, line;
		public volatile String result;
		public volatile boolean ok;

		Entry(String time, String kind, String line, String result) {
			this.time = time;
			this.kind = kind;
			this.line = line;
			this.result = result;
		}
	}

	private static final ArrayDeque<Entry> HISTORY = new ArrayDeque<>();
	public static final int HISTORY_MAX = 10;

	/** „Zuletzt gesendet: 14:05 Uhr – Doppel-XP-Booster ✔“ (leer, solange nichts gesendet wurde). */
	private static volatile String lastSent = "";
	/** Ergebnis von „Test senden“ (leer = noch nicht getestet). */
	private static volatile String testStatus = "";
	private static volatile boolean testOk;
	/** Lokale Chat-Zeile „Webhook ungültig“ nur einmal je ungültiger URL. */
	private static boolean invalidNoticeShown;
	/** Anzahl gestellter Versand-Aufträge (für Tests). */
	static volatile int submitted;

	// ------------------------------------------------------------------ Einstellungen

	public static synchronized DiscordSettings settings() {
		if (settings == null) {
			file = BlazeConfig.file().resolveSibling("lenzoqol").resolve("discord.json");
			settings = DiscordSettings.load(file);
		}
		return settings;
	}

	public static synchronized void save() {
		settings();
		try {
			settings.save(file);
		} catch (IOException e) {
			BlazeTrackerClient.LOGGER.warn("Discord-Einstellungen konnten nicht gespeichert werden ({})", e.getClass().getSimpleName());
		}
	}

	/** Nur für Tests: andere Datei. */
	static synchronized void useFile(Path p) {
		file = p;
		settings = DiscordSettings.load(p);
		GATE.reset();
		synchronized (HISTORY) {
			HISTORY.clear();
		}
		lastSent = "";
		testStatus = "";
		invalidNoticeShown = false;
	}

	private static synchronized WebhookSender sender() {
		if (sender == null) sender = new WebhookSender(BlazeConfig.modVersion());
		return sender;
	}

	// ------------------------------------------------------------------ Chat

	/** Aus {@code ClientReceiveMessageEvents.GAME}: nur Systemzeilen vom Server. */
	public static void onGameMessage(Component message, boolean overlay) {
		if (overlay || message == null) return;
		String plain = ChatFormatting.stripFormatting(message.getString());
		if (plain == null || plain.indexOf("Booster") < 0) return;
		BoosterAlert.Detection d = BoosterAlert.detect(plain);
		if (d == null) return;
		handle(d, plain, System.currentTimeMillis(), onRandy());
	}

	/** Entscheiden, im Verlauf merken und ggf. senden. */
	static Entry handle(BoosterAlert.Detection d, String plain, long now, boolean randy) {
		DiscordSettings s = settings();
		String result;
		BoosterAlert.Decision dec = null;
		if (!randy) result = "übersprungen: nicht auf RandyMC";
		else {
			dec = GATE.decide(d, s, now);
			result = dec.text;
		}
		Entry e = new Entry(LocalTime.now().format(HM), d.kind().label, plain.length() > 140 ? plain.substring(0, 140) + "…" : plain, result);
		synchronized (HISTORY) {
			HISTORY.addFirst(e);
			while (HISTORY.size() > HISTORY_MAX) HISTORY.removeLast();
		}
		if (dec == BoosterAlert.Decision.SEND) {
			String json = BoosterAlert.payload(d, new BoosterAlert.Options(s.ping, s.sendPlayer), now);
			submitted++;
			sender().submit(s.webhookUrl, json, r -> onResult(e, d.kind().label, r));
		}
		return e;
	}

	private static void onResult(Entry e, String label, WebhookSender.Result r) {
		e.result = r.text();
		e.ok = r.ok();
		if (r.ok()) {
			lastSent = "Zuletzt gesendet: " + LocalTime.now().format(HM) + " Uhr – " + label + " ✔";
		} else if (r.outcome() == WebhookSender.Outcome.INVALID) {
			markInvalid();
		}
	}

	/** 401/404: Modul pausiert, Menü zeigt rot „Webhook ungültig“, einmal eine lokale Chat-Zeile. */
	private static void markInvalid() {
		DiscordSettings s = settings();
		s.invalid = true;
		save();
		if (invalidNoticeShown) return;
		invalidNoticeShown = true;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) return;
		mc.execute(() -> {
			if (mc.player == null) return;
			mc.gui.hud.getChat().addClientSystemMessage(Component.literal("[Lenzo] ").withStyle(ChatFormatting.GOLD)
					.append(Component.literal("Discord-Webhook ungültig – Menü (K) › Discord › Booster-Meldung: neue URL einfügen.")
							.withStyle(ChatFormatting.RED)));
		});
	}

	static boolean onRandy() {
		if (anyServer) return true;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.getCurrentServer() == null || mc.hasSingleplayerServer()) return false;
		String k = Waypoints.serverKey();
		return k.equals("randymc.de") || k.endsWith(".randymc.de");
	}

	// ------------------------------------------------------------------ Menü

	/** Neue URL eingefügt/gelöscht. */
	public static void setUrl(String raw) {
		DiscordSettings s = settings();
		String before = s.webhookUrl;
		s.setUrl(raw);
		if (!s.webhookUrl.equals(before)) {
			invalidNoticeShown = false;
			testStatus = "";
		}
		save();
	}

	/** „Test senden“ – nur auf ausdrücklichen Klick, ohne @everyone. */
	public static void sendTest() {
		DiscordSettings s = settings();
		if (BoosterAlert.normalizeUrl(s.webhookUrl) == null) {
			testStatus = "✖ keine gültige Discord-Webhook-URL";
			testOk = false;
			return;
		}
		testStatus = "Wird gesendet …";
		testOk = true;
		sender().submit(s.webhookUrl, BoosterAlert.testPayload(), r -> {
			testOk = r.ok();
			testStatus = r.ok() ? "Test gesendet ✔ – schau in deinen Discord-Kanal" : r.text();
			if (r.ok() && s.invalid) {
				s.invalid = false;
				save();
			}
			if (r.outcome() == WebhookSender.Outcome.INVALID) markInvalid();
		});
	}

	public static String testStatus() {
		return testStatus;
	}

	public static boolean testOk() {
		return testOk;
	}

	public static String lastSent() {
		return lastSent;
	}

	public static List<Entry> history() {
		synchronized (HISTORY) {
			return new ArrayList<>(HISTORY);
		}
	}

	/** „Zeile prüfen“: zeigt, ob und als was eine eingefügte Chat-Zeile erkannt würde. Sendet nichts. */
	public static String check(String line) {
		if (line == null || line.isBlank()) return "";
		String plain = ChatFormatting.stripFormatting(line.strip());
		BoosterAlert.Detection d = BoosterAlert.detect(plain);
		if (d == null) {
			if (!BoosterAlert.PREFIX.matcher(plain).lookingAt()) return "✖ Nicht erkannt: Die Zeile muss mit „Booster »“ beginnen.";
			return "✖ Nicht erkannt: Nach „Booster »“ fehlt „Name hat … aktiviert“ mit XP, Angel, Mining oder Island.";
		}
		String s = "✔ Erkannt: " + d.kind().label + " (von " + d.player() + (d.minutes() > 0 ? ", " + d.minutes() + " Min" : "") + ")";
		if (!settings().kindOn(d.kind())) s += " – diese Art ist aus";
		return s;
	}
}
