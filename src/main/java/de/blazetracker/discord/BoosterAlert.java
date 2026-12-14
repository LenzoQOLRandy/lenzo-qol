package de.blazetracker.discord;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import de.blazetracker.BoosterTimers;

import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 3.3: Booster-Meldung für Discord – Erkennung, Schutz vor Fake-Zeilen, doppelte Meldungen und die Nachricht.
 * Ohne Minecraft-Klassen, damit alles im Selbsttest geprüft werden kann.
 *
 * <p><b>Schutz:</b> Nur Zeilen, die nach dem Entfernen der Formatierung mit „Booster »“ <i>beginnen</i> und direkt
 * danach „Name hat … aktiviert“ enthalten. Ein Spieler, der so etwas in den Chat schreibt, erscheint als
 * „[Rang] Name » Booster » …“ und löst nichts aus. Spieler-Chat (signiert) wird gar nicht erst ausgewertet.
 */
public final class BoosterAlert {
	private BoosterAlert() {}

	/** Booster-Arten, die gemeldet werden können. */
	public enum Kind {
		XP("Doppel-XP-Booster", 0x7CFC00, BoosterTimers.Type.XP),
		FISHING("Doppel-Angel-Booster", 0x4FC3F7, BoosterTimers.Type.FISHING),
		MINE("Doppel-Mining-Booster", 0xFFAA00, BoosterTimers.Type.MINE),
		ISLAND("Doppel-Island-Booster", 0x2ECC71, BoosterTimers.Type.ISLAND),
		CHEST("Chest-Booster", 0xFF8C00, BoosterTimers.Type.CHEST);

		public final String label;
		public final int color;
		public final BoosterTimers.Type type;

		Kind(String label, int color, BoosterTimers.Type type) {
			this.label = label;
			this.color = color;
			this.type = type;
		}

		/** Standard: die vier Doppel-Booster an, der Chest-Booster aus. */
		public boolean defaultOn() {
			return this != CHEST;
		}

		static Kind of(BoosterTimers.Type t) {
			for (Kind k : values()) if (k.type == t) return k;
			return null;
		}
	}

	/** Eine erkannte Booster-Zeile; {@code minutes} = 0, wenn keine Dauer dabei stand. */
	public record Detection(Kind kind, String player, int minutes, String boosterText) {}

	/** Anfang einer echten Server-Zeile: „Booster »“ (auch „Booster >>“). */
	static final Pattern PREFIX = Pattern.compile("^\\s*Booster\\s*(?:»|>>|>)\\s*");
	/**
	 * Direkt danach: „Name hat (einen) … aktiviert! (30 Min)“. Artikel optional („hat Doppel-XP aktiviert“).
	 * Der Booster-Name darf kein „:“, „!“, „»“ und kein zweites „hat“ enthalten (sonst wäre es ein zitierter Satz).
	 */
	static final Pattern ACTIVATED = Pattern.compile(
			"([A-Za-z0-9_]{3,16}) hat (?:(?:den|einen|eine|ein|das|die|der)\\s+)?((?:(?!\\bhat\\b)[^:!»]){2,60}?) aktiviert!?(?:\\s*\\((\\d{1,4})\\s*Min)?",
			Pattern.CASE_INSENSITIVE);

	/**
	 * Erkennung auf einer Zeile <b>ohne Formatierung</b>. Liefert null, wenn die Zeile nicht mit „Booster »“
	 * beginnt, kein Aktivierungs-Muster direkt folgt oder die Art unbekannt ist.
	 */
	public static Detection detect(String plain) {
		if (plain == null || plain.length() > 300) return null;
		Matcher p = PREFIX.matcher(plain);
		if (!p.lookingAt()) return null;
		Matcher m = ACTIVATED.matcher(plain);
		m.region(p.end(), plain.length());
		if (!m.lookingAt()) return null;
		String booster = m.group(2).strip();
		Kind k = Kind.of(typeOf(booster));
		if (k == null) return null;
		int min = 0;
		if (m.group(3) != null) {
			try {
				min = Math.min(Integer.parseInt(m.group(3)), 24 * 60);
			} catch (NumberFormatException ignored) {
			}
		}
		return new Detection(k, m.group(1), min, booster);
	}

