package de.blazetracker;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Einstellungs-Profile („LQCFG1:…“ bzw. Datei): HUD-Layout, Aussehen, Module AN/AUS, Item-Highlight-Regeln +
 * Buch-Filter, Block-Highlight-Liste. Nie dabei: Statistiken, Sessions, Case-Zähler, Team-/Gegnerlisten, Waypoints.
 */
public final class Profiles {
	public static final String PREFIX = "LQCFG1:";
	private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
	private static final Gson PRETTY = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

	public enum Section {
		HUD("HUD-Layout"), LOOK("Aussehen"), MODULES("Module AN/AUS"), HIGHLIGHT("Item-Highlight & Buch-Filter"), BLOCKS("Block-Highlight-Liste");
		public final String label;
		Section(String label) { this.label = label; }
	}

	/** Aussehen: Farben, Schrift, Waypoint-/Preis-Optik, Menü hell/dunkel. */
	static final Set<String> LOOK_FIELDS = Set.of("style", "waypointBox", "waypointLabel", "waypointLabelBg", "waypointShowDistance",
			"waypointTextScale", "waypointTextColor", "waypointDefaultColor", "blockPriceColor", "blockPriceScale", "menuLight",
			"toolLookMaterial", "toolLookItem", "toolLookServerItems", "gemScheme", "gemColor");
	/** Schalter, die Zustand sind (keine Module) – nie im Profil. */
	static final Set<String> STATE_BOOLS = Set.of("sessionPaused", "wavePaused", "skinItemsV2", "highlightRarityV2", "accentV3");
	static final List<String> HIGHLIGHT_FIELDS = List.of("highlightRules", "bookFilter");
	static final List<String> BLOCK_FIELDS = List.of("blockPrices", "blockBreakSound");

	private Profiles() {}

	private static List<Field> fields() {
		List<Field> out = new ArrayList<>();
		for (Field f : BlazeConfig.class.getDeclaredFields()) {
			int m = f.getModifiers();
			if (Modifier.isStatic(m) || Modifier.isTransient(m) || !Modifier.isPublic(m)) continue;
			out.add(f);
		}
		return out;
	}

	private static boolean isModuleBool(Field f) {
		return f.getType() == boolean.class && !LOOK_FIELDS.contains(f.getName()) && !STATE_BOOLS.contains(f.getName());
	}

	// ------------------------------------------------------------------ Erstellen

