package de.blazetracker;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.blazetracker.books.HitSummary;
import de.blazetracker.books.HitSummary.Ench;
import de.blazetracker.books.HitSummary.Hit;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Selbsttest ohne Spiel: „Besuchte Spots ausblenden“, Config-Migration 3.2.0 → 3.7.1 (Gruppe raus, Buchfarbe, Trank-Regeln, Gem-Ziel, „In der Nähe“ raus),
 * Profile ohne Gruppen-Reste und ohne Webhook-URL, Trefferzahl mit der echten Such-Logik.
 * Start: {@code ./gradlew selbsttestMod}
 */
public final class ModSelfTest {
	private static int checks;
	private static final List<String> FAILED = new ArrayList<>();

	static void check(boolean ok, String what) {
		checks++;
		System.out.println((ok ? "ok   " : "FEHLER: ") + what);
		if (!ok) FAILED.add(what);
	}

	public static void main(String[] args) throws Exception {
		BlazeConfig.versionOverride = "3.7.1";
		Path dir = Files.createTempDirectory("lenzo-qol-selbsttest");
		try {
			waypointHide();
			waypointSettings(dir);
			migration(dir);
			profiles(dir);
			hits();
			potions(dir);
			gemGoal(dir);
			nearbyRemoved(dir);
			removed371(dir);
		} finally {
			try (var s = Files.walk(dir)) {
				s.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
			}
		}
		System.out.println();
		System.out.println(checks + " Prüfungen");
		if (FAILED.isEmpty()) {
			System.out.println("ALLE TESTS OK");
		} else {
			System.out.println("FEHLGESCHLAGEN: " + FAILED.size());
			for (String f : FAILED) System.out.println("  - " + f);
			System.exit(1);
		}
	}

	// ------------------------------------------------------------------ Waypoints ausblenden

	static WaypointHide.Settings set(boolean all, boolean area) {
		return new WaypointHide.Settings(true, 10, 60, all, area);
	}

	static void waypointHide() {
		System.out.println("== Besuchte Spots ausblenden");
		WaypointHide<Object> h = new WaypointHide<>();
		Object a = new Object(), b = new Object();
		long t = 1_000_000;

		// „Alle Spots“: auch mit Kiste weg
		check(h.update(a, 8, 1, true, set(true, true), t) && h.hidden(a, t), "8 Blöcke, Kiste da, „Alle Spots“ → ausgeblendet");
		check(h.secondsLeft(a, t) == 60 && WaypointHide.clock(h.secondsLeft(a, t + 18_000)).equals("0:42"), "Restzeit 60 s, Anzeige „weg 0:42“");
		check(!h.update(b, 12, 1, true, set(true, true), t) && !h.hidden(b, t), "12 Blöcke → bleibt sichtbar");
		check(!h.update(b, 10.0, 0, true, set(true, true), t), "Genau am Radius (10,0) → bleibt sichtbar");
		check(!h.update(a, 8, 1, true, set(true, true), t + 5_000) && h.secondsLeft(a, t + 5_000) == 55, "Weiter daneben: Zeit läuft nicht neu an");
		h.expire(t + 60_000);
		check(!h.hidden(a, t + 60_000), "Nach 60 s wieder da");
		check(!h.update(a, 8, 1, true, set(true, true), t + 61_000) && !h.hidden(a, t + 61_000), "Noch daneben: nicht erneut ausgeblendet");
		h.update(a, 15, 1, true, set(true, true), t + 62_000);
		check(h.update(a, 8, 1, true, set(true, true), t + 63_000), "Umkreis verlassen und zurück → wieder ausgeblendet");

		// „Nur ohne Kiste“ (wie 3.1)
		WaypointHide<Object> e = new WaypointHide<>();
		check(!e.update(a, 8, 1, true, set(false, true), t) && !e.hidden(a, t), "„Nur ohne Kiste“: Kiste da → sichtbar");
		check(e.update(a, 8, 0, true, set(false, true), t + 1000) && e.hidden(a, t + 1000), "„Nur ohne Kiste“: Kiste leer geräumt → weg");
		check(!e.update(b, 8, -1, true, set(false, true), t), "„Nur ohne Kiste“: Chunk nicht geladen → nichts");

		// Bereich
		WaypointHide<Object> w = new WaypointHide<>();
		check(!w.update(a, 3, 1, true, set(true, false), t) && !w.hidden(a, t), "„Nur in der Warzone“, außerhalb → nichts");
		check(w.update(a, 3, 1, true, set(true, true), t + 1000), "Danach in der Warzone → ausgeblendet");
		check(!w.update(b, 3, 0, false, set(true, true), t), "Ausgeschalteter Waypoint wird nicht gezählt");
		check(!w.update(b, 3, 0, true, new WaypointHide.Settings(false, 10, 60, true, true), t), "Funktion aus → nichts");

		// Neue Kiste
		WaypointHide<Object> n = new WaypointHide<>();
		n.update(a, 5, 0, true, set(true, true), t);
		n.chestAppeared(a, true, true);
		check(!n.hidden(a, t + 1000), "Neue Kiste am Spot → sofort wieder da");
		check(!n.update(a, 5, 1, true, set(true, true), t + 2000), "… und bei diesem Besuch nicht erneut weg");
		check(WaypointHide.clock(0).equals("0:00") && WaypointHide.clock(300).equals("5:00") && WaypointHide.clock(-3).equals("0:00"), "Zeitformat");
	}

