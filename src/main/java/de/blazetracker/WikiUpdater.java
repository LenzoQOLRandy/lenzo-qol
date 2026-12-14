package de.blazetracker;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * „Rezepte aus dem Wiki aktualisieren“: lädt für jedes Item mit Rezept die Seite
 * https://randymc.de/wiki/items/&lt;id&gt;.md und vergleicht „## Rezept“ mit den eingebauten Daten.
 * Nur bei Abweichung wird zusätzlich die normale Seite geladen, um das Werkbank-Raster zu lesen.
 * Ergebnis: config/lenzoqol/wiki/recipes.json – wird von {@link WikiData} vor den eingebauten Daten benutzt.
 */
public final class WikiUpdater {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String BASE = "https://randymc.de/wiki/items/";
	private static final Pattern NEED = Pattern.compile("-\\s*(\\d+)×\\s*\\[[^\\]]*\\]\\((\\S+?)\\)");
	private static final Pattern SLOT = Pattern.compile(
			"<span class=\"wiki-hover\"><a class=\"wiki-gui-slot\"[^>]*href=\"/wiki/items/([^\"]+)\"[^>]*>(.*?)</a></span>"
					+ "|<span class=\"wiki-hover\"><span class=\"wiki-gui-slot\"[^>]*>(.*?)</span></span>"
					+ "|<span class=\"wiki-gui-slot\"[^>]*>(<span class=\"gui-item-icon\">)?", Pattern.DOTALL);
	private static final Pattern AMOUNT = Pattern.compile("gui-item-amount\">(\\d+)<");

	private static volatile boolean running;
	private static volatile String status = "";

	private WikiUpdater() {}

	public static Path file() {
		return UserPack.root().resolve("wiki").resolve("recipes.json");
	}

	/** Zuletzt geladene enchants.md (Texte und Chancen) oder null. */
	public static Path enchantsFile() {
		return UserPack.root().resolve("wiki").resolve("enchants.md");
	}

	static String enchantsMd() {
		try {
			return Files.exists(enchantsFile()) ? Files.readString(enchantsFile(), StandardCharsets.UTF_8) : null;
		} catch (Exception e) {
			return null;
		}
	}

	public static boolean running() {
		return running;
	}

	public static String status() {
		return status;
	}

	public static void start(Minecraft mc) {
		if (running) return;
		running = true;
		status = "Lade Wiki-Daten …";
		Thread t = new Thread(() -> {
			try {
				status = run();
			} catch (Exception e) {
				status = "Fehler: " + e.getMessage();
				BlazeTrackerClient.LOGGER.warn("Wiki-Update fehlgeschlagen", e);
			} finally {
				running = false;
				mc.execute(() -> { WikiData.reloadDetails(); WikiData.reloadEnchants(); });
			}
		}, "Lenzo-Wiki-Update");
		t.setDaemon(true);
		t.start();
	}