	public static JsonObject capture(BlazeConfig cfg, Set<Section> secs, String name) {
		JsonObject root = new JsonObject();
		root.addProperty("v", 1);
		root.addProperty("type", "profile");
		root.addProperty("name", name == null ? "" : name);
		JsonArray sa = new JsonArray();
		for (Section s : secs) sa.add(s.name());
		root.add("sections", sa);
		JsonObject data = new JsonObject();
		try {
			if (secs.contains(Section.HUD)) {
				JsonObject hud = new JsonObject();
				for (Field f : fields()) {
					if (f.getType() != BlazeConfig.HudPos.class) continue;
					BlazeConfig.HudPos p = (BlazeConfig.HudPos) f.get(cfg);
					if (p == null) continue;
					JsonObject o = new JsonObject();
					o.addProperty("x", p.x);
					o.addProperty("y", p.y);
					o.addProperty("scale", p.scale);
					hud.add(f.getName(), o);
				}
				data.add("hud", hud);
			}
			if (secs.contains(Section.LOOK)) {
				JsonObject look = new JsonObject();
				for (Field f : fields()) if (LOOK_FIELDS.contains(f.getName())) look.add(f.getName(), GSON.toJsonTree(f.get(cfg), f.getGenericType()));
				JsonObject styles = new JsonObject();
				for (Field f : fields()) {
					if (f.getType() != BlazeConfig.HudPos.class) continue;
					BlazeConfig.HudPos p = (BlazeConfig.HudPos) f.get(cfg);
					if (p != null) styles.add(f.getName(), p.style == null ? com.google.gson.JsonNull.INSTANCE : GSON.toJsonTree(p.style));
				}
				look.add("hudStyles", styles);
				data.add("look", look);
			}
			if (secs.contains(Section.MODULES)) {
				JsonObject mod = new JsonObject();
				for (Field f : fields()) if (isModuleBool(f)) mod.addProperty(f.getName(), f.getBoolean(cfg));
				JsonObject vis = new JsonObject();
				for (Field f : fields()) {
					if (f.getType() != BlazeConfig.HudPos.class) continue;
					BlazeConfig.HudPos p = (BlazeConfig.HudPos) f.get(cfg);
					if (p != null) vis.addProperty(f.getName(), p.visible);
				}
				mod.add("hudVisible", vis);
				mod.add("areaVisible", GSON.toJsonTree(cfg.areaVisible));
				data.add("modules", mod);
			}
			if (secs.contains(Section.HIGHLIGHT)) data.add("highlight", pick(cfg, HIGHLIGHT_FIELDS));
			if (secs.contains(Section.BLOCKS)) data.add("blocks", pick(cfg, BLOCK_FIELDS));
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
		root.add("data", data);
		return root;
	}

	private static JsonObject pick(BlazeConfig cfg, List<String> names) throws IllegalAccessException {
		JsonObject o = new JsonObject();
		for (Field f : fields()) if (names.contains(f.getName())) o.add(f.getName(), GSON.toJsonTree(f.get(cfg), f.getGenericType()));
		return o;
	}

	public static String toCode(JsonObject profile) {
		return PREFIX + WaypointShare.deflate(GSON.toJson(profile));
	}

	public static String toJson(JsonObject profile) {
		return PRETTY.toJson(profile);
	}

	// ------------------------------------------------------------------ Lesen

	public static JsonObject parse(String text, int maxChars) throws WaypointShare.ShareException {
		String t = text == null ? "" : text.strip();
		if (t.isEmpty()) throw new WaypointShare.ShareException("Zwischenablage ist leer");
		if (t.length() > maxChars) throw new WaypointShare.ShareException("Code zu groß (max. " + (maxChars / 1024) + " KB)");
		String json;
		if (t.startsWith(PREFIX)) json = WaypointShare.inflate(t.substring(PREFIX.length()));
		else if (t.startsWith("{")) json = t;
		else if (t.startsWith(WaypointShare.PREFIX)) throw new WaypointShare.ShareException("Das ist ein Waypoint-Code – bitte im Tab WAYPOINTS importieren");
		else if (t.startsWith("LQCFG")) throw new WaypointShare.ShareException("Profil von einer neueren Lenzo-QOL-Version – bitte Mod aktualisieren");
		else throw new WaypointShare.ShareException("Kein Profil-Code (muss mit " + PREFIX + " beginnen)");
		JsonObject o;
		try {
			JsonElement e = JsonParser.parseString(json);
			if (!e.isJsonObject()) throw new WaypointShare.ShareException("Profil ist beschädigt");
			o = e.getAsJsonObject();
		} catch (RuntimeException e) {
			throw new WaypointShare.ShareException("Profil ist beschädigt (kein gültiges JSON)");
		}
		if (!o.has("type") || !"profile".equals(str(o.get("type")))) throw new WaypointShare.ShareException("Falscher Code-Typ – erwartet ein Einstellungs-Profil");
		if (o.has("v") && num(o.get("v")) > 1) throw new WaypointShare.ShareException("Profil von einer neueren Lenzo-QOL-Version – bitte Mod aktualisieren");
		if (!o.has("data") || !o.get("data").isJsonObject()) throw new WaypointShare.ShareException("Profil enthält keine Einstellungen");
		if (sections(o).isEmpty()) throw new WaypointShare.ShareException("Profil enthält keine Einstellungen");
		return o;
	}

	private static String str(JsonElement e) {
		return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
	}

	private static double num(JsonElement e) {
		try {
			return e != null && e.isJsonPrimitive() && ((JsonPrimitive) e).isNumber() ? e.getAsDouble() : 0;
		} catch (RuntimeException ex) {
			return 0;
		}
	}

	public static String name(JsonObject profile) {
		String n = WaypointShare.cleanName(str(profile.get("name")));
		return n.equals("Kiste") && str(profile.get("name")).isBlank() ? "" : n;
	}

	/** Welche Bereiche das Profil wirklich enthält. */
	public static EnumSet<Section> sections(JsonObject profile) {
		EnumSet<Section> out = EnumSet.noneOf(Section.class);
		JsonElement d = profile.get("data");
		if (d == null || !d.isJsonObject()) return out;
		JsonObject data = d.getAsJsonObject();
		if (obj(data, "hud") != null) out.add(Section.HUD);
		if (obj(data, "look") != null) out.add(Section.LOOK);
		if (obj(data, "modules") != null) out.add(Section.MODULES);
		if (obj(data, "highlight") != null) out.add(Section.HIGHLIGHT);
		if (obj(data, "blocks") != null) out.add(Section.BLOCKS);
		return out;
	}

	private static JsonObject obj(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
	}

	public static String describe(Set<Section> secs) {
		StringBuilder sb = new StringBuilder();
		for (Section s : secs) {
			if (sb.length() > 0) sb.append(", ");
			sb.append(s.label);
		}
		return sb.toString();
	}

	// ------------------------------------------------------------------ Übernehmen

	/**
	 * Übernimmt die gewählten Bereiche in {@code cfg}. Unbekannte oder kaputte Einträge werden übersprungen.
	 * Rückgabe: Anzahl übernommener Werte.
	 */
	public static int apply(BlazeConfig cfg, JsonObject profile, Set<Section> which) {
		JsonObject data = obj(profile, "data");
		if (data == null) return 0;
		int n = 0;
		for (Field f : fields()) {
			try {
				String k = f.getName();
				if (which.contains(Section.HUD) && f.getType() == BlazeConfig.HudPos.class) {
					JsonObject hud = obj(data, "hud");
					JsonObject o = hud == null ? null : obj(hud, k);
					BlazeConfig.HudPos p = (BlazeConfig.HudPos) f.get(cfg);
					if (o != null && p != null) {
						if (isNum(o.get("x"))) { p.x = (float) o.get("x").getAsDouble(); n++; }
						if (isNum(o.get("y"))) { p.y = (float) o.get("y").getAsDouble(); n++; }
						if (isNum(o.get("scale"))) { p.scale = (float) o.get("scale").getAsDouble(); n++; }
						p.clamp();
					}
				}
				if (which.contains(Section.LOOK)) {
					JsonObject look = obj(data, "look");
					if (look != null) {
						if (LOOK_FIELDS.contains(k) && look.has(k)) n += set(cfg, f, look.get(k));
						JsonObject styles = obj(look, "hudStyles");
						if (styles != null && f.getType() == BlazeConfig.HudPos.class && styles.has(k)) {
							BlazeConfig.HudPos p = (BlazeConfig.HudPos) f.get(cfg);
							JsonElement e = styles.get(k);
							if (p != null) {
								if (e.isJsonNull()) p.style = null;
								else if (e.isJsonObject()) { BlazeConfig.Style st = GSON.fromJson(e, BlazeConfig.Style.class); if (st != null) { st.clamp(); p.style = st; } }
								n++;
							}
						}
					}
				}
				if (which.contains(Section.MODULES)) {
					JsonObject mod = obj(data, "modules");
					if (mod != null) {
						if (isModuleBool(f) && mod.has(k) && isBool(mod.get(k))) { f.setBoolean(cfg, mod.get(k).getAsBoolean()); n++; }
						JsonObject vis = obj(mod, "hudVisible");
						if (vis != null && f.getType() == BlazeConfig.HudPos.class && isBool(vis.get(k))) {
							BlazeConfig.HudPos p = (BlazeConfig.HudPos) f.get(cfg);
							if (p != null) { p.visible = vis.get(k).getAsBoolean(); n++; }
						}
						if (k.equals("areaVisible") && obj(mod, "areaVisible") != null) n += set(cfg, f, mod.get("areaVisible"));
					}
				}
				if (which.contains(Section.HIGHLIGHT) && HIGHLIGHT_FIELDS.contains(k)) {
					JsonObject h = obj(data, "highlight");
					if (h != null && h.has(k)) n += set(cfg, f, h.get(k));
				}
				if (which.contains(Section.BLOCKS) && BLOCK_FIELDS.contains(k)) {
					JsonObject b = obj(data, "blocks");
					if (b != null && b.has(k)) n += set(cfg, f, b.get(k));
				}
			} catch (RuntimeException | IllegalAccessException e) {
				BlazeTrackerClient.LOGGER.warn("[Profil] {} übersprungen: {}", f.getName(), e.toString());
			}
		}
		cfg.afterProfileApply();
		return n;
	}

	private static boolean isNum(JsonElement e) {
		return e != null && e.isJsonPrimitive() && ((JsonPrimitive) e).isNumber() && Double.isFinite(e.getAsDouble());
	}

	private static boolean isBool(JsonElement e) {
		return e != null && e.isJsonPrimitive() && ((JsonPrimitive) e).isBoolean();
	}

	/** Feld aus JSON setzen, nur wenn es sich sauber in den Feld-Typ lesen lässt (null wird ignoriert). */
	private static int set(BlazeConfig cfg, Field f, JsonElement e) throws IllegalAccessException {
		if (e == null || e.isJsonNull()) return 0;
		if (f.getType() == boolean.class) {
			if (!isBool(e)) return 0;
			f.setBoolean(cfg, e.getAsBoolean());
			return 1;
		}
		if (f.getType() == int.class) {
			if (!isNum(e)) return 0;
			f.setInt(cfg, (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, e.getAsLong())));
			return 1;
		}
		Object v = GSON.fromJson(e, f.getGenericType());
		if (v == null) return 0;
		f.set(cfg, v);
		return 1;
	}