	static void waypointSettings(Path dir) throws Exception {
		System.out.println("== Einstellungen „Gilt für“ / „Nur in der Warzone“");
		BlazeConfig.useFile(dir.resolve("settings").resolve("blazetracker.json"));
		BlazeConfig c = BlazeConfig.get();
		check(c.waypointHideRadius == 10 && c.waypointHideSeconds == 60 && "ALL".equals(c.waypointHideMode) && c.waypointHideOnlyWarzone,
				"Standard: 10 Blöcke, 60 s, „Alle Spots“, nur in der Warzone");
		c.areaOverride = "WARZONE";
		WaypointHide.Settings s = Waypoints.hideSettings(c);
		check(s.areaOk() && s.allSpots() && s.radius() == 10 && s.seconds() == 60, "In der Warzone aktiv");
		c.areaOverride = "MINE";
		check(!Waypoints.hideSettings(c).areaOk(), "In der Mine: nichts wird ausgeblendet");
		c.waypointHideOnlyWarzone = false;
		check(Waypoints.hideSettings(c).areaOk(), "„Nur in der Warzone“ aus → überall");
		c.waypointHideMode = "EMPTY";
		check(!Waypoints.hideSettings(c).allSpots(), "„Gilt für: Nur ohne Kiste“");
		c.waypointHideRadius = 99;
		c.waypointHideSeconds = 1;
		c.save();
		check(c.waypointHideRadius == 32 && c.waypointHideSeconds == 10, "Grenzen: Radius 2–32, Zeit 10–300 s");
		c.waypointHideRadius = 1;
		c.waypointHideSeconds = 999;
		c.save();
		check(c.waypointHideRadius == 2 && c.waypointHideSeconds == 300, "Grenzen unten/oben");
	}

	// ------------------------------------------------------------------ Migration 3.2.0 → 3.3.0

	/** Felder, die es erst in 3.3 gibt (fehlen in einer 3.2.0-Config). */
	static final Set<String> NEW_IN_33 = Set.of("bookLevelColor", "discordRemind", "discordRemindMinutes", "discordRemindLink",
			"discordRemindText", "discordRemindOnlyRandy", "discordRemindSound", "bookAnim", "bookAnimBooks", "bookAnimMinLevel",
			"bookAnimSound", "bookAnimVolume", "bookAnimDuration", "bookAnimSize", "bookAnimAmount", "bookAnimDim", "bookAnimAnywhere");
	/** Was 3.3 beim Update absichtlich ändert. */
	static final Set<String> CHANGED_BY_33 = Set.of("configVersion", "group", "groupHud", "bookLevelWhite", "areaVisible");

	/** Eine Config, wie 3.2.0 sie geschrieben hat: mit Gruppen-Teil, „Immer weiß“ und eigenen Werten. */
	static String config32(boolean white) {
		BlazeConfig c = new BlazeConfig();
		c.configVersion = "3.2.0";
		c.skinItemsV2 = true;
		c.highlightRarityV2 = true;
		c.accentV3 = true;
		c.waypointHideRadius = 7;
		c.waypointHideMode = "EMPTY";
		c.waypointsShow = false;
		c.menuLight = !c.menuLight;
		c.inventoryHud.x = 0.42f;
		c.inventoryHud.scale = 1.5f;
		c.areaOverride = "MINE";
		c.bookLevelHotbar = true;
		BlazeConfig.Waypoint w = new BlazeConfig.Waypoint();
		w.name = "Kiste Nord";
		w.world = "randymc.de|minecraft:overworld";
		w.x = 120;
		w.y = 64;
		w.z = -40;
		c.waypoints.add(w);
		c.bookFilter.add("minecraft:protection");
		c.areaVisible.put("WARZONE", new java.util.HashMap<>(Map.of("group", true, "booster", false)));
		c.areaVisible.put("ISLAND", new java.util.HashMap<>(Map.of("group", false)));
		JsonObject o = JsonParser.parseString(new com.google.gson.Gson().toJson(c)).getAsJsonObject();
		for (String k : NEW_IN_33) o.remove(k);
		o.addProperty("bookLevelWhite", white);
		JsonObject g = new JsonObject();
		g.addProperty("name", "Warzone-Squad");
		g.addProperty("hostKey", "c2VjcmV0LWtleQ==");
		g.addProperty("port", 25599);
		g.addProperty("lobbyAddress", "192.168.0.20");
		o.add("group", g);
		JsonObject gh = new JsonObject();
		gh.addProperty("visible", true);
		gh.addProperty("x", 0.8f);
		o.add("groupHud", gh);
		return new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(o);
	}

