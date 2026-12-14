package de.blazetracker;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * Waypoints/Kisten-Spots teilen: als Code „LQWP1:…“ (Deflate + Base64, passt in Discord) oder als JSON-Datei.
 * Beim Import wird nur gelesen und geprüft – es wird nichts ausgeführt.
 */
public final class WaypointShare {
	public static final String PREFIX = "LQWP1:";
	/** Paket mit den Waypoints aller Welten (zum festen Einbauen in den Mod). */
	public static final String BUNDLE_PREFIX = "LQWB1:";
	/** Höchstens so viele Welten in einem Paket. */
	public static final int MAX_WORLDS = 64;
	/** Höchstens 64 KB Code aus der Zwischenablage. */
	public static final int MAX_CODE_CHARS = 64 * 1024;
	/** Dateien dürfen größer sein (lesbares JSON mit Einrückung). */
	public static final int MAX_FILE_CHARS = 1024 * 1024;
	public static final int MAX_WAYPOINTS = 500;
	public static final int MAX_NAME = 32;
	public static final int MAX_XZ = 30_000_000, MIN_Y = -64, MAX_Y = 320;
	private static final int MAX_INFLATED = 2 * 1024 * 1024;
	private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
	private static final Gson PRETTY = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();
	private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

	private WaypointShare() {}

	/** Verständliche Fehlermeldung statt Absturz. */
	public static final class ShareException extends Exception {
		public ShareException(String message) {
			super(message);
		}
	}

	public enum Scope {
		ALL("Alle"), CHECKED("Nur angehakte"), ROUTE("Nur Route");
		public final String label;
		Scope(String label) { this.label = label; }
	}

	// ------------------------------------------------------------------ Format

	public static final class Wp {
		public String name;
		public int x, y, z;
		public Integer color;
		public Boolean hidden;
		public Boolean nametag;
	}

	public static final class Rt {
		public String name;
		public List<int[]> points;
	}

	public static final class Payload {
		public int v = 1;
		public String type = "waypoints";
		public String server;
		public String world;
		public List<Wp> waypoints = new ArrayList<>();
		public List<Rt> routes = new ArrayList<>();
	}

	/** Waypoints aller Welten: je Welt ein {@link Payload}. */
	public static final class Bundle {
		public int v = 1;
		public String type = "waypoint-bundle";
		public List<Payload> worlds = new ArrayList<>();

		public int count() {
			int n = 0;
			for (Payload p : worlds) n += p.waypoints.size();
			return n;
		}
	}

	/** Alle Waypoints aller Welten mit ihren eigenen Routen, Welten in der Reihenfolge des ersten Waypoints. */
	public static Bundle buildAll(BlazeConfig cfg) {
		java.util.LinkedHashMap<String, List<BlazeConfig.Waypoint>> byWorld = new java.util.LinkedHashMap<>();
		for (BlazeConfig.Waypoint w : cfg.waypoints) {
			if (w == null || w.world == null) continue;
			byWorld.computeIfAbsent(w.world, k -> new ArrayList<>()).add(w);
		}
		Bundle b = new Bundle();
		for (var e : byWorld.entrySet()) b.worlds.add(build(e.getKey(), e.getValue(), cfg.routeOrder.get(e.getKey())));
		return b;
	}

	public static String toBundleCode(Bundle b) {
		return BUNDLE_PREFIX + deflate(GSON.toJson(b));
	}

	public static String toJson(Bundle b) {
		return PRETTY.toJson(b);
	}

	/** Paket lesen: „LQWB1:…“ oder JSON (Paket oder einzelne Welt). Jede Welt wird wie ein normaler Import geprüft. */
	public static Bundle parseBundle(String text, int maxChars) throws ShareException {
		String t = text == null ? "" : text.strip();
		if (t.isEmpty()) throw new ShareException("Paket ist leer");
		if (t.length() > maxChars) throw new ShareException("Paket zu groß");
		if (t.startsWith(PREFIX)) {
			Bundle b = new Bundle();
			b.worlds.add(parse(t, maxChars));
			return b;
		}
		String json = t.startsWith(BUNDLE_PREFIX) ? inflate(t.substring(BUNDLE_PREFIX.length())) : t;
		com.google.gson.JsonObject o;
		try {
			o = GSON.fromJson(json, com.google.gson.JsonObject.class);
		} catch (RuntimeException e) {
			throw new ShareException("Paket ist beschädigt (kein gültiges JSON)");
		}
		if (o == null) throw new ShareException("Paket ist leer");
		if (o.has("type") && "waypoints".equals(o.get("type").getAsString())) {
			Bundle b = new Bundle();
			b.worlds.add(parse(json, maxChars));
			return b;
		}
		Bundle raw;
		try {
			raw = GSON.fromJson(o, Bundle.class);
		} catch (RuntimeException e) {
			throw new ShareException("Paket ist beschädigt");
		}
		if (!"waypoint-bundle".equals(raw.type)) throw new ShareException("Falscher Typ – erwartet ein Waypoint-Paket");
		if (raw.v > 1) throw new ShareException("Paket von einer neueren Lenzo-QOL-Version");
		if (raw.worlds == null) raw.worlds = new ArrayList<>();
		raw.worlds.removeIf(java.util.Objects::isNull);
		if (raw.worlds.size() > MAX_WORLDS) throw new ShareException("Zu viele Welten im Paket");
		Bundle b = new Bundle();
		for (Payload p : raw.worlds) {
			if (p.waypoints == null || p.waypoints.isEmpty()) continue;
			b.worlds.add(parse(GSON.toJson(p), Integer.MAX_VALUE));
		}
		return b;
	}

