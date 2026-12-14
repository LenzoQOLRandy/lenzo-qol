package de.blazetracker.discord;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 3.3: Selbsttest ohne Spiel für die Discord-Booster-Meldung und die Erinnerung:
 * Erkennung (inkl. Fake-Zeilen), doppelte Meldungen und Mindestabstand, Webhook-JSON, URL-Prüfung, Senden an
 * einen lokalen Fake-Server (204, 429 mit Wiederholung, 401, Zeitüberschreitung), keine URL in Log/Fehlertexten,
 * Datei {@code discord.json} getrennt, Erinnerungs-Uhr.
 * Start: {@code ./gradlew selbsttestDiscord}
 */
public final class DiscordSelfTest {
	private static int checks;
	private static final List<String> FAILED = new ArrayList<>();

	/** Geheimer Teil der Test-URL – darf nirgends in Ausgaben oder Fehlertexten auftauchen. */
	static final String SECRET = "AbC_def-123SECRETtokenXYZ987";
	static final String URL = "https://discord.com/api/webhooks/123456789012345678/" + SECRET;

	static void check(boolean ok, String what) {
		checks++;
		REAL_OUT.println((ok ? "ok   " : "FEHLER: ") + what);
		if (!ok) FAILED.add(what);
	}

	static final PrintStream REAL_OUT = System.out;
	/** Alles, was während des Tests auf die Konsole/ins Log geht. */
	static final ByteArrayOutputStream CAPTURED = new ByteArrayOutputStream();

	public static void main(String[] args) throws Exception {
		// Konsole mitschneiden (Logger schreiben dorthin), Ausgaben trotzdem zeigen
		PrintStream tee = new PrintStream(new OutputStream() {
			@Override
			public void write(int b) {
				synchronized (CAPTURED) {
					CAPTURED.write(b);
				}
			}
		}, true, StandardCharsets.UTF_8);
		System.setOut(tee);
		System.setErr(tee);
		var vo = Class.forName("de.blazetracker.BlazeConfig").getDeclaredField("versionOverride");
		vo.setAccessible(true);
		vo.set(null, "3.3.0");
		Path dir = Files.createTempDirectory("lenzo-qol-discord");
		HttpServer server = null;
		try {
			detection();
			gate();
			urls();
			payload();
			server = fakeServer();
			sending(server, dir);
			settingsFile(dir);
			reminder();
			String all;
			synchronized (CAPTURED) {
				all = CAPTURED.toString(StandardCharsets.UTF_8);
			}
			check(!all.contains(SECRET), "Die Webhook-URL (geheimer Teil) steht in keiner Konsolen-/Log-Ausgabe");
		} finally {
			if (server != null) server.stop(0);
			try (var s = Files.walk(dir)) {
				s.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
			}
		}
		REAL_OUT.println();
		REAL_OUT.println(checks + " Prüfungen");
		if (FAILED.isEmpty()) {
			REAL_OUT.println("ALLE TESTS OK");
		} else {
			REAL_OUT.println("FEHLGESCHLAGEN: " + FAILED.size());
			for (String f : FAILED) REAL_OUT.println("  - " + f);
			System.exit(1);
		}
		System.exit(0);
	}

	// ------------------------------------------------------------------ Erkennung