	static void migration(Path dir) throws Exception {
		System.out.println("== Config-Migration 3.2.0 → 3.7.1");
		for (boolean white : new boolean[]{true, false}) {
			Path d = dir.resolve("mig" + white);
			Files.createDirectories(d);
			Path f = d.resolve("blazetracker.json");
			String old = config32(white);
			Files.writeString(f, old, StandardCharsets.UTF_8);
			BlazeConfig.useFile(f);
			BlazeConfig c = BlazeConfig.get();
			Path backup = d.resolve("blazetracker-backup-vor-3.7.1.json");
			check(Files.exists(backup) && Files.readString(backup, StandardCharsets.UTF_8).equals(old),
					"Sicherung blazetracker-backup-vor-3.7.1.json = alte Datei, unverändert (mit Gruppen-Teil)");
			check("3.7.1".equals(c.configVersion), "configVersion ist danach 3.7.1");
			check((white ? "WHITE" : "BOOK").equals(c.bookLevelColor) && c.bookLevelWhite == null,
					"„Immer weiß“ = " + white + " → Farbe der Zahl " + c.bookLevelColor);
			c.save();
			String saved = Files.readString(f, StandardCharsets.UTF_8);
			JsonObject before = JsonParser.parseString(old).getAsJsonObject();
			JsonObject after = JsonParser.parseString(saved).getAsJsonObject();
			check(!after.has("group") && !after.has("groupHud") && !saved.contains("hostKey") && !saved.contains("Warzone-Squad")
					&& !saved.contains("25599"), "Gruppen-Schlüssel (group, groupHud, hostKey, Port) sind weg");
			check(!after.has("bookLevelWhite"), "bookLevelWhite ist weg");
			JsonObject av = after.getAsJsonObject("areaVisible");
			check(!av.toString().contains("\"group\"") && av.getAsJsonObject("WARZONE").get("booster").getAsBoolean() == false,
					"areaVisible: „group“ entfernt, andere Werte bleiben (Warzone: Chest-Booster aus)");
			List<String> changed = new ArrayList<>();
			for (Map.Entry<String, JsonElement> e : before.entrySet()) {
				if (CHANGED_BY_33.contains(e.getKey())) continue;
				if (!e.getValue().equals(after.get(e.getKey()))) changed.add(e.getKey());
			}
			check(changed.isEmpty(), "Alle " + (before.size() - CHANGED_BY_33.size()) + " übrigen alten Werte bleiben erhalten"
					+ (changed.isEmpty() ? "" : " – geändert: " + changed));
			boolean hasNew = true;
			for (String k : NEW_IN_33) hasNew &= after.has(k);
			check(hasNew && c.discordRemind && c.discordRemindMinutes == 30 && c.bookAnim
					&& c.bookAnimBooks.equals(List.of("Löwenherz", "Seelenschild")) && c.bookAnimDuration == 35,
					"Neue 3.3-Werte mit Standard ergänzt (Erinnerung 30 Min, Animation an: Löwenherz, Seelenschild, 3,5 s)");
			check(!saved.contains("webhook"), "Keine Webhook-URL in blazetracker.json");
			// Zweiter Start: keine erneute Migration, Sicherung bleibt die alte
			String bak = Files.readString(backup);
			c.bookLevelColor = "RARITY";
			c.save();
			BlazeConfig.useFile(f);
			check("RARITY".equals(BlazeConfig.get().bookLevelColor), "Nach dem Update gewählte Farbe bleibt (Migration nur einmal)");
			check(Files.readString(backup).equals(bak), "Sicherung wird nicht überschrieben");
		}
		// Direkt von 3.1.0: die 3.2-Umstellung (5 → 10 Blöcke) läuft weiter mit
		Path d = dir.resolve("mig31");
		Files.createDirectories(d);
		Path f = d.resolve("blazetracker.json");
		JsonObject o = JsonParser.parseString(config32(false)).getAsJsonObject();
		o.addProperty("configVersion", "3.1.0");
		o.addProperty("waypointHideRadius", 5);
		Files.writeString(f, o.toString(), StandardCharsets.UTF_8);
		BlazeConfig.useFile(f);
		check(BlazeConfig.get().waypointHideRadius == 10 && Files.exists(d.resolve("blazetracker-backup-vor-3.7.1.json")),
				"3.1.0 → 3.7.1: alter Standard 5 Blöcke wird 10, Sicherung angelegt");
		// Ungültige Farbe wird repariert
		BlazeConfig.get().bookLevelColor = "LILA";
		BlazeConfig.get().save();
		check("BOOK".equals(BlazeConfig.get().bookLevelColor), "Unbekannte Farbe der Zahl → „Wie das Buch“");
		check(BlazeConfig.olderThan("3.2.0", "3.3.0") && BlazeConfig.olderThan("", "3.3.0") && !BlazeConfig.olderThan("3.3.0", "3.3.0")
				&& !BlazeConfig.olderThan("3.10.0", "3.3.0") && BlazeConfig.olderThan("3.2.9-beta", "3.3.0"), "Versionsvergleich");
	}

	// ------------------------------------------------------------------ Tränke (3.4)

	static void potions(Path dir) throws Exception {
		System.out.println("== Trank-Dauer und Trank-Regeln");
		check(PotionTime.parseSeconds("Stärke (16:00)") == 960, "„Stärke (16:00)“ → 960 s");
		check(PotionTime.parseSeconds("Speed (1:00)") == 60 && PotionTime.parseSeconds("Feuerresistenz (12:00)") == 720,
				"„Speed (1:00)“ → 60 s, „Feuerresistenz (12:00)“ → 720 s");
		check(PotionTime.parseSeconds("Schnelligkeit II (1:30)") == 90, "Mit Stufe: „Schnelligkeit II (1:30)“ → 90 s");
		check(PotionTime.parseSeconds("Dauer: 15 Minuten") == 900 && PotionTime.parseSeconds("8 Min") == 480,
				"Ausgeschrieben: „15 Minuten“, „8 Min“");
		check(PotionTime.parseSeconds("Stärke III") == -1 && PotionTime.parseSeconds("") == -1 && PotionTime.parseSeconds(null) == -1,
				"Ohne Zeit (z. B. Buch „Stärke III“) → keine Dauer");
		int[] mins = {1, 3, 5, 8, 10, 12, 15, 16};
		StringBuilder labels = new StringBuilder();
		boolean ok = true;
		for (int m : mins) {
			String l = PotionTime.label(PotionTime.parseSeconds("Stärke (" + m + ":00)"));
			ok &= l.equals(m + "m");
			labels.append(l).append(' ');
		}
		check(ok, "Alle Längen im Slot: " + labels.toString().trim());
		check(PotionTime.label(90).equals("1:30") && PotionTime.label(45).equals("45s") && PotionTime.label(0).isEmpty()
				&& PotionTime.label(750).equals("13m"), "Sonderfälle: 1:30, 45s, endlos = nichts, 12:30 → 13m (passt in den Slot)");
		check(PotionTime.ticksToSeconds(19200) == 960 && PotionTime.ticksToSeconds(1199) == 59, "Ticks → Sekunden wie im Tooltip");

		// Standard: drei Regeln, nur in Kisten, Minuten an
		var pr = BlazeConfig.potionRules();
		check(pr.size() == 3 && pr.stream().allMatch(r -> r.showDuration && r.containersOnly && r.enabled && !r.dot
				&& r.message.isEmpty() && r.sound.isEmpty()), "3 Trank-Regeln: an, nur Kisten, Minuten sichtbar, still (kein Ton)");
		check(pr.get(0).match.equals("effect:minecraft:strength") && pr.get(1).match.equals("effect:minecraft:speed")
				&& pr.get(2).match.equals("effect:minecraft:fire_resistance"), "Treffer über den Trank-Effekt");

		// Update 3.3.0 → 3.7.1 mit eigenen Regeln: Tränke kommen hinten dazu, nichts geht verloren
		Path d = dir.resolve("mig33");
		Files.createDirectories(d);
		Path f = d.resolve("blazetracker.json");
		JsonObject o = JsonParser.parseString(config32(false)).getAsJsonObject();
		o.addProperty("configVersion", "3.3.0");
		o.remove("bookLevelWhite");
		o.remove("group");
		o.remove("groupHud");
		com.google.gson.JsonArray rules = new com.google.gson.JsonArray();
		for (String[] r : new String[][]{{"Legendäre Case", "Legendäre Case"}, {"XP", "minecraft:experience_bottle"}}) {
			JsonObject jr = new JsonObject();
			jr.addProperty("name", r[0]);
			jr.addProperty("match", r[1]);
			jr.addProperty("colorMode", "RGB");
			rules.add(jr);
		}
		o.add("highlightRules", rules);
		Files.writeString(f, o.toString(), StandardCharsets.UTF_8);
		BlazeConfig.useFile(f);
		var hr = BlazeConfig.get().highlightRules;
		check(hr.size() == 5 && hr.get(0).name.equals("Legendäre Case") && hr.get(1).name.equals("XP")
				&& hr.get(2).name.equals("Trank: Stärke") && hr.get(4).name.equals("Trank: Feuerresistenz"),
				"3.3.0 → 3.7.1: eigene Regeln bleiben vorne, 3 Trank-Regeln hinten ergänzt");
		check(hr.get(0).showDuration == false, "Alte Regeln zeigen keine Minuten");
		// Nutzer löscht „Speed“ – beim nächsten Start kommt sie nicht zurück
		hr.removeIf(r -> r.name.equals("Trank: Speed"));
		BlazeConfig.get().save();
		BlazeConfig.useFile(f);
		check(BlazeConfig.get().highlightRules.size() == 4, "Gelöschte Trank-Regel bleibt gelöscht (Migration nur einmal)");
		// „+ Tränke“ ergänzt nur die fehlende
		int added = BlazeConfig.addMissingPotionRules(BlazeConfig.get().highlightRules);
		check(added == 1 && BlazeConfig.get().highlightRules.size() == 5, "„+ Tränke“ ergänzt nur die fehlende Regel (1)");
		check(BlazeConfig.addMissingPotionRules(BlazeConfig.get().highlightRules) == 0, "Zweimal „+ Tränke“ → keine Doppelten");
		// Neue Installation: Standard-Regeln enthalten die Tränke genau einmal
		Path fresh = dir.resolve("fresh34").resolve("blazetracker.json");
		BlazeConfig.useFile(fresh);
		long n = BlazeConfig.get().highlightRules.stream().filter(r -> r.match.startsWith("effect:")).count();
		check(n == 3, "Neue Installation: Trank-Regeln genau einmal (" + n + ")");
	}