	/** Welt-Schlüssel „server|dimension“ eines Imports. */
	public static String worldKeyOf(Payload p) {
		return Waypoints.normalizeServer(p.server == null ? "" : p.server) + "|" + (p.world == null ? "" : p.world);
	}

	/** Baut den Export. {@code route} = Reihenfolge als x,y,z (darf null sein). */
	public static Payload build(String worldKey, List<BlazeConfig.Waypoint> pts, List<int[]> route) {
		Payload p = new Payload();
		int i = worldKey.indexOf('|');
		p.server = i < 0 ? worldKey : worldKey.substring(0, i);
		p.world = i < 0 ? "" : worldKey.substring(i + 1);
		Set<Long> included = new HashSet<>();
		for (BlazeConfig.Waypoint w : pts) {
			Wp o = new Wp();
			o.name = w.name;
			o.x = w.x; o.y = w.y; o.z = w.z;
			o.color = w.color;
			o.hidden = !w.visible;
			o.nametag = w.showLabel;
			p.waypoints.add(o);
			included.add(pack(w.x, w.y, w.z));
		}
		if (route != null) {
			List<int[]> r = new ArrayList<>();
			for (int[] c : route) if (c != null && c.length >= 3 && included.contains(pack(c[0], c[1], c[2]))) r.add(new int[]{c[0], c[1], c[2]});
			if (r.size() >= 2) {
				Rt rt = new Rt();
				rt.name = "Route";
				rt.points = r;
				p.routes.add(rt);
			}
		}
		return p;
	}

	private static long pack(int x, int y, int z) {
		return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
	}

	public static String toJson(Payload p) {
		return PRETTY.toJson(p);
	}

	public static String toCode(Payload p) {
		return PREFIX + deflate(GSON.toJson(p));
	}

	static String deflate(String json) {
		Deflater d = new Deflater(Deflater.BEST_COMPRESSION);
		d.setInput(json.getBytes(StandardCharsets.UTF_8));
		d.finish();
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		byte[] buf = new byte[4096];
		while (!d.finished()) out.write(buf, 0, d.deflate(buf));
		d.end();
		return Base64.getEncoder().encodeToString(out.toByteArray());
	}

	static String inflate(String base64) throws ShareException {
		byte[] raw;
		try {
			raw = Base64.getDecoder().decode(base64.replaceAll("\\s+", ""));
		} catch (IllegalArgumentException e) {
			throw new ShareException("Code ist beschädigt (ungültige Zeichen) – bitte komplett kopieren");
		}
		Inflater inf = new Inflater();
		try {
			inf.setInput(raw);
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			byte[] buf = new byte[4096];
			while (!inf.finished()) {
				int n = inf.inflate(buf);
				if (n == 0 && (inf.needsInput() || inf.needsDictionary())) throw new ShareException("Code ist unvollständig – bitte komplett kopieren");
				out.write(buf, 0, n);
				if (out.size() > MAX_INFLATED) throw new ShareException("Code zu groß");
			}
			return out.toString(StandardCharsets.UTF_8);
		} catch (DataFormatException e) {
			throw new ShareException("Code ist beschädigt – bitte komplett kopieren");
		} finally {
			inf.end();
		}
	}