	static void detection() {
		REAL_OUT.println("== Booster-Zeilen erkennen");
		var d = BoosterAlert.detect("Booster » Lenzo_99 hat einen Doppel-XP Booster aktiviert! (30 Min)");
		check(d != null && d.kind() == BoosterAlert.Kind.XP && d.player().equals("Lenzo_99") && d.minutes() == 30,
				"„Booster » Lenzo_99 hat einen Doppel-XP Booster aktiviert! (30 Min)“ → Doppel-XP, Lenzo_99, 30 Min");
		var f = BoosterAlert.detect("Booster » Steve hat einen Doppel-Angel-Booster aktiviert!");
		check(f != null && f.kind() == BoosterAlert.Kind.FISHING && f.minutes() == 0, "Doppel-Angel-Booster ohne Dauer");
		var m = BoosterAlert.detect("Booster >> Alex hat einen 2x Mining Booster aktiviert!");
		check(m != null && m.kind() == BoosterAlert.Kind.MINE, "„Booster >>“ und „2x Mining Booster“");
		var i = BoosterAlert.detect("  Booster » Notch hat Doppel-Island aktiviert!");
		check(i != null && i.kind() == BoosterAlert.Kind.ISLAND, "Ohne Artikel, Leerzeichen davor: Doppel-Island");
		var c = BoosterAlert.detect("Booster » Notch hat einen Chest-Booster aktiviert!");
		check(c != null && c.kind() == BoosterAlert.Kind.CHEST, "Chest-Booster wird erkannt (Standard aber aus)");

		// Fake-Zeilen: Spieler schreibt den Text in den Chat → Name/Rang steht davor
		check(BoosterAlert.detect("[Spieler] Troll » Booster » X_Y hat einen Doppel-XP Booster aktiviert!") == null,
				"Fake: „[Spieler] Troll » Booster » …“ → nichts");
		check(BoosterAlert.detect("Troll: Booster » Abc hat einen Doppel-XP Booster aktiviert!") == null, "Fake: „Troll: Booster » …“ → nichts");
		check(BoosterAlert.detect("Booster » Abc hat gesagt: Lenzo hat einen Doppel-XP Booster aktiviert!") == null,
				"Muster muss direkt nach „Booster »“ kommen");
		check(BoosterAlert.detect("Booster » Abc hat einen Mega-Kuchen aktiviert!") == null, "Unbekannte Booster-Art → nichts");
		check(BoosterAlert.detect("Booster » Der Doppel-XP Booster ist abgelaufen.") == null, "„abgelaufen“ → nichts");
		check(BoosterAlert.detect("Booster » " + "a".repeat(400)) == null, "Sehr lange Zeile → nichts");
		check(DiscordAlerts.check("[VIP] Troll » Booster » Abc hat einen Doppel-XP Booster aktiviert!").startsWith("✖ Nicht erkannt: Die Zeile muss"),
				"„Zeile prüfen“ erklärt die Fake-Zeile");
	}

	// ------------------------------------------------------------------ doppelt / Mindestabstand

	static DiscordSettings on() {
		DiscordSettings s = new DiscordSettings();
		s.setUrl(URL);
		s.enabled = true;
		return s;
	}

	static void gate() {
		REAL_OUT.println("== Doppelte Meldungen und Mindestabstand");
		var g = new BoosterAlert.Gate();
		var s = on();
		var xp = BoosterAlert.detect("Booster » Lenzo hat einen Doppel-XP Booster aktiviert!");
		var xp2 = BoosterAlert.detect("Booster » Steve hat einen Doppel-XP Booster aktiviert!");
		var mine = BoosterAlert.detect("Booster » Steve hat einen Doppel-Mining Booster aktiviert!");
		long t = 1_000_000_000L;
		check(g.decide(xp, s, t) == BoosterAlert.Decision.SEND, "Erste Zeile → senden");
		check(g.decide(xp, s, t + 10_000) == BoosterAlert.Decision.DUPLICATE, "Dieselbe Zeile nach 10 s → doppelt");
		check(g.decide(xp2, s, t + 30_000) == BoosterAlert.Decision.COOLDOWN, "Anderer Spieler, gleiche Art nach 30 s → Mindestabstand (2 Min)");
		check(g.decide(mine, s, t + 31_000) == BoosterAlert.Decision.SEND, "Andere Art → senden");
		check(g.decide(xp2, s, t + 125_000) == BoosterAlert.Decision.SEND, "Nach 2 Min wieder senden");
		s.cooldownMinutes = 0;
		var g2 = new BoosterAlert.Gate();
		g2.decide(xp, s, t);
		check(g2.decide(xp2, s, t + 1_000) == BoosterAlert.Decision.SEND, "Mindestabstand 0 → jeder Spieler sofort");
		check(g2.decide(xp2, s, t + 59_000) == BoosterAlert.Decision.DUPLICATE && g2.decide(xp2, s, t + 61_500) == BoosterAlert.Decision.SEND,
				"Gleiche Zeile: 60 s gesperrt, danach wieder");
		var off = on();
		off.enabled = false;
		check(new BoosterAlert.Gate().decide(xp, off, t) == BoosterAlert.Decision.MODULE_OFF, "Modul aus → nichts");
		var chest = BoosterAlert.detect("Booster » Notch hat einen Chest-Booster aktiviert!");
		check(new BoosterAlert.Gate().decide(chest, on(), t) == BoosterAlert.Decision.KIND_OFF, "Chest-Booster standardmäßig aus");
		var noUrl = new DiscordSettings();
		noUrl.enabled = true;
		check(new BoosterAlert.Gate().decide(xp, noUrl, t) == BoosterAlert.Decision.NO_URL, "Ohne URL → nichts");
		var inv = on();
		inv.invalid = true;
		check(new BoosterAlert.Gate().decide(xp, inv, t) == BoosterAlert.Decision.INVALID, "Webhook ungültig → pausiert");
		var fresh = new DiscordSettings();
		check(!fresh.enabled && fresh.webhookUrl.isEmpty(), "Standard: aus und ohne URL");
	}