	/**
	 * Art eines Booster-Namens. Wie {@link BoosterTimers#typeOf}, dazu die Schreibweisen mit „Doppel“, „Doppelter“,
	 * „doppelt“, „2x“ und „x2“ (z. B. „Doppel-XP Booster“, „2x Mining Booster“, „Doppel-Insel-Booster“).
	 */
	static BoosterTimers.Type typeOf(String booster) {
		String s = booster.toLowerCase(Locale.ROOT)
				.replaceAll("\\b(doppelte[rsn]?|doppel|doppelt|2x|x2|2-fach|zweifach)\\b", " ")
				.replace("doppel-", " ").replace("2x-", " ").replace("-x2", " ");
		return BoosterTimers.typeOf(s);
	}

	// ------------------------------------------------------------------ doppelte Meldungen

	/** Warum eine Zeile (nicht) gesendet wird. */
	public enum Decision {
		SEND("wird gesendet"), DUPLICATE("übersprungen: doppelt"), COOLDOWN("übersprungen: Mindestabstand"),
		KIND_OFF("übersprungen: Art aus"), MODULE_OFF("übersprungen: Modul aus"), NO_URL("übersprungen: keine gültige URL"),
		INVALID("übersprungen: Webhook ungültig");

		public final String text;

		Decision(String text) {
			this.text = text;
		}
	}

	/** Gleiche Zeile (Spieler + Art) innerhalb von 60 s nur einmal; dazu ein Mindestabstand je Art. */
	public static final class Gate {
		public static final long SAME_LINE_MS = 60_000L;
		private final Map<String, Long> lastLine = new HashMap<>();
		private final Map<Kind, Long> lastSent = new HashMap<>();

		/** Entscheidet und merkt sich gesendete Zeilen (nur bei {@link Decision#SEND}). */
		public synchronized Decision decide(Detection d, DiscordSettings s, long now) {
			if (!s.enabled) return Decision.MODULE_OFF;
			if (normalizeUrl(s.webhookUrl) == null) return Decision.NO_URL;
			if (s.invalid) return Decision.INVALID;
			if (!s.kindOn(d.kind())) return Decision.KIND_OFF;
			String key = d.kind().name() + "|" + d.player().toLowerCase(Locale.ROOT);
			Long l = lastLine.get(key);
			if (l != null && now - l < SAME_LINE_MS) return Decision.DUPLICATE;
			Long t = lastSent.get(d.kind());
			if (t != null && now - t < s.cooldownMinutes * 60_000L) {
				lastLine.put(key, now);
				return Decision.COOLDOWN;
			}
			lastLine.put(key, now);
			lastSent.put(d.kind(), now);
			lastLine.values().removeIf(v -> now - v > 10 * SAME_LINE_MS);
			return Decision.SEND;
		}

		public synchronized void reset() {
			lastLine.clear();
			lastSent.clear();
		}
	}

	// ------------------------------------------------------------------ Webhook-URL

	static final Pattern WEBHOOK = Pattern.compile("^https://((ptb|canary)\\.)?discord(app)?\\.com/api/webhooks/\\d+/[\\w-]+$");

	/**
	 * Eingefügte URL säubern (Leerzeichen, Query-Teil „?…“, „#…“, Schrägstrich am Ende) und prüfen.
	 * Liefert die saubere URL oder null, wenn es keine Discord-Webhook-URL ist.
	 */
	public static String normalizeUrl(String raw) {
		if (raw == null) return null;
		String s = raw.strip().replaceAll("\\s+", "");
		int q = s.indexOf('?');
		if (q >= 0) s = s.substring(0, q);
		int h = s.indexOf('#');
		if (h >= 0) s = s.substring(0, h);
		while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
		if (s.length() > 200) return null;
		return WEBHOOK.matcher(s).matches() ? s : null;
	}