	private static String get(HttpClient http, String url) throws Exception {
		HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30))
				.header("User-Agent", "lenzo-qol-mod/" + BlazeConfig.modVersion()).GET().build(), HttpResponse.BodyHandlers.ofString());
		if (r.statusCode() == 404) return null;
		if (r.statusCode() != 200) throw new IllegalStateException("HTTP " + r.statusCode());
		return r.body();
	}

	/** „## Rezept“-Liste einer .md-Seite, leer wenn kein Rezept. */
	static Map<String, Integer> parseNeeds(String md) {
		Map<String, Integer> m = new LinkedHashMap<>();
		int i = md.indexOf("## Rezept");
		if (i < 0) return m;
		int end = md.indexOf("\n## ", i + 5);
		String sec = md.substring(i, end < 0 ? md.length() : end);
		Matcher mm = NEED.matcher(sec);
		while (mm.find()) {
			String href = mm.group(2);
			String id = href.substring(href.lastIndexOf("/items/") + 7).replaceAll("\\)$", "");
			m.merge(id, Integer.parseInt(mm.group(1)), Integer::sum);
		}
		return m;
	}

	/** Raster (45 Zellen) aus der HTML-Seite, oder null. Zellen wie in details.json: [id, material, model, amount, deco]. */
	static JsonArray parseGrid(String html, WikiData.Recipe old) {
		html = resolveStreaming(html);
		int i = html.indexOf("<div class=\"wiki-gui-board\">");
		if (i < 0) return null;
		String b = html.substring(i);
		int depth = 0, end = -1;
		Matcher dm = Pattern.compile("<(/?)div\\b").matcher(b);
		while (dm.find()) {
			depth += dm.group(1).isEmpty() ? 1 : -1;
			if (depth == 0) { end = dm.end(); break; }
		}
		if (end > 0) b = b.substring(0, end);
		JsonArray cells = new JsonArray();
		Matcher m = SLOT.matcher(b);
		int k = 0;
		while (m.find()) {
			if (m.group(1) != null) {
				String id = m.group(1).replace("&amp;", "&");
				Matcher am = AMOUNT.matcher(m.group(2));
				WikiData.WikiItem w = WikiData.item(id);
				JsonArray c = new JsonArray();
				c.add(id);
				c.add(w != null ? w.material : "barrier");
				c.add(w != null && w.model != null ? w.model : "");
				c.add(am.find() ? Integer.parseInt(am.group(1)) : 1);
				c.add(0);
				cells.add(c);
			} else if (m.group(3) != null || m.group(4) != null) {
				// Deko-Glas: Material von der alten Zelle übernehmen, sonst graues Glas
				WikiData.Cell oc = old != null && old.cells != null && k < old.cells.length ? old.cells[k] : null;
				JsonArray c = new JsonArray();
				c.add("");
				c.add(oc != null && oc.deco ? oc.material : "gray_stained_glass_pane");
				c.add("");
				c.add(1);
				c.add(1);
				cells.add(c);
			} else {
				cells.add(com.google.gson.JsonNull.INSTANCE);
			}
			k++;
		}
		return cells.size() == 45 ? cells : null;
	}

	private static final Pattern SEGMENT = Pattern.compile("<div hidden id=\"S:([0-9a-f]+)\">");
	private static final Pattern TEMPLATE = Pattern.compile("<template id=\"P:([0-9a-f]+)\"></template>");

	/**
	 * Die Wiki-Seiten kommen gestreamt: Teile des Rasters stehen als &lt;template id="P:x"&gt; im HTML und ihr Inhalt
	 * weiter unten in &lt;div hidden id="S:x"&gt;. Hier werden die Platzhalter durch den Inhalt ersetzt.
	 */
	static String resolveStreaming(String html) {
		Map<String, String> segs = new java.util.HashMap<>();
		Matcher m = SEGMENT.matcher(html);
		Matcher dm = Pattern.compile("<(/?)div\\b").matcher(html);
		while (m.find()) {
			int start = m.end(), depth = 1;
			dm.region(start, html.length());
			while (dm.find()) {
				depth += dm.group(1).isEmpty() ? 1 : -1;
				if (depth == 0) { segs.put(m.group(1), html.substring(start, dm.start())); break; }
			}
		}
		if (segs.isEmpty()) return html;
		return fill(html, segs, 0);
	}

	private static String fill(String s, Map<String, String> segs, int depth) {
		if (depth > 20 || s.indexOf("<template id=\"P:") < 0) return s;
		Matcher t = TEMPLATE.matcher(s);
		StringBuilder sb = new StringBuilder();
		while (t.find()) t.appendReplacement(sb, Matcher.quoteReplacement(fill(segs.getOrDefault(t.group(1), ""), segs, depth + 1)));
		t.appendTail(sb);
		return sb.toString();
	}

	/** enchants.md laden und speichern; Rückgabe: Anzahl gelesener Enchants (0 = nicht erreichbar/kaputt). */
	private static int updateEnchants(HttpClient http) {
		try {
			String md = get(http, "https://randymc.de/wiki/enchants.md");
			if (md == null) return 0;
			int n = EnchantWiki.parseMd(md).size();
			if (n < 10) return 0;
			Files.createDirectories(enchantsFile().getParent());
			Files.writeString(enchantsFile(), md, StandardCharsets.UTF_8);
			return n;
		} catch (Exception e) {
			BlazeTrackerClient.LOGGER.warn("Enchants aus dem Wiki nicht ladbar", e);
			return 0;
		}
	}

	private static String run() throws Exception {
		HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NORMAL).build();
		int enchants = updateEnchants(http);
		String ench = enchants > 0 ? " · " + enchants + " Enchants geladen" : "";
		List<String> ids = WikiData.recipeIds();
		JsonObject out = new JsonObject();
		AtomicInteger done = new AtomicInteger(), changed = new AtomicInteger(), failed = new AtomicInteger();
		ExecutorService pool = Executors.newFixedThreadPool(3);
		List<Future<?>> fs = new ArrayList<>();
		for (String id : ids) {
			fs.add(pool.submit(() -> {
				try {
					String md = get(http, BASE + URLEncoder.encode(id, StandardCharsets.UTF_8).replace("+", "%20") + ".md");
					if (md == null) return;                         // keine Wiki-Seite: eingebaute Daten behalten
					Map<String, Integer> needs = parseNeeds(md);
					if (needs.isEmpty()) return;
					WikiData.Recipe cur = WikiData.bundledRecipe(id);
					Map<String, Integer> mine = new LinkedHashMap<>();
					if (cur != null) for (int k = 0; k < cur.needIds.size(); k++) mine.put(cur.needIds.get(k), cur.needQty.get(k));
					if (needs.equals(mine)) return;
					JsonObject e = new JsonObject();
					JsonArray na = new JsonArray();
					for (var en : needs.entrySet()) { JsonArray p = new JsonArray(); p.add(en.getKey()); p.add(en.getValue()); na.add(p); }
					e.add("needs", na);
					String html = get(http, BASE + URLEncoder.encode(id, StandardCharsets.UTF_8).replace("+", "%20"));
					JsonArray grid = html == null ? null : parseGrid(html, cur);
					if (grid != null) e.add("cells", grid);
					synchronized (out) { out.add(id, e); }
					changed.incrementAndGet();
				} catch (Exception ex) {
					failed.incrementAndGet();
				} finally {
					status = "Lade Rezepte aus dem Wiki … " + done.incrementAndGet() + "/" + ids.size();
				}
			}));
		}
		for (Future<?> f : fs) f.get();
		pool.shutdown();
		if (failed.get() == ids.size()) return "Wiki nicht erreichbar – eingebaute Daten bleiben.";
		Files.createDirectories(file().getParent());
		JsonObject root = new JsonObject();
		root.addProperty("updated", System.currentTimeMillis());
		root.add("recipes", out);
		Files.writeString(file(), GSON.toJson(root), StandardCharsets.UTF_8);
		return (changed.get() == 0
				? "Alle " + ids.size() + " Rezepte sind aktuell." + (failed.get() > 0 ? " (" + failed.get() + " nicht erreichbar)" : "")
				: changed.get() + " Rezepte aktualisiert." + (failed.get() > 0 ? " (" + failed.get() + " nicht erreichbar)" : "")) + ench;
	}

	/** Gespeicherte Aktualisierungen lesen (id → {needs, cells?}). */
	static JsonObject overrides() {
		try {
			if (!Files.exists(file())) return null;
			JsonObject root = JsonParser.parseString(Files.readString(file(), StandardCharsets.UTF_8)).getAsJsonObject();
			return root.has("recipes") ? root.getAsJsonObject("recipes") : null;
		} catch (Exception e) {
			BlazeTrackerClient.LOGGER.warn("Wiki-Rezepte aus der Config nicht lesbar", e);
			return null;
		}
	}
}