	// ------------------------------------------------------------------ Profile

	static void profiles(Path dir) {
		System.out.println("== Profile");
		BlazeConfig.useFile(dir.resolve("profile").resolve("blazetracker.json"));
		BlazeConfig c = BlazeConfig.get();
		JsonObject p = Profiles.capture(c, EnumSet.allOf(Profiles.Section.class), "Test");
		String code = Profiles.toJson(p);
		check(!code.contains("\"group\"") && !code.contains("hostKey"), "Profil enthält keine Gruppen-Reste");
		check(code.contains("waypointHideOnlyWarzone") || !code.contains("\"modules\""), "Neue Schalter sind im Modul-Teil");
		// Discord-Webhook liegt getrennt und kommt nie in ein Profil
		de.blazetracker.discord.DiscordAlerts.setUrl("https://discord.com/api/webhooks/123456789/GeheimerSchluessel_xyz");
		Path discord = BlazeConfig.file().resolveSibling("lenzoqol").resolve("discord.json");
		String code2 = Profiles.toJson(Profiles.capture(BlazeConfig.get(), EnumSet.allOf(Profiles.Section.class), "Test"));
		check(Files.exists(discord) && !code2.contains("GeheimerSchluessel") && !code2.contains("webhooks"),
				"Webhook-URL steht in lenzoqol/discord.json, nicht im Profil");
		check(code2.contains("bookAnim") || !code2.contains("\"modules\""), "Buch-Animation ist Teil des Profils");
	}

	// ------------------------------------------------------------------ Trefferzahl

	static Hit book(boolean chest, String name, int level) {
		return new Hit(chest, 1, 1, List.of(new Ench(name, level)));
	}

	/** Wie InventorySearch: nur Slots, die zur Suche passen, zählen als Treffer. */
	static HitSummary.Result search(List<Hit> slots, String query) {
		var m = InventorySearch.enchantMatcher(query);
		List<Hit> hits = new ArrayList<>();
		for (Hit h : slots) if (query.isBlank() || h.enchants().stream().anyMatch(e -> m.test(e.name()))) hits.add(h);
		return HitSummary.summarize(hits, m);
	}