	/** Für Anzeige und Logs: „https://discord.com/api/webhooks/1234…/••••••“ (nie das Geheimnis). */
	public static String mask(String raw) {
		String u = normalizeUrl(raw);
		if (u == null) return raw == null || raw.isBlank() ? "" : "(keine gültige Webhook-URL)";
		int i = u.indexOf("/webhooks/") + "/webhooks/".length();
		int j = u.indexOf('/', i);
		String id = u.substring(i, j);
		return u.substring(0, i) + (id.length() > 4 ? id.substring(0, 4) + "…" : id) + "/••••••";
	}

	// ------------------------------------------------------------------ Nachricht

	/** Markdown-Zeichen maskieren, Erwähnungen entschärfen (unsichtbares Leerzeichen nach „@“), Länge begrenzen. */
	public static String escape(String s, int max) {
		if (s == null) return "";
		StringBuilder b = new StringBuilder(s.length() + 8);
		for (int i = 0; i < s.length() && b.length() < max; i++) {
			char c = s.charAt(i);
			if (Character.isISOControl(c)) continue;
			if ("\\*_~`|>#[]()".indexOf(c) >= 0) b.append('\\');
			b.append(c);
			if (c == '@') b.append('​');
		}
		return b.toString();
	}

	/** Optionen der Nachricht. */
	public record Options(boolean ping, boolean sendPlayer) {}

	/**
	 * JSON für den Webhook: Absender „Lenzo“, @everyone im {@code content} (nur dort pingt es),
	 * {@code allowed_mentions} erlaubt nur @everyone, dazu ein Embed mit Wer/Dauer/Ende.
	 */
	public static String payload(Detection d, Options o, long nowMs) {
		JsonObject root = new JsonObject();
		root.addProperty("username", "Lenzo");
		String head = "**" + d.kind().label + "** ist jetzt aktiv!";
		root.addProperty("content", o.ping() ? "@everyone " + head : head);
		JsonObject am = new JsonObject();
		JsonArray parse = new JsonArray();
		if (o.ping()) parse.add("everyone");
		am.add("parse", parse);
		root.add("allowed_mentions", am);

		JsonObject e = new JsonObject();
		e.addProperty("title", d.kind().label);
		StringBuilder desc = new StringBuilder();
		if (o.sendPlayer()) desc.append("Aktiviert von **").append(escape(d.player(), 40)).append("**");
		if (d.minutes() > 0) {
			long end = nowMs / 1000L + d.minutes() * 60L;
			if (!desc.isEmpty()) desc.append(" · ");
			desc.append(d.minutes()).append(" Min · endet <t:").append(end).append(":t> (<t:").append(end).append(":R>)");
		}
		if (desc.isEmpty()) desc.append("Auf RandyMC.de");
		e.addProperty("description", desc.toString());
		e.addProperty("color", d.kind().color);
		JsonObject footer = new JsonObject();
		footer.addProperty("text", "Lenzo QOL · RandyMC.de");
		e.add("footer", footer);
		e.addProperty("timestamp", Instant.ofEpochMilli(nowMs - nowMs % 1000).toString());
		JsonArray embeds = new JsonArray();
		embeds.add(e);
		root.add("embeds", embeds);
		return root.toString();
	}

	/** Testnachricht: als „Lenzo“, ohne @everyone und ohne Erwähnungen. */
	public static String testPayload() {
		JsonObject root = new JsonObject();
		root.addProperty("username", "Lenzo");
		root.addProperty("content", "Test von Lenzo QOL – die Booster-Meldung funktioniert.");
		JsonObject am = new JsonObject();
		am.add("parse", new JsonArray());
		root.add("allowed_mentions", am);
		return root.toString();
	}
}
