package de.blazetracker;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class BlazeConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	/** Config-Datei; wird erst beim ersten Zugriff bestimmt (Tests setzen sie mit {@link #useFile}). */
	private static Path file;

	private static Path FILE() {
		if (file == null) file = FabricLoader.getInstance().getConfigDir().resolve("blazetracker.json");
		return file;
	}

	/** Nur für Tests ohne Spiel: andere Config-Datei verwenden. */
	static void useFile(Path p) {
		file = p;
		instance = null;
	}

	public static final float MIN_SCALE = 0.5f;
	public static final float MAX_SCALE = 5.0f;

	/** Position (Anteil der Bildschirmbreite/-höhe 0..1), Größe und Sichtbarkeit einer Anzeige. */
	public static class HudPos {
		public float x, y, scale;
		public boolean visible = true;
		/** Eigenes Aussehen dieser Anzeige (null = globales Aussehen). */
		public Style style;
		private transient float dx, dy, dScale;

		public HudPos(float x, float y, float scale) {
			this.x = dx = x;
			this.y = dy = y;
			this.scale = dScale = scale;
		}

		public void reset() {
			x = dx; y = dy; scale = dScale;
		}

		void defaultsFrom(HudPos d) {
			dx = d.dx; dy = d.dy; dScale = d.dScale;
		}

		public void clamp() {
			if (style != null) style.clamp();
			x = Math.clamp(x, 0f, 1f);
			y = Math.clamp(y, 0f, 1f);
			scale = Math.clamp(scale, MIN_SCALE, MAX_SCALE);
		}
	}

	/** Aussehen der Overlays und des Menüs. Farben als 0xRRGGBB. */
	public static class Style {
		public int font = 0;             // Index in FontChoice
		public boolean shadow = true;
		public boolean rounded = true;
		public boolean border = false;
		public int labelColor = 0xFFAA00;
		public int valueColor = 0xFFFFFF;
		public int bgColor = 0x101218;
		public int bgAlpha = 60;         // 0..100 %
		public int borderColor = 0xFFAA00;
		public int accentColor = 0x3FE0FF; // Menü-Akzent (3.0: RandyMC-Türkis)
		public int menuAlpha = 90;       // 0..100 %
		// weitere Text-Rollen und Innenabstand (seit 2.16)
		public int mutedColor = 0xA0A4AE;
		public int successColor = 0x55FF55;
		public int warnColor = 0xFF5555;
		public int timeColor = 0xFFFF55;
		public int padding = 4;

		public Style copy() {
			return GSON.fromJson(GSON.toJson(this), Style.class);
		}

		public void clamp() {
			font = Math.clamp(font, 0, FontChoice.values().length - 1);
			bgAlpha = Math.clamp(bgAlpha, 0, 100);
			menuAlpha = Math.clamp(menuAlpha, 20, 100);
			padding = Math.clamp(padding, 0, 12);
		}
	}

	/** Ein Item-Aussehen, für das die Server-Textur ausgeschaltet ist. */
	public static class TextureEntry {
		public String key;
		public String item;
		public String name;

		public TextureEntry(String key, String item, String name) {
			this.key = key; this.item = item; this.name = name;
		}
	}

	/** Ein Block, der hervorgehoben wird, mit Preis in Dollar. */
	public static class BlockPrice {
		public String block;
		public int price;
		public boolean highlight = true;
		/** Ton beim Abbauen dieses Blocks (Haken in der Block-Liste). */
		public boolean sound = false;

		public BlockPrice(String block, int price) {
			this.block = block; this.price = price;
		}
	}

	/** Gesperrte Inventar-Slots (0–8 Hotbar, 9–35 Inventar, 40 Zweithand). */
	public List<Integer> lockedSlots = new ArrayList<>();
	/** Unter dieser Haltbarkeit (in %) können gesperrte Werkzeuge nicht mehr benutzt werden. */
	public int lockMinDurability = 5;

	/** Gegner-Team: Name, Farbe (0xRRGGBB) und Spieler. */
	public static class EnemyTeam {
		public String name = "Gegner";
		public int color = 0xFF5555;
		public List<String> players = new ArrayList<>();
	}

	public List<EnemyTeam> enemyTeams = new ArrayList<>();
	/** Eigenes Team (für /team und grüne Namen in der Tab-Liste). */
	public EnemyTeam myTeam = defaultMyTeam();
	/** Crafting-Planer: Wiki-IDs der Items, die gecraftet werden sollen. */
	public List<String> craftTargets = new ArrayList<>();

	/** Waypoint (z. B. Kisten-Spot). world = Server + Dimension. */
	public static class Waypoint {
		public String name = "Kiste";
		public String world;
		public int x, y, z;
		public int color = 0xFFAA00;
		public boolean visible = true;
		/** Namensschild über dem Waypoint anzeigen. */
		public boolean showLabel = true;
	}

	public List<Waypoint> waypoints = new ArrayList<>();
	public boolean waypointsShow = true;
	/** Waypoints nur bis zu dieser Entfernung zeigen (0 = immer). */
	public int waypointRange = 0;
	public boolean waypointBeam = true;
	/** Route durch alle Waypoints + grüne Pfeile zur nächsten Kiste. */
	public boolean waypointRoute = true;
	/** Ganze Runde als dünne Linie anzeigen. */
	public boolean waypointRouteAll = true;
	/** Aussehen der Waypoints in der Welt. */
	public boolean waypointBox = true;
	public boolean waypointLabel = true;
	public boolean waypointLabelBg = true;
	public boolean waypointShowDistance = true;
	public int waypointTextScale = 100;      // %
	public int waypointTextColor = -1;       // -1 = Farbe des Waypoints
	public int waypointDefaultColor = 0xFFAA00;
	/** „Besuchte Spots ausblenden“ (bis 3.1 „Leere Spots ausblenden“): kommt man näher als {@link #waypointHideRadius}
	 *  Blöcke an einen Waypoint, verschwindet er für {@link #waypointHideSeconds} Sekunden. */
	public boolean waypointHideEmpty = true;
	/** 3.2: Standard 10 Blöcke (bis 3.1: 5). */
	public int waypointHideRadius = 10;
	public int waypointHideSeconds = 60;
	/** 3.2: „Gilt für“ – ALL = alle Spots (auch mit Kiste), EMPTY = nur Spots ohne Kiste (Verhalten von 3.1). */
	public String waypointHideMode = "ALL";
	/** 3.2: nur in der Warzone ausblenden. */
	public boolean waypointHideOnlyWarzone = true;
	/** Prüfsumme der mit dem Mod mitgelieferten Waypoints, die schon übernommen wurden ("" = noch nie). */
	public String bundledWaypoints = "";
	/** Schon einmal angebotene mitgelieferte Stellen („welt|x|y|z“) – einmal gelöscht, kommen sie auch mit neuen Mod-Versionen nicht wieder. */
	public List<String> bundledSeen = new ArrayList<>();
	/** Eigene Route je Welt (Reihenfolge der Kisten als x,y,z). Fehlt sie, wird automatisch geplant. */
	public java.util.Map<String, List<int[]>> routeOrder = new java.util.HashMap<>();

	/** Case-Tracker: Seltenheit → Anzahl, welche Zeilen angezeigt werden. */
	public java.util.Map<String, Integer> caseCounts = new java.util.HashMap<>();
	public java.util.Map<String, Boolean> caseShown = new java.util.HashMap<>();
	/** Nur in der Warzone zählen. */
	public boolean caseCountWarzoneOnly = true;
	/** Geöffnete Kisten/Enderkisten in der Warzone (unter dem Case-Tracker). */
	public int wzChestsOpened = 0;
	public int wzEnderOpened = 0;
	public boolean caseShowChests = true;
	public boolean caseShowEnder = true;
	public boolean caseShowPerChest = true;
	/** Alarm bei Legendärer Case in einer Kiste. */
	public boolean legendaryAlarm = true;
	public int legendaryAlarmSeconds = 5;

	/** Skins: Item-ID (z. B. diamond_pickaxe) → gewählte Datei (ohne .png), "" = aus. */
	public List<String> skinItems = new ArrayList<>(List.of("diamond_pickaxe", "diamond_sword", "netherite_pickaxe", "netherite_sword"));
	public java.util.Map<String, String> skinSelected = new java.util.HashMap<>();
	/** Items (z. B. wooden_sword), die nur optisch wie verzaubert glitzern – keine echte Verzauberung, kein Tooltip. */
	public List<String> skinGlint = new ArrayList<>();
	/** Einmalig Holzschwert + Lederrüstung zur Skin-Liste hinzugefügt (2.20). */
	public boolean skinItemsV2 = false;

	/** Mining-Session pausiert (Uhr und Gems stehen). */
	public boolean sessionPaused = false;
	/** Meldungs-Chat: wie lange eine Meldung sichtbar bleibt (Sekunden). */
	public int presenceSeconds = 30;
	/** Namensschilder von Gegnern/Teammates einfärben + „| Team“. */
	public boolean nametagMark = true;
	public boolean invSearchEnabled = true;
	public boolean plannerEnabled = true;
	public boolean tooltipValue = true;
	/** Cases in Kisten grell in RGB hervorheben (+ Ton). Seit 2.16: Hauptschalter des Item-Highlights. */
	public boolean caseHighlight = true;
	public boolean caseSound = true;

	/** Eine Item-Highlight-Regel. */
	public static class HighlightRule {
		public String name = "Regel";
		public boolean enabled = true;
		/** Treffer: durch „;“ getrennt – Item-ID (minecraft:experience_bottle), model:… oder Teil des Namens. */
		public String match = "";
		public boolean rgb = true;
		/** "RGB" (Regenbogen), "FIXED" (feste Farbe) oder "RARITY" (Farbe der Seltenheit, z. B. Legendär = gold). */
		public String colorMode;
		public int color = 0xFF55FF;
		public boolean frame = true, fill = true, dot = true;
		/** true = nur in Kisten/Containern, false = auch (dezenter) im eigenen Inventar. */
		public boolean containersOnly = false;
		/** "ALL" oder ein Bereich (Areas.Area). */
		public String area = "ALL";
		/** Hinweis im Action-Bar beim Öffnen; {n} = Anzahl, {name} = Regelname. Leer = kein Hinweis. */
		public String message = "";
		/** "" = kein Ton, builtin:legendary|pling|anvil|bell, file:<name> (config/lenzoqol/sounds/<name>.ogg). */
		public String sound = "";
		/** Ton wiederholen, solange die Kiste offen ist (Sekunden, 0 = einmal). */
		public int soundSeconds = 0;
		/** 3.4: Dauer des Tranks (z. B. „16m“) oben im Slot anzeigen. */
		public boolean showDuration = false;
	}

	public List<HighlightRule> highlightRules;
	/** Einmalig: Case-Regeln auf „Farbe der Seltenheit“ umgestellt. */
	public boolean highlightRarityV2 = false;
	/** 3.0: alter oranger Menü-Akzent wurde einmalig auf Türkis umgestellt. */
	public boolean accentV3 = false;
	/** /skilltree: gemaxte Skills grün, sonst „4/5“ auf dem Slot. */
	public boolean skillTreeMark = true;

	/** Ein gezündeter Chest-Booster (für die History). */
	public static class BoosterUse {
		public long at;
		public String player;
		public String booster;
	}

	public List<BoosterUse> chestHistory = new ArrayList<>();
	public int chestHistoryLines = 10;
	public boolean chestHistoryShowType = true;
	/** Custom-Mob-Modelle ausblenden, echte Mobs + Hitboxen zeigen (Taste). */
	public boolean vanillaMobs = false;
	public boolean vanillaMobsHitbox = true;
	public int vanillaMobsRadius = 3;
	/** Buch-Filter (nur Warzone): ausgewählte Bücher als „kategorie:enchant“. */
	public boolean bookFilterEnabled = true;
	public java.util.Set<String> bookFilter = new java.util.LinkedHashSet<>();

	/** Zähler „Items pro Stunde“ (Angelmine, Island). */
	public static class RateData {
		public java.util.Map<String, Long> counts = new java.util.HashMap<>();
		public long ms = 0;
		public long lastGain = 0;
		public boolean paused = false;
		/** Ausgeblendete Items (Wiki-ID bzw. „books“) – werden weiter gezählt, nur nicht angezeigt. */
		public java.util.Set<String> hidden = new java.util.HashSet<>();
	}

	public RateData fishData = new RateData();
	public RateData islandData = new RateData();
	/** Höchstens so viele Item-Zeilen in den Trackern. */
	public int rateMaxLines = 8;
	public boolean rateShowTotal = true;
	/** Warzone: Kiste erst schließbar, wenn alle Cases raus sind (Smiley entsperrt). */
	public boolean caseLock = true;

	/** Standard-Regeln, übernommen aus den alten Case-Einstellungen. */
	static List<HighlightRule> defaultRules(BlazeConfig old) {
		List<HighlightRule> l = new ArrayList<>();
		HighlightRule leg = new HighlightRule();
		leg.name = "Legendäre Case";
		leg.match = "Legendäre Case";
		leg.message = "★★★ LEGENDÄRE CASE! ★★★";
		leg.color = 0xFFAA00;
		leg.enabled = old.legendaryAlarm;
		leg.sound = "builtin:legendary";
		leg.colorMode = "RARITY";
		leg.soundSeconds = old.legendaryAlarmSeconds;
		l.add(leg);
		HighlightRule cases = new HighlightRule();
		cases.name = "Cases";
		cases.match = "minecraft:dragon_egg; Case";
		cases.colorMode = "RARITY";
		cases.message = old.caseSound ? "⚠ {n} CASES IN DER KISTE! ⚠" : "";
		cases.sound = old.caseSound ? "builtin:pling" : "";
		l.add(cases);
		l.addAll(potionRules());
		return l;
	}

	/** 3.4: Tränke der Stärke, Schnelligkeit und Feuerresistenz – leuchten in Kisten, Minuten stehen oben im Slot. */
	public static List<HighlightRule> potionRules() {
		List<HighlightRule> l = new ArrayList<>();
		String[][] p = {
				{"Trank: Stärke", "effect:minecraft:strength", "FF5555"},
				{"Trank: Speed", "effect:minecraft:speed", "55FFFF"},
				{"Trank: Feuerresistenz", "effect:minecraft:fire_resistance", "FFAA00"}};
		for (String[] e : p) {
			HighlightRule r = new HighlightRule();
			r.name = e[0];
			r.match = e[1];
			r.colorMode = "FIXED";
			r.rgb = false;
			r.color = Integer.parseInt(e[2], 16);
			r.dot = false;
			r.containersOnly = true;
			r.showDuration = true;
			l.add(r);
		}
		return l;
	}

	/** Fehlende Trank-Regeln hinten anhängen (erkannt am Treffer „effect:…“). Rückgabe: wie viele neu. */
	public static int addMissingPotionRules(List<HighlightRule> rules) {
		int n = 0;
		for (HighlightRule p : potionRules()) {
			boolean has = false;
			for (HighlightRule r : rules) if (r != null && r.match != null && r.match.toLowerCase(java.util.Locale.ROOT).contains(p.match)) has = true;
			if (!has) { rules.add(p); n++; }
		}
		return n;
	}

	/** Standard-Regeln (Legendäre Case mit Alarm, Cases) zum erneuten Hinzufügen. */
	public static List<HighlightRule> defaultRulesPublic() {
		BlazeConfig d = new BlazeConfig();
		return defaultRules(d);
	}

	static EnemyTeam defaultMyTeam() {
		EnemyTeam t = new EnemyTeam();
		t.name = "Mein Team";
		t.color = 0x55FF55;
		return t;
	}
	/** Gegner in der Tab-Liste einfärben + Anzahl anzeigen. */
	public boolean tabMarkEnemies = true;
	/** AFK-Spieler in der Tab-Liste ans Ende (rechts) sortieren. */
	public boolean tabAfkRight = true;

	public boolean blockHighlight = false;
	public int highlightRange = 12;
	/** Preisschrift des Block-Highlights. */
	public boolean blockPriceShow = true;
	public int blockPriceColor = 0x55FF55;
	public int blockPriceScale = 100;      // %
	public List<BlockPrice> blockPrices = defaultBlockPrices();
	/** Ton für abgebaute Blöcke mit Haken (Schlüssel wie bei Item-Highlight, Standard = Legendär-Alarm). */
	public String blockBreakSound = "builtin:legendary";

	static List<BlockPrice> defaultBlockPrices() {
		List<BlockPrice> l = new ArrayList<>();
		l.add(new BlockPrice("minecraft:lapis_ore", 75));
		l.add(new BlockPrice("minecraft:deepslate_lapis_ore", 75));
		l.add(new BlockPrice("minecraft:gold_ore", 121));
		l.add(new BlockPrice("minecraft:deepslate_gold_ore", 121));
		return l;
	}

	/** Wird nur bei offenem Inventar angezeigt. */
	public HudPos inventoryHud = new HudPos(0.70f, 0.42f, 1.2f);
	public HudPos boosterHud = new HudPos(0.01f, 0.55f, 1.2f);
	public HudPos kitHud = new HudPos(0.01f, 0.72f, 1.2f);
	/** Rechts oben (wird an den Bildschirmrand geschoben). */
	public HudPos sessionHud = new HudPos(1.0f, 0.06f, 1.2f);
	public HudPos durabilityHud = new HudPos(0.68f, 0.80f, 1.2f);
	public HudPos boosterTimersHud = new HudPos(0.01f, 0.22f, 1.2f);
	public HudPos presenceHud = new HudPos(1.0f, 0.36f, 1.0f);
	public HudPos chestHistoryHud = new HudPos(0.01f, 0.62f, 1.0f);
	public HudPos caseHud = new HudPos(0.01f, 0.30f, 1.1f);
	public HudPos fishHud = new HudPos(0.01f, 0.45f, 1.1f);
	public HudPos islandHud = new HudPos(0.01f, 0.45f, 1.1f);

	/** Mining-Session (bleibt über Neustarts erhalten, bis zurückgesetzt). */
	public long sessionGems = 0;
	public int sessionChests = 0;
	public long sessionMs = 0;
	public long sessionLastGain = 0;
	/** Gems der Session je Item-ID (für „Gems/h nach Erz“). */
	public java.util.Map<String, Long> sessionByItem = new java.util.HashMap<>();
	public boolean sessionBreakdown = true;
	public int sessionBreakdownLines = 5;
	public boolean sessionBreakdownRest = true;
	public boolean sessionBreakdownPercent = true;
	/** Leistungsmodus: weniger Updates, keine Partikel, einfachere Leucht-Linien. */
	public boolean performanceMode = false;
	/** Nach so vielen Sekunden ohne neue Items/Kisten stoppt die Uhr. */
	public int sessionAfkSeconds = 120;

	/** Kit-Timer: Wartezeit in Sekunden, Ende (System-Zeit in ms), zuletzt abgeholtes Kit. */
	public int kitSeconds = 60;
	public long kitEnd = 0;
	public String kitName;

	/** Booster: Dauer in Sekunden, Ende (System-Zeit in ms), wer ihn gezündet hat. */
	public int boosterSeconds = 180;
	/** Alle Booster-Timer: Typ → Ende (System-Zeit ms) und wer ihn gezündet hat. */
	public java.util.Map<String, Long> boosterTimerEnds = new java.util.HashMap<>();
	public java.util.Map<String, String> boosterTimerBy = new java.util.HashMap<>();
	/** Restzeiten unter der Tab-Liste anzeigen. */
	public boolean boosterInTab = true;
	/** Bereich → Anzeige → sichtbar. */
	public java.util.Map<String, java.util.Map<String, Boolean>> areaVisible = new java.util.HashMap<>();
	/** "AUTO" oder ein fester Bereich (Areas.Area). */
	public String areaOverride = "AUTO";
	/** Anzeige ausblenden, wenn so viele Minuten kein Booster lief (0 = nie ausblenden). */
	public int boosterHideMinutes = 20;
	public long boosterEnd = 0;
	public String boosterBy;
	public String boosterType;
	public Style style = new Style();
	public List<TextureEntry> vanillaTextures = new ArrayList<>();


	private static BlazeConfig instance;

	public static BlazeConfig get() {
		if (instance == null) load();
		return instance;
	}

	// ------------------------------------------------------------------ 3.0

	/** Statistik des Wellen-Trackers (Session bzw. gesamt bzw. je Insel). Index 0 der Arrays = Welle 1. */
	public static class WaveStats {
		public int waves, runs, aborts;
		public long lastRunMs, bestRunMs, sumRunMs;
		public long[] waveSumMs = new long[WaveMachine.MAX_WAVES];
		public long[] waveBestMs = new long[WaveMachine.MAX_WAVES];
		public int[] waveCount = new int[WaveMachine.MAX_WAVES];
		/** Aktive Zeit (Kampf + Wartezeit, ohne AFK) für Runs/h. */
		public long activeMs;
		public long waitSumMs;
		public int waitCount;

		void fix() {
			if (waveSumMs == null || waveSumMs.length < WaveMachine.MAX_WAVES) waveSumMs = java.util.Arrays.copyOf(waveSumMs == null ? new long[0] : waveSumMs, WaveMachine.MAX_WAVES);
			if (waveBestMs == null || waveBestMs.length < WaveMachine.MAX_WAVES) waveBestMs = java.util.Arrays.copyOf(waveBestMs == null ? new long[0] : waveBestMs, WaveMachine.MAX_WAVES);
			if (waveCount == null || waveCount.length < WaveMachine.MAX_WAVES) waveCount = java.util.Arrays.copyOf(waveCount == null ? new int[0] : waveCount, WaveMachine.MAX_WAVES);
		}

		public long avgRunMs() {
			return runs == 0 ? 0 : sumRunMs / runs;
		}

		public long avgWaveMs(int i) {
			return waveCount[i] == 0 ? 0 : waveSumMs[i] / waveCount[i];
		}
	}

	/** Ein Run im Verlauf (letzte 20). */
	public static class WaveRun {
		public long at;
		public int island;
		public long totalMs;
		public long[] wavesMs;
	}

	public WaveStats waveSession = new WaveStats();
	public WaveStats waveTotal = new WaveStats();
	/** Gesamt je Insel-Nummer (nur wenn die Insel erkannt wird). */
	public java.util.Map<String, WaveStats> waveByIsland = new java.util.HashMap<>();
	public List<WaveRun> waveHistory = new ArrayList<>();
	public boolean wavePaused = false;
	public boolean waveChat = true;
	public boolean waveBestSound = false;
	public boolean waveLineCurrent = true, waveLineRun = true, waveLineWaves = true, waveLineTotals = true;
	public HudPos waveHud = new HudPos(0.01f, 0.30f, 1.0f);
	// ---- 3.0: Skill-XP (aus dem Menü „Skills & Level“)
	/** Ein Messpunkt aus dem Skills-Menü. */
	public static class SkillPoint {
		public long at;
		public int level;
		public long exp, need;
		/** Gewonnen seit dem vorigen Messpunkt. */
		public long gained;
		public boolean estimated;
	}

	public static class SkillData {
		/** Letzter Messpunkt (-1 = noch nie gelesen). */
		public int level = -1;
		public long exp, need, at;
		/** Benötigte EXP je Level, sobald einmal gesehen. */
		public java.util.Map<Integer, Long> needs = new java.util.HashMap<>();
		public List<SkillPoint> points = new ArrayList<>();
		/** Live-Gewinne aus dem Chat seit dem letzten Messpunkt. */
		public long liveXp;
		/** Level-Ups aus der Sidebar seit dem letzten Messpunkt. */
		public int liveLevels;
		public long sessionXp, sessionMs, sessionStart;
		public boolean sessionEstimated;
		public long totalXp;
		/** Ziel-Level (0 = keins). */
		public int target;
		/** Zeile im HUD zeigen. */
		public boolean hud = true;
		/** Die Sidebar-Zeile „Level: n“ passt im Bereich dieses Skills zum Menü-Level (dann taugt sie für Level-Ups). */
		public boolean sidebarLinked;
		/** Zeitpunkt des letzten Session-Resets bzw. des Messpunkts davor (für „≈“). */
		public long baseAt;

		void fix() {
			if (needs == null) needs = new java.util.HashMap<>();
			needs.values().removeIf(v -> v == null || v <= 0);
			if (points == null) points = new ArrayList<>();
			points.removeIf(java.util.Objects::isNull);
			target = Math.clamp(target, 0, 1000);
		}
	}

	/** Je Skill („PvE“, „Mining“, „Fishing“). */
	public java.util.Map<String, SkillData> skills = new java.util.LinkedHashMap<>();
	public boolean skillShowAll = false;
	/** XP/h über echte Zeit statt über die Zeit im passenden Bereich. */
	public boolean skillRealTime = false;
	public HudPos skillHud = new HudPos(1.0f, 0.70f, 1.0f);
	// ---- 3.0: Menü + HUD im Chat
	/** Anzeigen im Chat/Esc-Menü verschieben, skalieren, ausblenden. */
	public boolean hudEditInScreens = true;
	/** Menü: helleres Glas. */
	public boolean menuLight = false;
	/** Schon geöffnete Karten (dann kein „NEU“ mehr). */
	public java.util.Set<String> seenCards = new java.util.HashSet<>();
	/** Menü-Gedächtnis: Kategorie, Tab, Scroll-Position. */
	public String menuCategory = "PVE";
	public String menuTab = "MODS";
	public int menuScroll = 0;

	// ---- 3.0: Werkzeug-Aussehen
	/** Schnellregel: Quell-Material → Ziel-Material (z. B. wooden → netherite). */
	public java.util.Map<String, String> toolLookMaterial = new java.util.HashMap<>();
	/** Feineinstellung je Werkzeug (z. B. wooden_sword → diamond oder „original“), überschreibt die Schnellregel. */
	public java.util.Map<String, String> toolLookItem = new java.util.HashMap<>();
	/** Auch Server-Items (eigenes Modell) umfärben. */
	public boolean toolLookServerItems = false;
	/** Chance des Enchants im Item-Tooltip („Doppelfang V  (35,4 %)“). */
	public boolean enchantChanceTooltip = true;

	// ---- 3.2: Buch-Stufe im Slot
	/** Stufe eines Verzauberungsbuchs als römische Zahl im Slot. */
	public boolean bookLevelShow = true;
	/** Auch in der Hotbar. */
	public boolean bookLevelHotbar = true;
	/** 3.3: Farbe der Zahl: „BOOK“ (wie die Schrift auf dem Buch), „RARITY“ (Seltenheitsfarbe) oder „WHITE“. */
	public String bookLevelColor = "BOOK";
	/** Bis 3.2: „Immer weiß“. Wird beim Update in {@link #bookLevelColor} übernommen und danach nicht mehr gespeichert. */
	public Boolean bookLevelWhite;

	// ---- 3.3: Discord-Link-Erinnerung (nur im eigenen Chat, nichts geht an den Server)
	public boolean discordRemind = true;
	/** Abstand in Minuten Spielzeit (5–120). */
	public int discordRemindMinutes = 30;
	public String discordRemindLink = "https://discord.gg/RandyMC";
	public String discordRemindText = "Komm auf unseren Discord:";
	public boolean discordRemindOnlyRandy = true;
	public boolean discordRemindSound = false;

	// ---- 3.3: Buch-Animation auf den Islands
	public boolean bookAnim = true;
	/** Verzauberungen, die die Animation auslösen (Namen aus den Wiki-Daten). */
	public List<String> bookAnimBooks = new ArrayList<>(List.of("Löwenherz", "Seelenschild"));
	/** Ab dieser Stufe (1–10). */
	public int bookAnimMinLevel = 1;
	/** „builtin:bassdrop“, „builtin:legendary“, „builtin:pling“, „builtin:bell“, „builtin:anvil“, „file:name“ oder „“ (kein Ton). */
	public String bookAnimSound = "builtin:bassdrop";
	/** Lautstärke 0–100 %. */
	public int bookAnimVolume = 100;
	/** Dauer in Zehntelsekunden (20–60). */
	public int bookAnimDuration = 35;
	/** Größe in Prozent (50–150). */
	public int bookAnimSize = 100;
	/** Menge der Items: „FEW“, „NORMAL“, „MANY“. */
	public String bookAnimAmount = "NORMAL";
	public boolean bookAnimDim = true;
	public boolean bookAnimAnywhere = false;

	// ---- 3.5: Gem-Ziel-Leiste oben in der Mitte (liest nur das Scoreboard, rein optisch)
	/** Ein weiteres Ziel für „Nächstes Ziel“. */
	public static class GemGoalEntry {
		public String name = "";
		public long price;

		public GemGoalEntry(String name, long price) {
			this.name = name;
			this.price = price;
		}
	}

	/** Aus, bis ein Preis eingetragen ist – der erste gültige Preis schaltet die Leiste an. */
	public boolean gemGoalOn = false;
	/** Mine-Preis in Gems (0 = keins). */
	public long gemGoalPrice = 0;
	/** Eigener Name für die Kopfzeile (max. 24 Zeichen), leer = „Gem-Ziel“. */
	public String gemGoalName = "";
	/** Weitere Ziele (Knopf „Nächstes Ziel“, kein automatisches Weiterschalten). */
	public List<GemGoalEntry> gemGoalQueue = new ArrayList<>();
	/** Position: x = Mitte der Leiste (Anteil der Breite), Standard oben mittig unter den Bossleisten. */
	public HudPos gemGoalHud = new HudPos(0.5f, 0f, 1.0f);
	public boolean gemShowNumber = true;
	public boolean gemShowPercent = true;
	public boolean gemShowRest = true;
	public boolean gemShowHeader = true;
	public boolean gemAvoidBossbars = true;
	/** Farbschema: „GOLD“, „EMERALD“, „DIAMOND“, „RAINBOW“ oder „CUSTOM“ (dann {@link #gemColor}). */
	public String gemScheme = "GOLD";
	public int gemColor = 0xFFAA00;
	public boolean gemAnim = true;
	public boolean gemRain = true;
	/** Menge: „FEW“, „NORMAL“, „MANY“. */
	public String gemAmount = "NORMAL";
	/** Fallhöhe: „SHORT“ (¼ Bildschirm), „HALF“, „FULL“. */
	public String gemFall = "SHORT";
	/** Regen auch über Menüs (dann halb so viel). */
	public boolean gemRainMenus = true;
	public boolean gemMilestonesOn = true;
	public boolean gemSoundOn = true;
	/** „builtin:coins“ (XP-Pling + Amethyst; eigene gems.ogg hat Vorrang) oder ein Ton wie beim Item-Highlight. */
	public String gemSound = "builtin:coins";
	/** Lautstärke 0–100 %. */
	public int gemVolume = 80;
	/** Bei weniger Gems kurz klein rot „−X“. */
	public boolean gemShowLoss = false;
	/** Zuletzt gelesener Wert (für „zuletzt“, z. B. in der Lobby), -1 = noch nie. */
	public long gemLastValue = -1;
	/** Schon gefeierte Meilensteine des aktuellen Ziels (Bit 0 = 25 % … Bit 4 = 100 %). */
	public int gemMilestones = 0;

	/** Mod-Version, mit der die Datei zuletzt gespeichert wurde (für Sicherungen beim Update). */
	public String configVersion = "";

	/** Einmalige Anpassungen beim Update von {@code from} (alte configVersion, "" = sehr alt) auf diese Version. */
	static void migrate(BlazeConfig c, String from) {
		// 3.2: „Besuchte Spots ausblenden“ – der alte Standard 5 Blöcke wird 10, selbst eingestellte Werte bleiben
		if (olderThan(from, "3.2.0") && c.waypointHideRadius == 5) c.waypointHideRadius = 10;
		// 3.3: Gruppen-Modul entfernt – „group“/„groupHud“ fallen beim Laden schon weg (keine Felder mehr),
		// die Sichtbarkeit je Bereich ist aber eine Map und muss ausdrücklich bereinigt werden
		if (c.areaVisible != null) for (var m : c.areaVisible.values()) if (m != null) m.remove("group");
		// 3.3: „Immer weiß“ → „Farbe: Weiß“, sonst „Wie das Buch“
		if (c.bookLevelWhite != null) {
			c.bookLevelColor = c.bookLevelWhite ? "WHITE" : "BOOK";
			c.bookLevelWhite = null;
		}
		// 3.4: Trank-Regeln (Stärke, Speed, Feuerresistenz) einmalig ergänzen – eigene Regeln bleiben
		if (olderThan(from, "3.4.0") && c.highlightRules != null) addMissingPotionRules(c.highlightRules);
		// 3.5: Gem-Ziel ist neu und aus, bis ein Preis eingetragen ist
		if (olderThan(from, "3.5.0")) {
			if (c.gemGoalPrice <= 0) c.gemGoalOn = false;
			c.gemMilestones = 0;
		}
		// 3.6: Invis-Raketen sind neu – die Standardwerte kommen aus den Feldern (an, 50 pro Partikel, höchstens 200
		// gleichzeitig); nichts Altes wird geändert
		// 3.7: „Login/Logout in der Nähe“ entfernt – die alten Schlüssel (nearbyEnabled, nearbyChat, nearbySound,
		// nearbySeconds, nearbyHud) fallen beim Laden weg (keine Felder mehr), die Sichtbarkeit je Bereich wird bereinigt
		if (c.areaVisible != null) for (var m : c.areaVisible.values()) if (m != null) m.remove("nearby");
		// 3.7.1: „Kisten-Leuchten“ (Rahmen und Feuerpartikel an Warzone-Kisten) und „Invis-Raketen“ entfernt – die alten
		// Schlüssel (wzChestGlow, wzChestFlames, wzChestRange, invisRockets*) fallen beim Laden weg (keine Felder mehr)
	}

	/** Versionsvergleich „3.1.0“ &lt; „3.2.0“; leer oder unlesbar zählt als älter. */
	static boolean olderThan(String v, String ref) {
		int[] a = parseVersion(v), b = parseVersion(ref);
		if (a == null) return true;
		for (int i = 0; i < Math.max(a.length, b.length); i++) {
			int x = i < a.length ? a[i] : 0, y = i < b.length ? b[i] : 0;
			if (x != y) return x < y;
		}
		return false;
	}

	private static int[] parseVersion(String v) {
		if (v == null) return null;
		String core = v.strip().split("[-+ ]", 2)[0];
		if (core.isEmpty()) return null;
		String[] parts = core.split("\\.");
		int[] out = new int[parts.length];
		try {
			for (int i = 0; i < parts.length; i++) out[i] = Integer.parseInt(parts[i]);
		} catch (NumberFormatException e) {
			return null;
		}
		return out;
	}

	/** Nur für Tests ohne Spiel: feste Mod-Version statt FabricLoader. */
	static String versionOverride;

	public static String modVersion() {
		if (versionOverride != null) return versionOverride;
		return FabricLoader.getInstance().getModContainer(BlazeTrackerClient.MOD_ID)
				.map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("?");
	}

	/** Kopie der aktuellen Datei anlegen (wird nie überschrieben, falls schon vorhanden). */
	private static void backup(String suffix) {
		try {
			Path b = FILE().resolveSibling("blazetracker-" + suffix.replaceAll("[^A-Za-z0-9._-]", "_") + ".json");
			if (Files.exists(FILE()) && !Files.exists(b)) Files.copy(FILE(), b);
		} catch (IOException e) {
			BlazeTrackerClient.LOGGER.warn("Konnte Sicherung nicht anlegen", e);
		}
	}

	/** Pfad der Config-Datei. */
	public static Path file() {
		return FILE();
	}

	public static Path backupDir() {
		return FILE().resolveSibling("lenzoqol").resolve("backups");
	}

	/** Jetzt speichern und eine Sicherung anlegen (z. B. vor Profil-Import). Rückgabe: Sicherungsdatei oder null. */
	public static Path backupNow(String reason) {
		get().save();
		try {
			Files.createDirectories(backupDir());
			String ts = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
			Path b = backupDir().resolve("blazetracker-" + ts + "-" + reason.replaceAll("[^A-Za-z0-9._-]", "_") + ".json");
			if (Files.exists(FILE())) Files.copy(FILE(), b, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			return b;
		} catch (IOException e) {
			BlazeTrackerClient.LOGGER.warn("Konnte Sicherung nicht anlegen", e);
			return null;
		}
	}

	/** Alle Sicherungen (automatische beim Update + vor Profil-Import/Wiederherstellen), neueste zuerst. */
	public static List<Path> backups() {
		List<Path> out = new ArrayList<>();
		for (Path dir : List.of(FILE().getParent(), backupDir())) {
			if (dir == null || !Files.isDirectory(dir)) continue;
			try (java.util.stream.Stream<Path> s = Files.list(dir)) {
				s.filter(f -> {
					String n = f.getFileName().toString();
					return n.startsWith("blazetracker-") && n.endsWith(".json") && Files.isRegularFile(f);
				}).forEach(out::add);
			} catch (IOException ignored) {
			}
		}
		out.sort((a, b) -> {
			try {
				return Files.getLastModifiedTime(b).compareTo(Files.getLastModifiedTime(a));
			} catch (IOException e) {
				return 0;
			}
		});
		return out;
	}

	/**
	 * Sicherung wiederherstellen: vorher den aktuellen Stand sichern, dann die Datei übernehmen und neu laden.
	 * Ist die Sicherung nicht lesbar, bleibt alles wie es ist.
	 */
	public static boolean restore(Path backup) {
		try (Reader r = Files.newBufferedReader(backup)) {
			if (GSON.fromJson(r, BlazeConfig.class) == null) return false;
		} catch (Exception e) {
			BlazeTrackerClient.LOGGER.warn("Sicherung nicht lesbar: {}", backup, e);
			return false;
		}
		backupNow("vor-wiederherstellen");
		try {
			Files.copy(backup, FILE(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			BlazeTrackerClient.LOGGER.warn("Konnte Sicherung nicht wiederherstellen", e);
			return false;
		}
		load();
		get().save();
		get().afterProfileApply();
		return true;
	}

	/** Nach Profil-Import/Wiederherstellen: Werte prüfen und Caches leeren. */
	void afterProfileApply() {
		if (highlightRules == null) highlightRules = new ArrayList<>();
		highlightRules.removeIf(java.util.Objects::isNull);
		if (bookFilter == null) bookFilter = new java.util.LinkedHashSet<>();
		bookFilter.removeIf(java.util.Objects::isNull);
		if (blockPrices == null) blockPrices = defaultBlockPrices();
		blockPrices.removeIf(b -> b == null || b.block == null);
		if (areaVisible == null) areaVisible = new java.util.HashMap<>();
		areaVisible.values().removeIf(java.util.Objects::isNull);
		// Alte Profile: Sichtbarkeit entfernter Module (Gruppe bis 3.2, „In der Nähe“ bis 3.6) nicht übernehmen
		for (var m : areaVisible.values()) { m.remove("group"); m.remove("nearby"); }
		if (style == null) style = new Style();
		if (blockBreakSound == null) blockBreakSound = "builtin:legendary";
		clamp();
		try {
			for (HudBox b : BlazeTrackerClient.ALL_BOXES) b.invalidate();
			BlockHighlighter.markDirty();
			ToolLook.invalidate();
			TextureOverrides.reload();
			UserPack.invalidate();
		} catch (Throwable ignored) {
			// in Tests ohne Minecraft
		}
	}

	public static void load() {
		BlazeConfig defaults = new BlazeConfig();
		instance = defaults;
		if (Files.exists(FILE())) {
			try (Reader r = Files.newBufferedReader(FILE())) {
				BlazeConfig c = GSON.fromJson(r, BlazeConfig.class);
				if (c != null) instance = c;
			} catch (Exception e) {
				// Nicht lesbar: alte Datei sichern, bevor sie beim nächsten Speichern überschrieben wird
				BlazeTrackerClient.LOGGER.warn("Konnte Blaze-Tracker-Config nicht laden – Sicherung angelegt", e);
				backup("defekt-" + System.currentTimeMillis());
			}
		}
		// Beim Mod-Update erst eine Sicherung der alten Werte anlegen, dann migrieren und configVersion erhöhen
		String ver = modVersion();
		if (instance.configVersion == null || !instance.configVersion.equals(ver)) {
			backup("backup-vor-" + ver);
			migrate(instance, instance.configVersion);
			instance.configVersion = ver;
		}
		// Waypoints/Routen: Server-Adresse vereinheitlichen (randymc.de = play.randymc.de = randymc.de:25565)
		if (instance.waypoints != null) for (Waypoint w : instance.waypoints) if (w != null && w.world != null) w.world = Waypoints.normalizeKey(w.world);
		if (instance.routeOrder != null) {
			java.util.Map<String, List<int[]>> ro = new java.util.HashMap<>();
			for (var e : instance.routeOrder.entrySet()) ro.put(Waypoints.normalizeKey(e.getKey()), e.getValue());
			instance.routeOrder = ro;
		}
		if (instance.inventoryHud == null) instance.inventoryHud = defaults.inventoryHud;
		if (instance.boosterHud == null) instance.boosterHud = defaults.boosterHud;
		if (instance.kitHud == null) instance.kitHud = defaults.kitHud;
		if (instance.sessionHud == null) instance.sessionHud = defaults.sessionHud;
		if (instance.durabilityHud == null) instance.durabilityHud = defaults.durabilityHud;
		if (instance.boosterTimersHud == null) instance.boosterTimersHud = defaults.boosterTimersHud;
		if (instance.presenceHud == null) instance.presenceHud = defaults.presenceHud;
		if (instance.caseHud == null) instance.caseHud = defaults.caseHud;
		if (instance.chestHistoryHud == null) instance.chestHistoryHud = defaults.chestHistoryHud;
		instance.chestHistoryHud.defaultsFrom(defaults.chestHistoryHud);
		if (instance.chestHistory == null) instance.chestHistory = new ArrayList<>();
		instance.chestHistory.removeIf(u -> u == null || u.player == null);
		if (instance.fishHud == null) instance.fishHud = defaults.fishHud;
		if (instance.islandHud == null) instance.islandHud = defaults.islandHud;
		instance.fishHud.defaultsFrom(defaults.fishHud);
		instance.islandHud.defaultsFrom(defaults.islandHud);
		for (RateData r : new RateData[]{instance.fishData, instance.islandData}) {
			if (r != null && r.counts == null) r.counts = new java.util.HashMap<>();
			if (r != null && r.hidden == null) r.hidden = new java.util.HashSet<>();
		}
		if (instance.fishData == null) instance.fishData = new RateData();
		if (instance.sessionByItem == null) instance.sessionByItem = new java.util.HashMap<>();
		if (instance.bookFilter == null) instance.bookFilter = new java.util.LinkedHashSet<>();
		if (instance.highlightRules == null) instance.highlightRules = defaultRules(instance);   // Übernahme aus Case-Highlight
		instance.highlightRules.removeIf(java.util.Objects::isNull);
		for (HighlightRule r : instance.highlightRules) {
			if (r.match == null) r.match = "";
			if (r.name == null) r.name = "Regel";
			if (r.area == null) r.area = "ALL";
			if (r.message == null) r.message = "";
			if (r.sound == null) r.sound = "";
			if (r.colorMode == null) r.colorMode = r.rgb ? "RGB" : "FIXED";
		}
		if (!instance.highlightRarityV2) {
			for (HighlightRule r : instance.highlightRules) {
				String m = r.match.toLowerCase(java.util.Locale.ROOT);
				if (m.contains("case") || m.contains("dragon_egg")) r.colorMode = "RARITY";
			}
			instance.highlightRarityV2 = true;
		}
		// 3.0: neues Menü im RandyMC-Look – der alte Standard-Akzent (Orange) wird einmalig zu Türkis
		if (!instance.accentV3) {
			if (instance.style != null && (instance.style.accentColor & 0xFFFFFF) == 0xFFAA00) instance.style.accentColor = 0x3FE0FF;
			instance.accentV3 = true;
		}
		if (instance.islandData == null) instance.islandData = new RateData();
		instance.caseHud.defaultsFrom(defaults.caseHud);
		if (instance.waypoints == null) instance.waypoints = new ArrayList<>();
		if (instance.routeOrder == null) instance.routeOrder = new java.util.HashMap<>();
		instance.waypoints.removeIf(w -> w == null || w.world == null);
		for (Waypoint w : instance.waypoints) if (w.name == null) w.name = "Kiste";
		if (instance.caseCounts == null) instance.caseCounts = new java.util.HashMap<>();
		if (instance.caseShown == null) instance.caseShown = new java.util.HashMap<>();
		if (instance.skinItems == null) instance.skinItems = defaults.skinItems;
		instance.skinItems.removeIf(java.util.Objects::isNull);
		if (!instance.skinItemsV2) {
			for (String it : List.of("wooden_sword", "leather_helmet", "leather_chestplate", "leather_leggings", "leather_boots"))
				if (!instance.skinItems.contains(it)) instance.skinItems.add(it);
			instance.skinItemsV2 = true;
		}
		if (instance.skinSelected == null) instance.skinSelected = new java.util.HashMap<>();
		if (instance.skinGlint == null) instance.skinGlint = new ArrayList<>();
		instance.skinGlint.removeIf(java.util.Objects::isNull);
		instance.presenceHud.defaultsFrom(defaults.presenceHud);
		instance.boosterTimersHud.defaultsFrom(defaults.boosterTimersHud);
		if (instance.boosterTimerEnds == null) instance.boosterTimerEnds = new java.util.HashMap<>();
		if (instance.boosterTimerBy == null) instance.boosterTimerBy = new java.util.HashMap<>();
		if (instance.areaVisible == null) instance.areaVisible = new java.util.HashMap<>();
		if (instance.areaOverride == null) instance.areaOverride = "AUTO";
		instance.durabilityHud.defaultsFrom(defaults.durabilityHud);
		instance.sessionHud.defaultsFrom(defaults.sessionHud);
		instance.kitHud.defaultsFrom(defaults.kitHud);
		instance.boosterHud.defaultsFrom(defaults.boosterHud);
		if (instance.style == null) instance.style = defaults.style;
		if (instance.enemyTeams == null) instance.enemyTeams = new ArrayList<>();
		if (instance.myTeam == null) instance.myTeam = defaultMyTeam();
		if (instance.myTeam.players == null) instance.myTeam.players = new ArrayList<>();
		if (instance.craftTargets == null) instance.craftTargets = new ArrayList<>();
		instance.enemyTeams.removeIf(t -> t == null);
		for (EnemyTeam t : instance.enemyTeams) {
			if (t.players == null) t.players = new ArrayList<>();
			if (t.name == null) t.name = "Gegner";
		}
		if (instance.lockedSlots == null) instance.lockedSlots = new ArrayList<>();
		instance.lockedSlots.removeIf(java.util.Objects::isNull);
		if (instance.blockPrices == null) instance.blockPrices = defaultBlockPrices();
		instance.blockPrices.removeIf(b -> b == null || b.block == null);
		if (instance.vanillaTextures == null) instance.vanillaTextures = new ArrayList<>();
		instance.vanillaTextures.removeIf(e -> e == null || e.key == null);
		instance.inventoryHud.defaultsFrom(defaults.inventoryHud);
		// 3.0: Wellen-Tracker
		if (instance.waveHud == null) instance.waveHud = defaults.waveHud;
		instance.waveHud.defaultsFrom(defaults.waveHud);
		if (instance.waveSession == null) instance.waveSession = new WaveStats();
		if (instance.waveTotal == null) instance.waveTotal = new WaveStats();
		if (instance.waveByIsland == null) instance.waveByIsland = new java.util.HashMap<>();
		instance.waveByIsland.values().removeIf(java.util.Objects::isNull);
		instance.waveSession.fix();
		instance.waveTotal.fix();
		for (WaveStats w : instance.waveByIsland.values()) w.fix();
		// 3.0: Skill-XP
		if (instance.skillHud == null) instance.skillHud = defaults.skillHud;
		instance.skillHud.defaultsFrom(defaults.skillHud);
		// 3.5: Gem-Ziel
		if (instance.gemGoalHud == null) instance.gemGoalHud = defaults.gemGoalHud;
		instance.gemGoalHud.defaultsFrom(defaults.gemGoalHud);
		if (instance.skills == null) instance.skills = new java.util.LinkedHashMap<>();
		instance.skills.values().removeIf(java.util.Objects::isNull);
		for (SkillData d : instance.skills.values()) d.fix();
		if (instance.seenCards == null) instance.seenCards = new java.util.HashSet<>();
		if (instance.menuCategory == null) instance.menuCategory = "PVE";
		if (instance.menuTab == null) instance.menuTab = "MODS";
		if (instance.toolLookMaterial == null) instance.toolLookMaterial = new java.util.HashMap<>();
		if (instance.toolLookItem == null) instance.toolLookItem = new java.util.HashMap<>();
		instance.toolLookMaterial.entrySet().removeIf(e -> e.getKey() == null || e.getValue() == null);
		instance.toolLookItem.entrySet().removeIf(e -> e.getKey() == null || e.getValue() == null);
		// 3.2
		if (instance.waypointHideMode == null || !(instance.waypointHideMode.equals("ALL") || instance.waypointHideMode.equals("EMPTY")))
			instance.waypointHideMode = "ALL";
		if (instance.waveHistory == null) instance.waveHistory = new ArrayList<>();
		instance.waveHistory.removeIf(r -> r == null || r.wavesMs == null);
		instance.clamp();
	}

	public void clamp() {
		// 3.3: alter Schalter „Immer weiß“ (z. B. aus einem 3.2-Profil) → Farb-Modus; unbekannte Werte → „Wie das Buch“
		if (bookLevelWhite != null) {
			bookLevelColor = bookLevelWhite ? "WHITE" : "BOOK";
			bookLevelWhite = null;
		}
		bookLevelColor = de.blazetracker.books.BookColor.Mode.of(bookLevelColor).name();
		discordRemindMinutes = Math.clamp(discordRemindMinutes, 5, 120);
		if (discordRemindLink == null || discordRemindLink.isBlank()) discordRemindLink = "https://discord.gg/RandyMC";
		if (discordRemindText == null) discordRemindText = "Komm auf unseren Discord:";
		if (bookAnimBooks == null) bookAnimBooks = new ArrayList<>(List.of("Löwenherz", "Seelenschild"));
		bookAnimBooks.removeIf(java.util.Objects::isNull);
		bookAnimMinLevel = Math.clamp(bookAnimMinLevel, 1, 10);
		if (bookAnimSound == null) bookAnimSound = "builtin:bassdrop";
		bookAnimVolume = Math.clamp(bookAnimVolume, 0, 100);
		bookAnimDuration = Math.clamp(bookAnimDuration, 20, 60);
		bookAnimSize = Math.clamp(bookAnimSize, 50, 150);
		if (!"FEW".equals(bookAnimAmount) && !"MANY".equals(bookAnimAmount)) bookAnimAmount = "NORMAL";
		inventoryHud.clamp();
		boosterHud.clamp();
		kitHud.clamp();
		sessionHud.clamp();
		durabilityHud.clamp();
		boosterTimersHud.clamp();
		presenceHud.clamp();
		caseHud.clamp();
		chestHistoryHud.clamp();
		chestHistoryLines = Math.clamp(chestHistoryLines, 1, 20);
		fishHud.clamp();
		islandHud.clamp();
		rateMaxLines = Math.clamp(rateMaxLines, 1, 20);
		vanillaMobsRadius = Math.clamp(vanillaMobsRadius, 1, 8);
		sessionBreakdownLines = Math.clamp(sessionBreakdownLines, 1, 10);
		waypointRange = Math.clamp(waypointRange, 0, 2000);
		waypointTextScale = Math.clamp(waypointTextScale, 50, 400);
		waypointHideRadius = Math.clamp(waypointHideRadius, 2, 32);
		waypointHideSeconds = Math.clamp(waypointHideSeconds, 10, 300);
		if (bundledWaypoints == null) bundledWaypoints = "";
		if (bundledSeen == null) bundledSeen = new ArrayList<>();
		legendaryAlarmSeconds = Math.clamp(legendaryAlarmSeconds, 1, 30);
		sessionAfkSeconds = Math.clamp(sessionAfkSeconds, 10, 3600);
		kitSeconds = Math.clamp(kitSeconds, 1, 86400);
		highlightRange = Math.clamp(highlightRange, 4, 32);
		blockPriceScale = Math.clamp(blockPriceScale, 50, 250);
		presenceSeconds = Math.clamp(presenceSeconds, 5, 600);
		lockMinDurability = Math.clamp(lockMinDurability, 1, 50);
		boosterSeconds = Math.clamp(boosterSeconds, 1, 86400);
		boosterHideMinutes = Math.clamp(boosterHideMinutes, 0, 1440);
		waveHud.clamp();
		skillHud.clamp();
		style.clamp();
		// 3.5: Gem-Ziel
		if (gemGoalHud == null) gemGoalHud = new HudPos(0.5f, 0f, 1.0f);
		gemGoalHud.clamp();
		gemGoalHud.scale = Math.clamp(gemGoalHud.scale, 0.5f, 2.5f);
		if (gemGoalPrice < 0 || gemGoalPrice > de.blazetracker.gem.GemNumber.MAX) gemGoalPrice = 0;
		gemGoalName = cutName(gemGoalName);
		if (gemGoalQueue == null) gemGoalQueue = new ArrayList<>();
		gemGoalQueue.removeIf(e -> e == null || e.price <= 0 || e.price > de.blazetracker.gem.GemNumber.MAX);
		for (GemGoalEntry e : gemGoalQueue) e.name = cutName(e.name);
		while (gemGoalQueue.size() > 10) gemGoalQueue.removeLast();
		if (!java.util.Set.of("GOLD", "EMERALD", "DIAMOND", "RAINBOW", "CUSTOM").contains(gemScheme)) gemScheme = "GOLD";
		gemColor &= 0xFFFFFF;
		if (!"FEW".equals(gemAmount) && !"MANY".equals(gemAmount)) gemAmount = "NORMAL";
		if (!"HALF".equals(gemFall) && !"FULL".equals(gemFall)) gemFall = "SHORT";
		if (gemSound == null) gemSound = "builtin:coins";
		gemVolume = Math.clamp(gemVolume, 0, 100);
		if (gemLastValue < -1 || gemLastValue > de.blazetracker.gem.GemNumber.MAX) gemLastValue = -1;
		gemMilestones &= 0x1F;
	}

	/** Höchstlänge des Ziel-Namens (Gem-Ziel). */
	public static final int GEM_NAME_MAX = 24;

	/** Name für das Gem-Ziel: höchstens 24 Zeichen, nie null. */
	public static String cutName(String s) {
		if (s == null) return "";
		s = s.strip();
		if (s.length() <= GEM_NAME_MAX) return s;
		int end = Character.isHighSurrogate(s.charAt(GEM_NAME_MAX - 1)) ? GEM_NAME_MAX - 1 : GEM_NAME_MAX;
		return s.substring(0, end).strip();
	}

	private static long dirtySince;

	/** Gebündelt speichern (höchstens alle 5 s), z. B. für Zähler. */
	public void saveLater() {
		if (dirtySince == 0) dirtySince = System.currentTimeMillis();
	}

	/** Vom Client-Tick aufgerufen. */
	public static void flushLater() {
		if (dirtySince != 0 && System.currentTimeMillis() - dirtySince > 5000) {
			dirtySince = 0;
			get().save();
		}
	}

	public void save() {
		dirtySince = 0;
		clamp();
		try {
			Files.createDirectories(FILE().getParent());
			try (Writer w = Files.newBufferedWriter(FILE())) {
				GSON.toJson(this, w);
			}
		} catch (IOException e) {
			BlazeTrackerClient.LOGGER.warn("Konnte Blaze-Tracker-Config nicht speichern", e);
		}
	}
}