	static void hits() {
		System.out.println("== Trefferzahl mit der Such-Logik");
		List<Hit> chest = new ArrayList<>();
		for (int i = 0; i < 5; i++) chest.add(book(true, "Tank", 1));
		for (int i = 0; i < 5; i++) chest.add(book(true, "Tank", 2));
		for (int i = 0; i < 2; i++) chest.add(book(true, "Dornen", 3));
		HitSummary.Result r = search(chest, "Tank");
		check(r.countText().equals("10 Treffer"), "„Tank“ → " + r.countText());
		check(r.groupTexts().equals(List.of("Tank: 5× I · 5× II")), "Stufen: " + r.groupTexts());
		HitSummary.Result r2 = search(chest, "tank ii");
		check(r2.total() == 10, "„tank ii“ findet über den Namen alle Tank-Bücher (Treffer im Slot entscheidet die Suche)");
		check(search(chest, "dornen").groupTexts().equals(List.of("Dornen: 2× III")), "„dornen“ → Dornen: 2× III");
		check(search(chest, "xyz").total() == 0 && search(chest, "xyz").countText().equals("0 Treffer"), "Nichts gefunden → „0 Treffer“");
		HitSummary.Result all = HitSummary.summarize(chest, null);
		check(String.join(HitSummary.SEPARATOR, all.groupTexts()).equals("Tank: 5× I · 5× II | Dornen: 2× III"), "Ganze Kiste: Tank | Dornen");

		// Buch mit mehreren Verzauberungen
		List<Hit> multi = List.of(
				new Hit(true, 1, 1, List.of(new Ench("Tank", 2), new Ench("Dornen", 3))),
				new Hit(false, 1, 1, List.of(new Ench("Tank", 1), new Ench("Effizienz", 5))),
				new Hit(false, 1, 1, List.of(new Ench("Effizienz", 4))));
		HitSummary.Result m = search(multi, "tank");
		check(m.countText().equals("2 Treffer · Kiste 1 · Inventar 1"), "Mehrfach-Buch: " + m.countText());
		check(m.groupTexts().equals(List.of("Tank: 1× I · 1× II")), "Nur die gesuchte Verzauberung zählt: " + m.groupTexts());
		HitSummary.Result m2 = search(multi, "effizienz");
		check(m2.groupTexts().equals(List.of("Effizienz: 1× IV · 1× V")) && m2.inventory() == 2, "Effizienz: " + m2.groupTexts());

		// Stapel
		List<Hit> stacks = List.of(new Hit(true, 64, 64, List.of()), new Hit(true, 64, 64, List.of()), new Hit(false, 12, 64, List.of()));
		HitSummary.Result s = HitSummary.summarize(stacks, null);
		check(s.countText().equals("3 Treffer · Kiste 2 · Inventar 1 · 140 Stück"), "Stapel: " + s.countText());
		List<Hit> big = new ArrayList<>();
		for (int i = 0; i < 20; i++) big.add(new Hit(true, 64, 64, List.of()));
		check(HitSummary.summarize(big, null).countText().equals("20 Treffer · 1.280 Stück"), "Deutsches Zahlenformat: 1.280 Stück");

		// Römische Zahlen im Suchtext
		check(InventorySearch.normalize("Tank IV").equals("tank 4") && InventorySearch.enchantMatcher("tank 4").test("Tank"), "„Tank IV“ = „tank 4“");
	}
	// ------------------------------------------------------------------ Gem-Ziel (3.5)

	static void gemGoal(Path dir) throws Exception {
		System.out.println("== Gem-Ziel: Migration 3.4.0 → 3.7.1, Grenzen, Profile");
		Path d = dir.resolve("mig34");
		Files.createDirectories(d);
		Path f = d.resolve("blazetracker.json");
		JsonObject o = JsonParser.parseString(config32(false)).getAsJsonObject();
		o.addProperty("configVersion", "3.4.0");
		o.remove("bookLevelWhite");
		o.remove("group");
		o.remove("groupHud");
		o.addProperty("bookLevelColor", "RARITY");
		// eine echte 3.4-Datei hat keine Gruppen-Reste mehr (in 3.3 entfernt)
		for (var e : o.getAsJsonObject("areaVisible").entrySet()) e.getValue().getAsJsonObject().remove("group");
		com.google.gson.JsonArray rules = new com.google.gson.JsonArray();
		for (var r : BlazeConfig.potionRules()) rules.add(com.google.gson.JsonParser.parseString(new com.google.gson.Gson().toJson(r)));
		o.add("highlightRules", rules);
		String old = new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(o);
		Files.writeString(f, old, StandardCharsets.UTF_8);
		BlazeConfig.useFile(f);
		BlazeConfig c = BlazeConfig.get();
		Path backup = d.resolve("blazetracker-backup-vor-3.7.1.json");
		check(Files.exists(backup) && Files.readString(backup, StandardCharsets.UTF_8).equals(old) && "3.7.1".equals(c.configVersion),
				"3.4.0 → 3.7.1: Sicherung blazetracker-backup-vor-3.7.1.json, configVersion 3.7.1");
		check(!c.gemGoalOn && c.gemGoalPrice == 0 && c.gemGoalName.isEmpty() && c.gemGoalQueue.isEmpty() && c.gemLastValue == -1
				&& c.gemMilestones == 0, "Gem-Ziel ist aus, ohne Preis, ohne Namen, ohne Liste, kein alter Wert");
		check(c.gemGoalHud.x == 0.5f && c.gemGoalHud.y == 0f && c.gemGoalHud.scale == 1.0f && c.gemGoalHud.visible,
				"Leiste steht oben mittig, 100 %, sichtbar");
		check("GOLD".equals(c.gemScheme) && c.gemShowNumber && c.gemShowPercent && c.gemShowRest && c.gemShowHeader && c.gemAvoidBossbars
				&& c.gemAnim && c.gemRain && c.gemRainMenus && c.gemMilestonesOn && c.gemSoundOn && !c.gemShowLoss
				&& "NORMAL".equals(c.gemAmount) && "SHORT".equals(c.gemFall) && "builtin:coins".equals(c.gemSound) && c.gemVolume == 80,
				"Standard: Gold, alles an außer „−X“, Menge Normal, Fallhöhe Kurz, Münzen-Ton 80 %");
		check(c.highlightRules.size() == 3 && "RARITY".equals(c.bookLevelColor),
				"Trank-Regeln nicht doppelt angehängt, Farbe der Zahl bleibt (3.4-Migration läuft nicht noch einmal)");
		c.save();
		JsonObject before = JsonParser.parseString(old).getAsJsonObject();
		JsonObject after = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
		List<String> changed = new ArrayList<>();
		for (Map.Entry<String, JsonElement> e : before.entrySet()) {
			if (e.getKey().equals("configVersion")) continue;
			if (!e.getValue().equals(after.get(e.getKey()))) changed.add(e.getKey());
		}
		check(changed.isEmpty(), "Alle " + (before.size() - 1) + " alten Werte bleiben erhalten" + (changed.isEmpty() ? "" : " – geändert: " + changed));

		// Grenzen beim Speichern
		c.gemGoalPrice = 121_400_000L;
		c.gemGoalOn = true;
		c.gemGoalName = "  Mine Stufe 8 – die ganz große mit Extra  ";
		c.gemGoalHud.scale = 3.7f;
		c.gemScheme = "LILA";
		c.gemVolume = 150;
		c.gemMilestones = 0xFFFF;
		c.gemAmount = "ALLES";
		c.gemFall = "TIEF";
		c.gemGoalQueue.clear();
		for (int i = 0; i < 14; i++) c.gemGoalQueue.add(new BlazeConfig.GemGoalEntry("Ziel " + i, 1_000_000L * (i + 1)));
		c.gemGoalQueue.add(new BlazeConfig.GemGoalEntry("kaputt", -5));
		c.save();
		BlazeConfig.useFile(f);
		c = BlazeConfig.get();
		check(c.gemGoalPrice == 121_400_000L && c.gemGoalOn, "Preis 121.400.000 und „an“ bleiben nach Neustart");
		check(c.gemGoalName.equals("Mine Stufe 8 – die ganz") && BlazeConfig.GEM_NAME_MAX == 24,
				"Name auf 24 Zeichen gekürzt, Leerzeichen am Rand weg: „" + c.gemGoalName + "“");
		check(c.gemGoalHud.scale == 2.5f, "Größe höchstens 250 % (3,7 → 2,5)");
		check("GOLD".equals(c.gemScheme) && c.gemVolume == 100 && c.gemMilestones == 0x1F && "NORMAL".equals(c.gemAmount)
				&& "SHORT".equals(c.gemFall), "Unbekanntes Schema → Gold, Lautstärke ≤ 100, Meilenstein-Bits, Menge, Fallhöhe repariert");
		check(c.gemGoalQueue.size() == 10 && c.gemGoalQueue.stream().allMatch(e -> e.price > 0),
				"Liste „Nächste Ziele“: höchstens 10, kaputte Einträge raus");
		c.gemGoalHud.scale = 0.1f;
		c.save();
		check(c.gemGoalHud.scale == 0.5f, "Größe mindestens 50 %");

		// Profile: Farbschema gehört zum Aussehen, der Preis (Spielstand) nicht ins Profil
		c.gemScheme = "EMERALD";
		c.gemColor = 0x33AAFF;
		String code = Profiles.toJson(Profiles.capture(c, EnumSet.allOf(Profiles.Section.class), "Test"));
		JsonObject prof = JsonParser.parseString(code).getAsJsonObject();
		check(code.contains("\"gemScheme\"") && code.contains("EMERALD") && code.contains("gemGoalHud"),
				"Profil: Farbschema und Position der Leiste sind dabei");
		check(!code.contains("121400000") && !code.contains("gemGoalPrice") && !code.contains("gemLastValue") && !code.contains("Mine Stufe"),
				"Profil: Preis, letzter Wert und Ziel-Name sind nicht dabei");
		check(prof.size() > 0, "Profil lässt sich lesen");
	}