	// ------------------------------------------------------------------ URL

	static void urls() {
		REAL_OUT.println("== Webhook-URL prüfen");
		check(URL.equals(BoosterAlert.normalizeUrl(URL)), "Gültige URL");
		check(URL.equals(BoosterAlert.normalizeUrl("  " + URL + "/?wait=true#x ")), "Leerzeichen, „?…“, „#…“ und „/“ am Ende werden entfernt");
		check(BoosterAlert.normalizeUrl("https://discordapp.com/api/webhooks/1/abc") != null
				&& BoosterAlert.normalizeUrl("https://ptb.discord.com/api/webhooks/1/abc") != null, "discordapp.com und ptb. erlaubt");
		check(BoosterAlert.normalizeUrl("http://discord.com/api/webhooks/1/abc") == null, "Kein http");
		check(BoosterAlert.normalizeUrl("https://evil.com/api/webhooks/1/abc") == null
				&& BoosterAlert.normalizeUrl("https://discord.com.evil.com/api/webhooks/1/abc") == null
				&& BoosterAlert.normalizeUrl("https://evil.com/?https://discord.com/api/webhooks/1/abc") == null, "Fremde Hosts abgelehnt");
		check(BoosterAlert.normalizeUrl("https://discord.com/api/webhooks/abc/def") == null, "ID muss eine Zahl sein");
		check(BoosterAlert.normalizeUrl("https://user@discord.com/api/webhooks/1/abc") == null, "Kein Benutzer-Teil");
		check(BoosterAlert.normalizeUrl(URL + "x".repeat(200)) == null, "Höchstens 200 Zeichen");
		String masked = BoosterAlert.mask(URL);
		check(masked.equals("https://discord.com/api/webhooks/1234…/••••••") && !masked.contains(SECRET), "Verdeckt: " + masked);
	}

	// ------------------------------------------------------------------ JSON