	/** Liest einen Code („LQWP1:…“) oder reines JSON. */
	public static Payload parse(String text, int maxChars) throws ShareException {
		String t = text == null ? "" : text.strip();
		if (t.isEmpty()) throw new ShareException("Zwischenablage ist leer");
		if (t.length() > maxChars) throw new ShareException("Code zu groß (max. " + (maxChars / 1024) + " KB)");
		String json;
		if (t.startsWith(PREFIX)) json = inflate(t.substring(PREFIX.length()));
		else if (t.startsWith("{")) json = t;
		else if (t.startsWith(Profiles.PREFIX)) throw new ShareException("Das ist ein Einstellungs-Profil – bitte im Tab PROFILE importieren");
		else if (t.startsWith(BUNDLE_PREFIX)) throw new ShareException("Das ist ein Paket mit allen Welten – das wird fest in den Mod eingebaut");
		else if (t.startsWith("LQWP")) throw new ShareException("Code von einer neueren Lenzo-QOL-Version – bitte Mod aktualisieren");
		else throw new ShareException("Kein Waypoint-Code (muss mit " + PREFIX + " beginnen)");
		Payload p;
		try {
			p = GSON.fromJson(json, Payload.class);
		} catch (RuntimeException e) {
			throw new ShareException("Code ist beschädigt (kein gültiges JSON)");
		}
		if (p == null) throw new ShareException("Code ist leer");
		if ("waypoint-bundle".equals(p.type)) throw new ShareException("Das ist ein Paket mit allen Welten – das wird fest in den Mod eingebaut");
		if (!"waypoints".equals(p.type)) throw new ShareException("Falscher Code-Typ – erwartet Waypoints");
		if (p.v > 1) throw new ShareException("Code von einer neueren Lenzo-QOL-Version – bitte Mod aktualisieren");
		if (p.waypoints == null) p.waypoints = new ArrayList<>();
		p.waypoints.removeIf(java.util.Objects::isNull);
		if (p.waypoints.isEmpty()) throw new ShareException("Keine Waypoints im Code");
		if (p.waypoints.size() > MAX_WAYPOINTS) throw new ShareException("Zu viele Waypoints (" + p.waypoints.size() + ", max. " + MAX_WAYPOINTS + ")");
		if (p.routes == null) p.routes = new ArrayList<>();
		return p;
	}

	/** Name säubern: §-Codes und Steuerzeichen weg, auf 32 Zeichen kürzen. */
	public static String cleanName(String s) {
		if (s == null) return "Kiste";
		String t = s.replaceAll("§.?", "").replaceAll("\\p{Cntrl}", "").strip();
		if (t.codePointCount(0, t.length()) > MAX_NAME) t = t.substring(0, t.offsetByCodePoints(0, MAX_NAME)).strip();
		return t.isEmpty() ? "Kiste" : t;
	}

	public static boolean validPos(int x, int y, int z) {
		return Math.abs((long) x) <= MAX_XZ && Math.abs((long) z) <= MAX_XZ && y >= MIN_Y && y <= MAX_Y;
	}

	// ------------------------------------------------------------------ Vorschau

	public static final class Preview {
		public final Payload payload;
		public final String targetWorld;
		/** Alle gültigen, im Code nicht doppelten Waypoints (Welt = Ziel-Welt). */
		public final List<BlazeConfig.Waypoint> all = new ArrayList<>();
		/** Davon schon vorhanden (gleiche Koordinate ±1 Block) – werden beim Hinzufügen übersprungen. */
		public final List<BlazeConfig.Waypoint> dupes = new ArrayList<>();
		public int invalid, internalDupes;
		public List<int[]> route;
		public boolean otherWorld;

		Preview(Payload payload, String targetWorld) {
			this.payload = payload;
			this.targetWorld = targetWorld;
		}

		public int newCount() {
			return all.size() - dupes.size();
		}

		public String source() {
			return (payload.server == null ? "?" : payload.server) + " · " + (payload.world == null ? "?" : payload.world);
		}
	}

	static boolean near(BlazeConfig.Waypoint a, int x, int y, int z) {
		return Math.abs(a.x - x) <= 1 && Math.abs(a.y - y) <= 1 && Math.abs(a.z - z) <= 1;
	}

	/** Prüft den Import gegen die vorhandenen Waypoints der Ziel-Welt. */
	public static Preview preview(Payload p, List<BlazeConfig.Waypoint> existing, String targetWorld) {
		Preview pv = new Preview(p, targetWorld);
		pv.otherWorld = !worldKeyOf(p).equals(targetWorld);
		for (Wp o : p.waypoints) {
			if (!validPos(o.x, o.y, o.z)) { pv.invalid++; continue; }
			boolean dupInCode = false;
			for (BlazeConfig.Waypoint w : pv.all) if (near(w, o.x, o.y, o.z)) { dupInCode = true; break; }
			if (dupInCode) { pv.internalDupes++; continue; }
			BlazeConfig.Waypoint w = new BlazeConfig.Waypoint();
			w.name = cleanName(o.name);
			w.world = targetWorld;
			w.x = o.x; w.y = o.y; w.z = o.z;
			w.color = o.color == null ? 0xFFAA00 : (o.color & 0xFFFFFF);
			w.visible = o.hidden == null || !o.hidden;
			w.showLabel = o.nametag == null || o.nametag;
			pv.all.add(w);
			for (BlazeConfig.Waypoint e : existing) if (near(e, o.x, o.y, o.z)) { pv.dupes.add(w); break; }
		}
		for (Rt r : p.routes) {
			if (r == null || r.points == null) continue;
			List<int[]> pts = new ArrayList<>();
			for (int[] c : r.points) {
				if (c == null || c.length < 3 || !validPos(c[0], c[1], c[2])) continue;
				if (pts.size() >= MAX_WAYPOINTS) break;
				pts.add(new int[]{c[0], c[1], c[2]});
			}
			if (pts.size() >= 2) { pv.route = pts; break; }
		}
		return pv;
	}