	// ------------------------------------------------------------------ Kisten-Leuchten und Invis-Raketen entfernt (3.7.1)

	static final List<String> REMOVED_371 = List.of("wzChestGlow", "wzChestFlames", "wzChestRange", "invisRockets", "invisRocketsPer",
			"invisRocketsMax", "invisRocketsHeight", "invisRocketsColors", "invisRocketsEntities", "invisRocketsSplash",
			"invisRocketsLingering", "invisRocketsIgnoreSelf", "invisRocketsSound", "invisRocketsVolume");

	static void removed371(Path dir) throws Exception {
		System.out.println("== 3.7.1: Kisten-Leuchten und Invis-Raketen entfernt – Migration 3.7.0 → 3.7.1, alte Profile");
		Path d = dir.resolve("mig370");
		Files.createDirectories(d);
		Path f = d.resolve("blazetracker.json");
		BlazeConfig base = new BlazeConfig();
		base.configVersion = "3.7.0";
		base.skinItemsV2 = true;
		base.highlightRarityV2 = true;
		base.accentV3 = true;
		base.gemGoalOn = true;
		base.gemGoalPrice = 121_400_000L;
		base.gemGoalName = "Mine Stufe 8";
		base.waypointHideRadius = 9;
		base.caseLock = false;
		base.wzChestsOpened = 17;
		BlazeConfig.Waypoint w = new BlazeConfig.Waypoint();
		w.name = "Kiste Nord";
		w.world = "randymc.de|minecraft:overworld";
		w.x = 5;
		w.y = 70;
		w.z = -80;
		base.waypoints.add(w);
		JsonObject o = JsonParser.parseString(new com.google.gson.Gson().toJson(base)).getAsJsonObject();
		// so hat 3.7.0 die beiden Module gespeichert
		o.addProperty("wzChestGlow", true);
		o.addProperty("wzChestFlames", true);
		o.addProperty("wzChestRange", 64);
		o.addProperty("invisRockets", true);
		o.addProperty("invisRocketsPer", 30);
		o.addProperty("invisRocketsMax", 120);
		o.addProperty("invisRocketsHeight", "HIGH");
		o.addProperty("invisRocketsColors", "GOLD");
		o.addProperty("invisRocketsEntities", true);
		o.addProperty("invisRocketsSplash", true);
		o.addProperty("invisRocketsLingering", false);
		o.addProperty("invisRocketsIgnoreSelf", true);
		o.addProperty("invisRocketsSound", true);
		o.addProperty("invisRocketsVolume", 60);
		String old = new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(o);
		Files.writeString(f, old, StandardCharsets.UTF_8);

		BlazeConfig.useFile(f);
		BlazeConfig c = BlazeConfig.get();
		Path backup = d.resolve("blazetracker-backup-vor-3.7.1.json");
		check(Files.exists(backup) && Files.readString(backup, StandardCharsets.UTF_8).equals(old),
				"Sicherung blazetracker-backup-vor-3.7.1.json = alte Datei, unverändert (mit Kisten-Leuchten und Invis-Raketen)");
		check("3.7.1".equals(c.configVersion), "configVersion ist danach 3.7.1");
		c.save();
		String saved = Files.readString(f, StandardCharsets.UTF_8);
		JsonObject before = JsonParser.parseString(old).getAsJsonObject();
		JsonObject after = JsonParser.parseString(saved).getAsJsonObject();
		List<String> left = new ArrayList<>();
		for (String k : REMOVED_371) if (after.has(k)) left.add(k);
		check(left.isEmpty() && !saved.contains("invisRocket") && !saved.contains("wzChestGlow") && !saved.contains("wzChestFlames")
				&& !saved.contains("wzChestRange"), "Alle " + REMOVED_371.size() + " alten Schlüssel sind weg" + (left.isEmpty() ? "" : ": " + left));
		List<String> changed = new ArrayList<>();
		for (Map.Entry<String, JsonElement> e : before.entrySet()) {
			String k = e.getKey();
			if (k.equals("configVersion") || REMOVED_371.contains(k)) continue;
			if (!e.getValue().equals(after.get(k))) changed.add(k);
		}
		check(changed.isEmpty(), "Alle " + (before.size() - 1 - REMOVED_371.size()) + " übrigen alten Werte bleiben erhalten"
				+ (changed.isEmpty() ? "" : " – geändert: " + changed));
		check(!c.caseLock && c.wzChestsOpened == 17, "Case-Sperre (aus) und Case-Tracker-Zähler (17 Kisten) bleiben");
		check(c.waypoints.size() == 1 && "Kiste Nord".equals(c.waypoints.get(0).name) && c.waypointHideRadius == 9,
				"Waypoints der Kisten-Spots bleiben");
		check(c.gemGoalOn && c.gemGoalPrice == 121_400_000L, "Gem-Ziel bleibt");
		String bak = Files.readString(backup);
		BlazeConfig.useFile(f);
		check(Files.readString(backup).equals(bak) && "3.7.1".equals(BlazeConfig.get().configVersion), "Zweiter Start: Sicherung bleibt, keine neue Migration");

		// Altes Profil (3.7.0) mit den Werten der beiden Module importieren
		BlazeConfig.useFile(dir.resolve("profil371").resolve("blazetracker.json"));
		BlazeConfig p = BlazeConfig.get();
		JsonObject prof = Profiles.capture(p, EnumSet.allOf(Profiles.Section.class), "Alt 3.7.0");
		JsonObject mod = prof.getAsJsonObject("data").getAsJsonObject("modules");
		for (String k : REMOVED_371) {
			if (k.endsWith("Range") || k.endsWith("Per") || k.endsWith("Max") || k.endsWith("Volume")) mod.addProperty(k, 50);
			else if (k.endsWith("Height") || k.endsWith("Colors")) mod.addProperty(k, "GOLD");
			else mod.addProperty(k, true);
		}
		mod.addProperty("caseLock", false);
		String oldCode = Profiles.toJson(prof);
		boolean ok;
		int n = -1;
		String err = "";
		try {
			JsonObject parsed = Profiles.parse(oldCode, 1_000_000);
			n = Profiles.apply(p, parsed, Profiles.sections(parsed));
			ok = n > 0;
		} catch (Exception e) {
			ok = false;
			err = " – " + e;
		}
		check(ok, "Altes Profil mit Kisten-Leuchten- und Invis-Raketen-Werten lässt sich importieren (" + n + " Werte übernommen)" + err);
		check(!p.caseLock, "Import: andere Werte (Case-Sperre aus) werden übernommen");
		String newCode = Profiles.toJson(Profiles.capture(p, EnumSet.allOf(Profiles.Section.class), "Neu 3.7.1"));
		check(!newCode.contains("invisRocket") && !newCode.contains("wzChestGlow") && !newCode.contains("wzChestFlames")
				&& !newCode.contains("wzChestRange"), "Neuer Export enthält keine Kisten-Leuchten- oder Invis-Raketen-Werte");
		boolean gone = true;
		for (String cls : List.of("de.blazetracker.WarzoneChests", "de.blazetracker.invis.InvisRockets", "de.blazetracker.invis.InvisLogic",
				"de.blazetracker.mixin.ClientLevelParticleMixin")) {
			try {
				Class.forName(cls, false, ModSelfTest.class.getClassLoader());
				gone = false;
			} catch (ClassNotFoundException e) {
				// erwartet
			}
		}
		check(gone, "Klassen WarzoneChests, InvisRockets, InvisLogic und ClientLevelParticleMixin gibt es nicht mehr");
	}