	static void payload() {
		REAL_OUT.println("== Nachricht an Discord");
		var d = BoosterAlert.detect("Booster » Lenzo_99 hat einen Doppel-XP Booster aktiviert! (30 Min)");
		long now = 1_765_000_000_000L;
		JsonObject o = JsonParser.parseString(BoosterAlert.payload(d, new BoosterAlert.Options(true, true), now)).getAsJsonObject();
		check("Lenzo".equals(o.get("username").getAsString()), "Absender „Lenzo“");
		check(o.get("content").getAsString().equals("@everyone **Doppel-XP-Booster** ist jetzt aktiv!"), "content mit @everyone: " + o.get("content"));
		JsonArray parse = o.getAsJsonObject("allowed_mentions").getAsJsonArray("parse");
		check(parse.size() == 1 && "everyone".equals(parse.get(0).getAsString()), "allowed_mentions erlaubt nur @everyone");
		JsonObject e = o.getAsJsonArray("embeds").get(0).getAsJsonObject();
		long end = now / 1000 + 30 * 60;
		check(e.get("description").getAsString().equals("Aktiviert von **Lenzo\\_99** · 30 Min · endet <t:" + end + ":t> (<t:" + end + ":R>)"),
				"Embed: " + e.get("description").getAsString());
		check(e.get("color").getAsInt() == BoosterAlert.Kind.XP.color && e.has("timestamp")
				&& e.getAsJsonObject("footer").get("text").getAsString().equals("Lenzo QOL · RandyMC.de"), "Embed-Farbe, Zeit, Fußzeile");
		JsonObject quiet = JsonParser.parseString(BoosterAlert.payload(d, new BoosterAlert.Options(false, false), now)).getAsJsonObject();
		check(!quiet.get("content").getAsString().contains("@") && quiet.getAsJsonObject("allowed_mentions").getAsJsonArray("parse").isEmpty()
				&& !quiet.toString().contains("Lenzo_99") && !quiet.toString().contains("Lenzo\\\\_99"), "Ohne Ping und ohne Namen");
		check(BoosterAlert.escape("@here *fett*", 40).equals("@​here \\*fett\\*"), "Erwähnungen und Markdown entschärft");
		JsonObject t = JsonParser.parseString(BoosterAlert.testPayload()).getAsJsonObject();
		check(t.get("content").getAsString().startsWith("Test von Lenzo QOL") && !t.toString().contains("@everyone")
				&& t.getAsJsonObject("allowed_mentions").getAsJsonArray("parse").isEmpty(), "Testnachricht ohne @everyone");
		String all = o.toString();
		check(!all.matches("(?s).*\\d+\\.\\d+\\.\\d+\\.\\d+.*") && !all.toLowerCase().contains("coord") && !all.contains("inventar"),
				"Keine IP, keine Koordinaten, kein Inventar im JSON");
	}

	// ------------------------------------------------------------------ Fake-Server

	record Req(String path, String body, String userAgent, String contentType) {}

	static final List<Req> REQUESTS = Collections.synchronizedList(new ArrayList<>());
	static volatile int rateLimitedOnce;