	// ------------------------------------------------------------------ Übernehmen

	/** Neue Waypoints dazu (Duplikate übersprungen). Route nur, wenn es noch keine eigene gibt. */
	public static int add(BlazeConfig cfg, Preview pv) {
		int n = 0;
		for (BlazeConfig.Waypoint w : pv.all) {
			if (pv.dupes.contains(w)) continue;
			cfg.waypoints.add(w);
			n++;
		}
		List<int[]> own = cfg.routeOrder.get(pv.targetWorld);
		if (pv.route != null && (own == null || own.size() < 2)) cfg.routeOrder.put(pv.targetWorld, pv.route);
		cfg.save();
		WaypointRoute.restart();
		return n;
	}

	/** Alle Waypoints der Ziel-Welt ersetzen (vorher Backup der alten). Rückgabe: Backup-Datei oder null. */
	public static Path replaceAll(BlazeConfig cfg, Preview pv) throws IOException {
		List<BlazeConfig.Waypoint> old = new ArrayList<>();
		for (BlazeConfig.Waypoint w : cfg.waypoints) if (pv.targetWorld.equals(w.world)) old.add(w);
		Path backup = null;
		if (!old.isEmpty()) {
			backup = writeFile(build(pv.targetWorld, old, cfg.routeOrder.get(pv.targetWorld)), "backup-waypoints");
		}
		cfg.waypoints.removeIf(w -> pv.targetWorld.equals(w.world));
		cfg.waypoints.addAll(pv.all);
		if (pv.route != null) cfg.routeOrder.put(pv.targetWorld, pv.route);
		else cfg.routeOrder.remove(pv.targetWorld);
		cfg.save();
		WaypointRoute.restart();
		return backup;
	}

	// ------------------------------------------------------------------ Dateien

	public static Path exportDir() {
		return FabricLoader.getInstance().getConfigDir().resolve("lenzoqol").resolve("exports");
	}

	/** Speichert als lesbares JSON: exports/&lt;prefix&gt;-&lt;server-welt&gt;-&lt;datum&gt;.json */
	public static Path writeFile(Payload p, String prefix) throws IOException {
		Path dir = exportDir();
		Files.createDirectories(dir);
		String name = (p.server + "-" + p.world.replaceFirst("^minecraft:", "")).replaceAll("[^A-Za-z0-9._-]+", "_");
		if (name.length() > 60) name = name.substring(0, 60);
		Path f = dir.resolve(prefix + "-" + name + "-" + LocalDateTime.now().format(FILE_DATE) + ".json");
		Files.writeString(f, toJson(p), StandardCharsets.UTF_8);
		return f;
	}

	/** Speichert ein Paket aller Welten als lesbares JSON: exports/alle-waypoints-&lt;datum&gt;.json */
	public static Path writeBundleFile(Bundle b) throws IOException {
		Path dir = exportDir();
		Files.createDirectories(dir);
		Path f = dir.resolve("alle-waypoints-" + LocalDateTime.now().format(FILE_DATE) + ".json");
		Files.writeString(f, toJson(b), StandardCharsets.UTF_8);
		return f;
	}

	/** JSON-Dateien im Exports-Ordner, neueste zuerst. */
	public static List<Path> files() {
		List<Path> out = new ArrayList<>();
		Path dir = exportDir();
		if (!Files.isDirectory(dir)) return out;
		try (Stream<Path> s = Files.list(dir)) {
			s.filter(f -> f.getFileName().toString().endsWith(".json") && Files.isRegularFile(f)).forEach(out::add);
		} catch (IOException ignored) {
		}
		out.sort((a, b) -> Long.compare(modified(b), modified(a)));
		return out.size() > 100 ? out.subList(0, 100) : out;
	}

	static long modified(Path f) {
		try {
			return Files.getLastModifiedTime(f).toMillis();
		} catch (IOException e) {
			return 0;
		}
	}

	public static Payload readFile(Path f) throws ShareException {
		try {
			if (Files.size(f) > MAX_FILE_CHARS * 4L) throw new ShareException("Datei zu groß");
			return parse(Files.readString(f, StandardCharsets.UTF_8), MAX_FILE_CHARS);
		} catch (IOException e) {
			throw new ShareException("Datei nicht lesbar: " + f.getFileName());
		}
	}
}