	// ------------------------------------------------------------------ „Login/Logout in der Nähe“ entfernt (3.7)

	static final List<String> NEARBY_KEYS = List.of("nearbyEnabled", "nearbyChat", "nearbySound", "nearbySeconds", "nearbyHud");

	static void nearbyRemoved(Path dir) throws Exception {
		System.out.println("== 3.7: „Login/Logout in der Nähe“ entfernt – Migration 3.6.0 → 3.7.1, alte Profile");
		Path d = dir.resolve("mig36");
		Files.createDirectories(d);
		Path f = d.resolve("blazetracker.json");
		// Eine Datei, wie 3.6.0 sie geschrieben hat: mit allen nearby-Schlüsseln und eigenen Werten
		BlazeConfig base = new BlazeConfig();
		base.configVersion = "3.6.0";
		// eine echte 3.6-Datei hat die alten Einmal-Umstellungen längst hinter sich
		base.skinItemsV2 = true;
		base.highlightRarityV2 = true;
		base.accentV3 = true;
		base.gemGoalOn = true;
		base.gemGoalPrice = 121_400_000L;
		base.gemGoalName = "Mine Stufe 8";
		base.presenceHud.x = 0.33f;
		base.waypointHideRadius = 9;
		BlazeConfig.Waypoint w = new BlazeConfig.Waypoint();
		w.name = "Kiste Süd";
		w.world = "randymc.de|minecraft:overworld";
		w.x = -12;
		w.y = 70;
		w.z = 300;
		base.waypoints.add(w);
		base.areaVisible.put("WARZONE", new java.util.HashMap<>(Map.of("nearby", false, "booster", false, "presence", true)));
		base.areaVisible.put("MINE", new java.util.HashMap<>(Map.of("nearby", true, "session", false)));
		JsonObject o = JsonParser.parseString(new com.google.gson.Gson().toJson(base)).getAsJsonObject();
		o.addProperty("nearbyEnabled", true);
		o.addProperty("nearbyChat", true);
		o.addProperty("nearbySound", true);
		o.addProperty("nearbySeconds", 120);
		JsonObject nh = new JsonObject();
		nh.addProperty("x", 1.0f);
		nh.addProperty("y", 0.55f);
		nh.addProperty("scale", 1.0f);
		nh.addProperty("visible", true);
		o.add("nearbyHud", nh);
		String old = new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(o);
		Files.writeString(f, old, StandardCharsets.UTF_8);

		BlazeConfig.useFile(f);
		BlazeConfig c = BlazeConfig.get();
		Path backup = d.resolve("blazetracker-backup-vor-3.7.1.json");
		check(Files.exists(backup) && Files.readString(backup, StandardCharsets.UTF_8).equals(old),
				"Sicherung blazetracker-backup-vor-3.7.1.json = alte Datei, unverändert (mit nearby-Schlüsseln)");
		check("3.7.1".equals(c.configVersion), "configVersion ist danach 3.7.1");
		c.save();
		String saved = Files.readString(f, StandardCharsets.UTF_8);
		JsonObject before = JsonParser.parseString(old).getAsJsonObject();
		JsonObject after = JsonParser.parseString(saved).getAsJsonObject();
		List<String> left = new ArrayList<>();
		for (String k : NEARBY_KEYS) if (after.has(k)) left.add(k);
		check(left.isEmpty() && !saved.contains("nearby"), "Alle nearby-Schlüssel sind weg" + (left.isEmpty() ? "" : ": " + left));
		JsonObject av = after.getAsJsonObject("areaVisible");
		check(!av.getAsJsonObject("WARZONE").has("nearby") && !av.getAsJsonObject("MINE").has("nearby"),
				"areaVisible: „nearby“ in allen Bereichen entfernt");
		check(!av.getAsJsonObject("WARZONE").get("booster").getAsBoolean() && av.getAsJsonObject("WARZONE").get("presence").getAsBoolean()
				&& !av.getAsJsonObject("MINE").get("session").getAsBoolean(),
				"areaVisible: andere Werte bleiben (Warzone: Booster aus, Meldungen an · Mine: Session aus)");
		List<String> changed = new ArrayList<>();
		for (Map.Entry<String, JsonElement> e : before.entrySet()) {
			String k = e.getKey();
			if (k.equals("configVersion") || k.equals("areaVisible") || NEARBY_KEYS.contains(k)) continue;
			if (!e.getValue().equals(after.get(k))) changed.add(k);
		}
		check(changed.isEmpty(), "Alle " + (before.size() - 2 - NEARBY_KEYS.size()) + " übrigen alten Werte bleiben erhalten"
				+ (changed.isEmpty() ? "" : " – geändert: " + changed));
		check(c.gemGoalOn && c.gemGoalPrice == 121_400_000L && "Mine Stufe 8".equals(c.gemGoalName), "Gem-Ziel bleibt (121,4 Mio, Mine Stufe 8)");
		check(c.waypoints.size() == 1 && "Kiste Süd".equals(c.waypoints.get(0).name) && c.waypointHideRadius == 9, "Waypoints bleiben");
		check(c.presenceHud.x == 0.33f && c.presenceHud.visible, "„Meldungen“-Anzeige bleibt (Position, sichtbar)");
		// Zweiter Start: keine erneute Migration, Sicherung bleibt
		String bak = Files.readString(backup);
		BlazeConfig.useFile(f);
		check(Files.readString(backup).equals(bak) && "3.7.1".equals(BlazeConfig.get().configVersion), "Zweiter Start: Sicherung bleibt, keine neue Migration");

		// Altes Profil (3.6) mit nearby-Werten importieren
		BlazeConfig.useFile(dir.resolve("profil37").resolve("blazetracker.json"));
		BlazeConfig p = BlazeConfig.get();
		JsonObject prof = Profiles.capture(p, EnumSet.allOf(Profiles.Section.class), "Alt 3.6");
		JsonObject data = prof.getAsJsonObject("data");
		JsonObject hudPos = new JsonObject();
		hudPos.addProperty("x", 0.9f);
		hudPos.addProperty("y", 0.5f);
		hudPos.addProperty("scale", 1.2f);
		data.getAsJsonObject("hud").add("nearbyHud", hudPos);
		data.getAsJsonObject("look").getAsJsonObject("hudStyles").add("nearbyHud", com.google.gson.JsonNull.INSTANCE);
		JsonObject mod = data.getAsJsonObject("modules");
		mod.addProperty("nearbyEnabled", true);
		mod.addProperty("nearbyChat", true);
		mod.addProperty("nearbySound", true);
		mod.getAsJsonObject("hudVisible").addProperty("nearbyHud", true);
		JsonObject avp = new JsonObject();
		JsonObject wz = new JsonObject();
		wz.addProperty("nearby", true);
		wz.addProperty("booster", false);
		avp.add("WARZONE", wz);
		mod.add("areaVisible", avp);
		String oldCode = Profiles.toJson(prof);
		boolean ok;
		int n = -1;
		String err = "";
		try {
			JsonObject parsed = Profiles.parse(oldCode, 1_000_000);
			n = Profiles.apply(p, parsed, Profiles.sections(parsed));
			ok = n > 0;
		} catch (Exception e) {
			ok = false;
			err = " – " + e;
		}
		check(ok, "Altes Profil mit nearby-Werten lässt sich importieren (" + n + " Werte übernommen)" + err);
		check(!p.areaVisible.get("WARZONE").containsKey("nearby") && Boolean.FALSE.equals(p.areaVisible.get("WARZONE").get("booster")),
				"Import: „nearby“ in der Bereichs-Sichtbarkeit wird übergangen, Booster aus wird übernommen");
		String newCode = Profiles.toJson(Profiles.capture(p, EnumSet.allOf(Profiles.Section.class), "Neu 3.7"));
		check(!newCode.contains("nearby"), "Neuer Export enthält keine nearby-Werte");
		boolean gone = true;
		for (String cls : List.of("de.blazetracker.NearbyPlayers", "de.blazetracker.NearbyHud")) {
			try {
				Class.forName(cls);
				gone = false;
			} catch (ClassNotFoundException e) {
				// erwartet
			}
		}
		check(gone, "Klassen NearbyPlayers und NearbyHud gibt es nicht mehr");
	}
}
