package de.blazetracker.discord;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 3.3: Sendet Nachrichten an einen Discord-Webhook – in <b>einem</b> Hintergrund-Thread (Daemon), nie im
 * Render-Thread. Warteschlange mit höchstens 5 Nachrichten (ist sie voll, fällt die älteste weg).
 * <ul>
 *   <li>200/204: OK.</li>
 *   <li>429: {@code retry_after} lesen, höchstens 30 s warten und <b>einmal</b> neu senden.</li>
 *   <li>401/404: Webhook ungültig oder gelöscht.</li>
 *   <li>Keine Verbindung / Zeitüberschreitung: Fehler, kein Endlos-Wiederholen.</li>
 * </ul>
 * Die URL steht nie im Log und nie in einer Fehlermeldung.
 */
public final class WebhookSender {
	public enum Outcome { OK, INVALID, RATE_LIMITED, HTTP_ERROR, NO_CONNECTION, TIMEOUT, DROPPED, BAD_URL }

	/** Ergebnis eines Versands; {@code text} ist für Menü und Verlauf gedacht (ohne URL). */
	public record Result(Outcome outcome, int code, String text) {
		public boolean ok() {
			return outcome == Outcome.OK;
		}
	}

	private record Job(String url, String json, Consumer<Result> done) {}

	public static final int MAX_QUEUE = 5;
	static final long MAX_RETRY_WAIT_MS = 30_000L;
	/** Zeitlimit je Versuch (Tests setzen es kürzer). */
	static volatile Duration timeout = Duration.ofSeconds(10);

	/** Nur für Tests (package-private): Ziel statt der echten Webhook-URL, z. B. ein lokaler Fake-Server. */
	static volatile URI testTarget;

	private final String userAgent;
	private final ArrayDeque<Job> queue = new ArrayDeque<>();
	private HttpClient client;
	private Thread worker;
	private volatile boolean busy;

	public WebhookSender(String version) {
		this.userAgent = "LenzoQOL/" + (version == null || version.isBlank() ? "3.3.0" : version);
	}

	/** Nachricht einreihen. {@code done} wird im Hintergrund-Thread aufgerufen. */
	public void submit(String rawUrl, String json, Consumer<Result> done) {
		Consumer<Result> cb = done == null ? r -> {} : done;
		String url = BoosterAlert.normalizeUrl(rawUrl);
		if (url == null) {
			cb.accept(new Result(Outcome.BAD_URL, 0, "keine gültige Discord-Webhook-URL"));
			return;
		}
		Job dropped = null;
		synchronized (queue) {
			if (queue.size() >= MAX_QUEUE) dropped = queue.pollFirst();
			queue.addLast(new Job(url, json, cb));
			ensureWorker();
			queue.notifyAll();
		}
		if (dropped != null) dropped.done().accept(new Result(Outcome.DROPPED, 0, "übersprungen: Warteschlange voll"));
	}

	/** Wartende + gerade gesendete Nachrichten. */
	public int pending() {
		synchronized (queue) {
			return queue.size() + (busy ? 1 : 0);
		}
	}

	private void ensureWorker() {
		if (worker != null && worker.isAlive()) return;
		worker = new Thread(this::loop, "Lenzo-QOL-Discord");
		worker.setDaemon(true);
		worker.start();
	}

	private void loop() {
		while (true) {
			Job j;
			synchronized (queue) {
				while (queue.isEmpty()) {
					try {
						queue.wait();
					} catch (InterruptedException e) {
						return;
					}
				}
				j = queue.pollFirst();
				busy = true;
			}
			Result r;
			try {
				r = deliver(j.url(), j.json());
			} catch (RuntimeException e) {
				r = new Result(Outcome.HTTP_ERROR, 0, "Fehler beim Senden");
			}
			busy = false;
			try {
				j.done().accept(r);
			} catch (RuntimeException ignored) {
				// Anzeige-Fehler dürfen den Versand-Thread nicht beenden
			}
		}
	}

	/** Senden mit einer Wiederholung nach 429. */
	Result deliver(String url, String json) {
		Attempt a = attempt(url, json);
		if (a.result != null) return a.result;
		long wait = Math.min(Math.max(a.retryAfterMs, 250L), MAX_RETRY_WAIT_MS);
		try {
			Thread.sleep(wait);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return new Result(Outcome.RATE_LIMITED, 429, "Discord-Limit – nicht gesendet");
		}
		Attempt b = attempt(url, json);
		if (b.result != null) return b.result;
		return new Result(Outcome.RATE_LIMITED, 429, "Discord-Limit – nicht gesendet");
	}

	/** Ein Versuch; {@code result == null} heißt 429 mit {@code retryAfterMs}. */
	private record Attempt(Result result, long retryAfterMs) {}

	private Attempt attempt(String url, String json) {
		URI target = testTarget != null ? testTarget : URI.create(url);
		HttpRequest req = HttpRequest.newBuilder(target)
				.timeout(timeout)
				.header("Content-Type", "application/json")
				.header("User-Agent", userAgent)
				.POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
				.build();
		HttpResponse<String> resp;
		try {
			resp = client().send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		} catch (HttpTimeoutException e) {
			return new Attempt(new Result(Outcome.TIMEOUT, 0, "Zeitüberschreitung – Discord nicht erreichbar"), 0);
		} catch (IOException e) {
			return new Attempt(new Result(Outcome.NO_CONNECTION, 0, "Kein Internet / Discord nicht erreichbar"), 0);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return new Attempt(new Result(Outcome.NO_CONNECTION, 0, "Abgebrochen"), 0);
		}
		int code = resp.statusCode();
		if (code == 200 || code == 204) return new Attempt(new Result(Outcome.OK, code, "gesendet ✔"), 0);
		if (code == 429) return new Attempt(null, retryAfterMs(resp));
		if (code == 401 || code == 404) return new Attempt(new Result(Outcome.INVALID, code, "Fehler " + code + ": Webhook ungültig oder gelöscht"), 0);
		return new Attempt(new Result(Outcome.HTTP_ERROR, code, "Fehler " + code), 0);
	}

	private static final Pattern RETRY = Pattern.compile("\"retry_after\"\\s*:\\s*([0-9]+(?:\\.[0-9]+)?)");

	/** {@code retry_after} (Sekunden) aus dem JSON, sonst aus dem Header {@code Retry-After}; Standard 1 s. */
	static long retryAfterMs(HttpResponse<String> resp) {
		String body = resp.body();
		if (body != null) {
			Matcher m = RETRY.matcher(body);
			if (m.find()) return secondsToMs(m.group(1));
		}
		return resp.headers().firstValue("Retry-After").map(WebhookSender::secondsToMs).orElse(1000L);
	}

	static long secondsToMs(String s) {
		try {
			double d = Double.parseDouble(s.strip());
			if (d < 0 || Double.isNaN(d)) return 1000L;
			return (long) Math.ceil(Math.min(d, 3600) * 1000.0);
		} catch (NumberFormatException e) {
			return 1000L;
		}
	}

	private synchronized HttpClient client() {
		if (client == null) {
			client = HttpClient.newBuilder()
					.connectTimeout(timeout)
					.followRedirects(HttpClient.Redirect.NEVER)
					.build();
		}
		return client;
	}
}