	static HttpServer fakeServer() throws IOException {
		HttpServer s = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		s.createContext("/", ex -> {
			String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
			String p = ex.getRequestURI().getPath();
			REQUESTS.add(new Req(p, body, ex.getRequestHeaders().getFirst("User-Agent"), ex.getRequestHeaders().getFirst("Content-Type")));
			int code;
			String resp = "";
			switch (p) {
				case "/ok" -> code = 204;
				case "/limit-once" -> {
					if (rateLimitedOnce++ == 0) {
						code = 429;
						resp = "{\"message\":\"You are being rate limited.\",\"retry_after\":0.3,\"global\":false}";
					} else code = 204;
				}
				case "/limit-always" -> {
					code = 429;
					resp = "{\"retry_after\":0.2}";
				}
				case "/gone" -> {
					code = 404;
					resp = "{\"message\":\"Unknown Webhook\",\"code\":10015}";
				}
				case "/unauth" -> code = 401;
				case "/slow" -> {
					try {
						Thread.sleep(2500);
					} catch (InterruptedException ignored) {
					}
					code = 204;
				}
				default -> code = 500;
			}
			byte[] b = resp.getBytes(StandardCharsets.UTF_8);
			ex.sendResponseHeaders(code, code == 204 || b.length == 0 ? -1 : b.length);
			if (b.length > 0 && code != 204) ex.getResponseBody().write(b);
			ex.close();
		});
		s.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());   // „/slow“ darf andere nicht blockieren
		s.start();
		return s;
	}

	static WebhookSender.Result send(WebhookSender w, String json) throws InterruptedException {
		AtomicReference<WebhookSender.Result> r = new AtomicReference<>();
		CountDownLatch l = new CountDownLatch(1);
		w.submit(URL, json, res -> {
			r.set(res);
			l.countDown();
		});
		l.await(15, TimeUnit.SECONDS);
		return r.get();
	}

	static void sending(HttpServer server, Path dir) throws Exception {
		REAL_OUT.println("== Senden an einen lokalen Test-Webhook");
		String base = "http://127.0.0.1:" + server.getAddress().getPort();
		WebhookSender.timeout = Duration.ofSeconds(1);
		WebhookSender w = new WebhookSender("3.3.0");
		String json = BoosterAlert.testPayload();

		WebhookSender.testTarget = URI.create(base + "/ok");
		WebhookSender.Result ok = send(w, json);
		Req last = REQUESTS.getLast();
		check(ok != null && ok.ok() && ok.code() == 204, "204 → gesendet ✔");
		check(last.body().equals(json) && "LenzoQOL/3.3.0".equals(last.userAgent()) && last.contentType().startsWith("application/json"),
				"POST mit JSON und User-Agent LenzoQOL/3.3.0");

		WebhookSender.testTarget = URI.create(base + "/limit-once");
		int before = REQUESTS.size();
		long t0 = System.nanoTime();
		WebhookSender.Result lim = send(w, json);
		long ms = (System.nanoTime() - t0) / 1_000_000;
		check(lim != null && lim.ok() && REQUESTS.size() - before == 2 && ms >= 250, "429 → wartet retry_after (0,3 s, hier " + ms + " ms) und sendet einmal neu");

		WebhookSender.testTarget = URI.create(base + "/limit-always");
		before = REQUESTS.size();
		WebhookSender.Result lim2 = send(w, json);
		check(lim2 != null && lim2.outcome() == WebhookSender.Outcome.RATE_LIMITED && REQUESTS.size() - before == 2,
				"Zweimal 429 → aufgegeben nach genau einer Wiederholung");

		WebhookSender.testTarget = URI.create(base + "/gone");
		WebhookSender.Result gone = send(w, json);
		check(gone != null && gone.outcome() == WebhookSender.Outcome.INVALID && gone.text().equals("Fehler 404: Webhook ungültig oder gelöscht"),
				"404 → „Fehler 404: Webhook ungültig oder gelöscht“");
		WebhookSender.testTarget = URI.create(base + "/unauth");
		WebhookSender.Result un = send(w, json);
		check(un != null && un.outcome() == WebhookSender.Outcome.INVALID && un.code() == 401, "401 → ungültig");

		WebhookSender.testTarget = URI.create(base + "/slow");
		WebhookSender.Result slow = send(w, json);
		check(slow != null && slow.outcome() == WebhookSender.Outcome.TIMEOUT, "Keine Antwort → Zeitüberschreitung");

		WebhookSender.testTarget = URI.create("http://127.0.0.1:1/nix");
		WebhookSender.Result down = send(w, json);
		check(down != null && down.outcome() == WebhookSender.Outcome.NO_CONNECTION, "Nicht erreichbar → „Kein Internet / Discord nicht erreichbar“");

		WebhookSender.testTarget = URI.create(base + "/ok");
		AtomicReference<WebhookSender.Result> bad = new AtomicReference<>();
		w.submit("https://evil.com/api/webhooks/1/abc", json, bad::set);
		check(bad.get() != null && bad.get().outcome() == WebhookSender.Outcome.BAD_URL, "Fremde URL wird gar nicht erst gesendet");

		for (WebhookSender.Result r : new WebhookSender.Result[]{ok, lim, lim2, gone, un, slow, down, bad.get()}) {
			if (r != null && (r.text().contains(SECRET) || r.text().contains("discord.com/api"))) {
				check(false, "Fehlertext enthält die URL: " + r.text());
			}
		}
		check(true, "Kein Ergebnis-/Fehlertext enthält die URL");

		// Ganzer Weg im Spiel: Systemzeile → genau eine Anfrage; Spieler-Fake → keine
		REAL_OUT.println("== Systemzeile → Discord (wie im Spiel)");
		DiscordAlerts.useFile(dir.resolve("lenzoqol").resolve("discord.json"));
		DiscordAlerts.setUrl(URL);
		DiscordAlerts.settings().enabled = true;
		DiscordAlerts.anyServer = true;
		final int before2 = REQUESTS.size();
		int sub = DiscordAlerts.submitted;
		String line = "Booster » Lenzo hat einen Doppel-XP Booster aktiviert! (30 Min)";
		DiscordAlerts.handle(BoosterAlert.detect(line), line, System.currentTimeMillis(), true);
		DiscordAlerts.handle(BoosterAlert.detect(line), line, System.currentTimeMillis(), true);
		waitFor(() -> REQUESTS.size() > before2);
		Thread.sleep(300);
		check(DiscordAlerts.submitted - sub == 1 && REQUESTS.size() - before2 == 1, "Zweimal dieselbe Zeile → genau 1 Anfrage");
		String body = REQUESTS.getLast().body();
		check(body.contains("@everyone **Doppel-XP-Booster** ist jetzt aktiv!") && body.contains("\"username\":\"Lenzo\""), "Inhalt: @everyone Doppel-XP");
		var h = DiscordAlerts.history();
		waitFor(() -> DiscordAlerts.history().get(1).ok);
		check(h.size() == 2 && DiscordAlerts.history().get(1).ok && DiscordAlerts.history().get(0).result.equals("übersprungen: doppelt"),
				"Verlauf: gesendet ✔ und „übersprungen: doppelt“");
		check(DiscordAlerts.lastSent().startsWith("Zuletzt gesendet: ") && DiscordAlerts.lastSent().endsWith("Doppel-XP-Booster ✔"),
				DiscordAlerts.lastSent());
		var notRandy = DiscordAlerts.handle(BoosterAlert.detect("Booster » Abc hat einen Doppel-Angel Booster aktiviert!"),
				"Booster » Abc hat einen Doppel-Angel Booster aktiviert!", System.currentTimeMillis(), false);
		check(notRandy.result.equals("übersprungen: nicht auf RandyMC") && DiscordAlerts.submitted - sub == 1, "Nicht auf RandyMC → nichts");
		for (int i = 0; i < 12; i++) {
			String l = "Booster » Spieler" + i + " hat einen Doppel-Island Booster aktiviert!";
			DiscordAlerts.handle(BoosterAlert.detect(l), l, System.currentTimeMillis(), true);
		}
		check(DiscordAlerts.history().size() == DiscordAlerts.HISTORY_MAX, "Verlauf hält die letzten 10");
		DiscordAlerts.anyServer = false;

		// 404 im Spiel → pausiert
		WebhookSender.testTarget = URI.create(base + "/gone");
		DiscordAlerts.useFile(dir.resolve("lenzoqol2").resolve("discord.json"));
		DiscordAlerts.setUrl(URL);
		DiscordAlerts.settings().enabled = true;
		DiscordAlerts.sendTest();
		waitFor(() -> DiscordAlerts.settings().invalid);
		check(DiscordAlerts.settings().invalid && DiscordAlerts.testStatus().contains("404"), "„Test senden“ mit gelöschtem Webhook → ungültig, pausiert");
		var d = BoosterAlert.detect("Booster » Lenzo hat einen Doppel-Mining Booster aktiviert!");
		check(DiscordAlerts.handle(d, "x", System.currentTimeMillis(), true).result.equals("übersprungen: Webhook ungültig"), "Danach wird nichts mehr gesendet");
		DiscordAlerts.setUrl(URL.replace("123456789012345678", "999"));
		check(!DiscordAlerts.settings().invalid, "Neue URL eingefügt → wieder bereit");
		WebhookSender.testTarget = null;
	}

	static void waitFor(java.util.function.BooleanSupplier c) throws InterruptedException {
		for (int i = 0; i < 100 && !c.getAsBoolean(); i++) Thread.sleep(50);
	}

	// ------------------------------------------------------------------ Datei

	static void settingsFile(Path dir) throws Exception {
		REAL_OUT.println("== discord.json");
		Path f = dir.resolve("lenzoqol").resolve("discord.json");
		DiscordAlerts.useFile(f);
		DiscordAlerts.setUrl(URL);
		DiscordAlerts.settings().enabled = true;
		DiscordAlerts.save();
		check(Files.exists(f) && Files.readString(f).contains(SECRET), "URL liegt in config/lenzoqol/discord.json");
		try {
			var perms = Files.getPosixFilePermissions(f);
			check(perms.equals(java.nio.file.attribute.PosixFilePermissions.fromString("rw-------")), "Nur für den eigenen Benutzer lesbar (rw-------)");
		} catch (UnsupportedOperationException e) {
			check(true, "Dateirechte (kein POSIX-System)");
		}
		DiscordAlerts.useFile(f);
		check(DiscordAlerts.settings().enabled && URL.equals(DiscordAlerts.settings().webhookUrl), "Nach Neustart wieder geladen");
		Files.writeString(f, "{kaputt");
		DiscordAlerts.useFile(f);
		check(!DiscordAlerts.settings().enabled && DiscordAlerts.settings().webhookUrl.isEmpty(), "Kaputte Datei → Standard (aus)");
		DiscordSettings s = new DiscordSettings();
		s.setUrl("https://evil.com/api/webhooks/1/abc");
		s.enabled = true;
		s.sanitize();
		check(!s.enabled, "Ungültige URL → Modul bleibt aus");
	}

	// ------------------------------------------------------------------ Erinnerung

	static void reminder() {
		REAL_OUT.println("== Discord-Erinnerung (Uhr)");
		var t = new DiscordReminder.Timer();
		long now = 0;
		int shown = 0;
		// 29 Min spielen → nichts, bei 30 Min → Zeile
		for (int i = 0; i < 29 * 60 * 20; i++) if (t.tick(now += 50, true, false, 30)) shown++;
		check(shown == 0, "Nach 29 Min noch keine Zeile");
		for (int i = 0; i < 60 * 20 + 1; i++) if (t.tick(now += 50, true, false, 30)) shown++;
		check(shown == 1, "Nach 30 Min genau eine Zeile");
		// Hauptmenü zählt nicht
		var t2 = new DiscordReminder.Timer();
		now = 0;
		shown = 0;
		for (int i = 0; i < 40 * 60 * 20; i++) if (t2.tick(now += 50, false, false, 30)) shown++;
		check(shown == 0 && t2.playedMs() == 0, "Ohne Welt läuft die Zeit nicht");
		// Menü offen → wartet, höchstens 5 Min
		var t3 = new DiscordReminder.Timer();
		now = 0;
		for (int i = 0; i < 30 * 60 * 20; i++) t3.tick(now += 50, true, false, 30);
		check(!t3.tick(now += 50, true, true, 30) && t3.due(), "Fällig nach 30 Min, aber gerade ist eine Kiste offen");
		boolean early = false;
		for (int i = 0; i < 60 * 20; i++) early |= t3.tick(now += 50, true, true, 30);
		check(!early, "Kiste offen → Zeile wartet");
		boolean later = t3.tick(now += 50, true, false, 30);
		check(later, "Kiste zu → Zeile kommt");
		var t4 = new DiscordReminder.Timer();
		now = 0;
		for (int i = 0; i < 30 * 60 * 20; i++) t4.tick(now += 50, true, false, 30);
		int waited = 0;
		boolean forced = false;
		while (!forced && waited < 7 * 60 * 20) {
			forced = t4.tick(now += 50, true, true, 30);
			waited++;
		}
		check(forced && Math.abs(waited * 50 - DiscordReminder.MAX_WAIT_MS) <= 100, "Menü bleibt offen → nach 5 Min trotzdem (" + waited * 50 / 1000 + " s)");
		// Uhr-Sprung (Hänger, PC im Standby) zählt höchstens 5 s
		var t5 = new DiscordReminder.Timer();
		t5.tick(0, true, false, 30);
		t5.tick(3_600_000, true, false, 30);
		check(t5.playedMs() == 5_000 && !t5.due(), "Uhr-Sprung von 1 h zählt nur 5 s");
		check(DiscordReminder.safeLink("https://discord.gg/RandyMC").equals("https://discord.gg/RandyMC")
				&& DiscordReminder.safeLink("javascript:alert(1)").equals(DiscordReminder.DEFAULT_LINK)
				&& DiscordReminder.safeLink("http://x.de").equals(DiscordReminder.DEFAULT_LINK)
				&& DiscordReminder.safeLink("file:///etc/passwd").equals(DiscordReminder.DEFAULT_LINK), "Nur https-Links");
	}
}