	// ------------------------------------------------------------------ Eigene Profile + Backups

	public static Path profileDir() {
		return FabricLoader.getInstance().getConfigDir().resolve("lenzoqol").resolve("profiles");
	}

	public static String fileName(String name) {
		String n = WaypointShare.cleanName(name).replaceAll("[^A-Za-z0-9ÄÖÜäöüß._ -]+", "_").strip();
		return (n.isEmpty() ? "Profil" : n) + ".json";
	}

	public static Path saveNamed(BlazeConfig cfg, String name, Set<Section> secs) throws IOException {
		Files.createDirectories(profileDir());
		Path f = profileDir().resolve(fileName(name));
		Files.writeString(f, toJson(capture(cfg, secs, WaypointShare.cleanName(name))), StandardCharsets.UTF_8);
		return f;
	}

	/** Eigene Profile (Name → Datei), alphabetisch. */
	public static List<Path> named() {
		List<Path> out = new ArrayList<>();
		if (!Files.isDirectory(profileDir())) return out;
		try (Stream<Path> s = Files.list(profileDir())) {
			s.filter(f -> f.getFileName().toString().endsWith(".json")).forEach(out::add);
		} catch (IOException ignored) {
		}
		out.sort((a, b) -> a.getFileName().toString().compareToIgnoreCase(b.getFileName().toString()));
		return out;
	}

	public static String displayName(Path f) {
		String n = f.getFileName().toString();
		return n.toLowerCase(Locale.ROOT).endsWith(".json") ? n.substring(0, n.length() - 5) : n;
	}

	public static JsonObject read(Path f) throws WaypointShare.ShareException {
		try {
			if (Files.size(f) > WaypointShare.MAX_FILE_CHARS * 4L) throw new WaypointShare.ShareException("Datei zu groß");
			return parse(Files.readString(f, StandardCharsets.UTF_8), WaypointShare.MAX_FILE_CHARS);
		} catch (IOException e) {
			throw new WaypointShare.ShareException("Datei nicht lesbar: " + f.getFileName());
		}
	}
}
