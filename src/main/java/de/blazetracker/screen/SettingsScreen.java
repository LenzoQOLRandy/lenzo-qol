package de.blazetracker.screen;

import com.google.gson.JsonObject;
import de.blazetracker.Areas;
import de.blazetracker.BlazeConfig;
import de.blazetracker.CaseLock;
import de.blazetracker.EnchantTooltip;
import de.blazetracker.EnchantWiki;
import de.blazetracker.HudBox;
import de.blazetracker.ItemLock;
import de.blazetracker.Profiles;
import de.blazetracker.SkillMath;
import de.blazetracker.SkillXp;
import de.blazetracker.ToolLook;
import de.blazetracker.WaveTracker;
import de.blazetracker.WaypointRoute;
import de.blazetracker.WaypointShare;
import de.blazetracker.Waypoints;
import de.blazetracker.WikiData;
import de.blazetracker.BlazeTrackerClient;
import de.blazetracker.BlockHighlighter;
import de.blazetracker.FontChoice;
import de.blazetracker.Fmt;
import de.blazetracker.InventoryValueBox;
import de.blazetracker.MiningSession;
import de.blazetracker.TextureOverrides;
import de.blazetracker.ui.ColorSwatch;
import de.blazetracker.ui.FlatButton;
import de.blazetracker.ui.FlatSlider;
import de.blazetracker.ui.FlatToggle;
import de.blazetracker.ui.UiDraw;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import de.blazetracker.gem.GemBar;
import de.blazetracker.gem.GemGoal;
import de.blazetracker.gem.GemNumber;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * Lenzo QOL 3.0 – Mod-Menü (Taste K) im Stil des NoRisk Clients mit RandyMC-Look:
 * Glas-Panel, Seitenleiste mit Kategorien, Tabs in der Kopfzeile, Karten-Raster, Einstellungsseiten mit Unter-Tabs.
 * Alles hier ist reine Anzeige/Einstellung – es wird nichts geklickt, nichts geöffnet und kein Paket gesendet.
 */
public class SettingsScreen extends Screen {
	private static final int[] PALETTE = {
			0xFFFFFF, 0xAAAAAA, 0x555555, 0x101218, 0xFF5555, 0xFFAA00,
			0xFFFF55, 0x55FF55, 0x55FFFF, 0x5599FF, 0xAA55FF, 0xFF77CC};
	private static final Identifier LOGO = Identifier.fromNamespaceAndPath(BlazeTrackerClient.MOD_ID, "textures/gui/randymc_logo.png");
	public static final String CREATOR_CODE = "Creator Code: Lenzo";
	private static final String VERSION_LABEL = "v3.7";

	// ================================================================== Aufbau des Menüs (Kategorien, Karten, Unter-Tabs)

	/** Kategorien der Seitenleiste. */
	private enum Cat {
		PVE("PvE", Items.ZOMBIE_HEAD), PVP("PvP", Items.NETHERITE_SWORD), MINING("Mining", Items.DIAMOND_PICKAXE),
		FISHING("Fishing", Items.FISHING_ROD), QOL("QoL", Items.COMPASS), OPTIK("Optik", Items.PAINTING);

		final String label;
		final ItemStack icon;

		Cat(String l, Item i) {
			label = l;
			icon = new ItemStack(i);
		}
	}

	/** Tabs in der Kopfzeile. */
	private enum Top {
		MODS("MODS"), HUD("HUD"), WAYPOINTS("WAYPOINTS"), PROFILE("PROFILE"), WIKI("WIKI");

		final String label;

		Top(String l) {
			label = l;
		}
	}

	/** Einstellungsseiten (= Unter-Tabs einer Karte). {@code keys}: Suchbegriffe, mit „;“ getrennt. */
	private enum Tab {
		WAVES_HUD("Anzeige", "HUD-Zeilen;Aktuelle Welle;Run-Zeit;Ø je Welle;Session pausieren;Session zurücksetzen"),
		WAVES_STATS("Statistik", "Runs pro Stunde;Wellen pro Stunde;Bestzeit;Durchschnitt;abgebrochene Runs;Wartezeit"),
		WAVES_HISTORY("Verlauf", "letzte 20 Runs;Uhrzeit;W1 W2 W3"),
		WAVES_SETTINGS("Einstellungen", "Chat-Meldung nach jedem Run;Ton bei neuer Bestzeit;Pause-Taste;Statistik löschen"),
		ISLANDTRACK("Island-Tracker", "Belohnungskiste;Items pro Stunde;Bücher;Item-Auswahl"),
		PVEXP("PvE-XP", "Skill-XP;Level-Up;Ziel-Level;Messpunkte;XP pro Stunde"),
		MOBS("Vanilla-Mobs", "Custom-Modelle ausblenden;Hitboxen;Taste F7;echte Mobs"),
		MYTEAM("Team", "Teammates;Team-Mitglieder;/team;Teamfarbe"),
		ENEMIES("Gegner", "Gegner-Teams;/gegner;Gegner im Tab"),
		NAMETAGS("Namensschilder", "Name über dem Kopf;Nametags;Teamfarbe"),
		TABLIST("Tab-Liste", "AFK nach rechts;Booster-Restzeiten;Gegner einfärben"),
		PRESENCE("Meldungen", "Online/Offline-Feed;Meldungs-Chat;Chat 2"),
		CASES("Item-Highlight", "Highlight-Regeln;Seltenheitsfarbe;Töne;Sound-Ordner;XP-Flaschen;RGB"),
		BOOKFILTER("Buch-Filter", "Bücher aussortieren;Bücher leuchten hellgrün;Treffer;Trefferzahl;Stufen-Übersicht"),
		CASELOCK("Case-Sperre", "Kiste erst schließen;alle Cases raus;Smiley"),
		CASETRACKER("Case-Tracker", "Seltenheiten;Total;geöffnete Kisten;Enderkisten;Cases pro Kiste"),
		WAYPOINTS("Waypoints", "Kisten-Spots;Waypoint-Liste;Namensschild;Leuchtstrahl;Alle löschen;Besuchte Spots ausblenden;Leere Spots ausblenden;Gilt für;Nur in der Warzone;Näher als;Weg für;Kiste leer;60 Sekunden"),
		ROUTE("Route", "grüne Pfeile;Route bearbeiten;Ganze Runde;Überspringen;Eigene Route löschen"),
		WPSTYLE("Aussehen", "Block-Rahmen;Schriftgröße;Textfarbe;Farbe neuer Waypoints;Entfernung"),
		WPSHARE("Teilen", "Waypoints exportieren;Waypoints importieren;Code kopieren;Als Datei speichern;LQWP1;Discord;Alle Welten;in den Mod einbauen;LQWB1"),
		CHEST("Status", "Chest-Booster;Restzeit;Endzeit;Zünder;Dauer"),
		CHESTHISTORY("Verlauf", "Chest-Booster-History;letzte Booster;Uhrzeit und Name"),
		SESSION("Mining-Session", "Gems pro Stunde;Aufschlüsselung je Erz;Schatzkisten;Pause;Taste U"),
		DURABILITY("Haltbarkeit", "Restzeit des Werkzeugs;Reparatur ausgelöst"),
		TOOLGUARD("Tool-Schutz", "Haltbarkeits-Schwelle;Nicht mehr abbauen unter"),
		BLOCKS("Blöcke", "Block-Highlight;RGB-Rahmen;Blockpreis;Reichweite;Ton beim Abbauen;Taste B"),
		BLOCKSTYLE("Preis-Schrift", "Preisfarbe;Schriftgröße;Preis anzeigen"),
		MININGXP("Mining-XP", "Skill-XP;Level-Up;Ziel-Level;Messpunkte;XP pro Stunde"),
		GEM_GOAL("Ziel", "Gem-Ziel;Gems;Mine;Mine-Preis;Preis;Ziel;Nächstes Ziel;Fortschritt;Leiste;Prozent;Scoreboard;Diagnose"),
		GEM_LOOK("Anzeige", "Leiste;Fortschritt;Prozent;noch;Größe;Farbschema;Gold;Smaragd;Diamant;Regenbogen;Eigene Farbe;Bossleiste;Überschrift"),
		GEM_ANIM("Animation", "Animation;Regen;Gold-Regen;Hochzählen;Ton;Lautstärke;Meilensteine;Ziel erreicht;Fallhöhe;Menge;testen;Vorschau"),
		FISHTRACK("Angel-Tracker", "geangelte Items;Items pro Stunde;Angelmine"),
		FISHINGXP("Fishing-XP", "Skill-XP;Level-Up;Ziel-Level;Messpunkte;XP pro Stunde"),
		SEARCH("Suche", "Inventar-Suche;Suchleiste;Buch-Kategorien;Treffer;Trefferzahl;Stück;Stufen-Übersicht"),
		DISCORD_ALERT("Booster-Meldung", "Discord;Webhook;Webhook-URL;Booster-Meldung;@everyone;everyone;Benachrichtigung;Doppel-XP;Doppel-Angel;Doppel-Mining;Doppel-Island;Lenzo;Test senden;Zeile prüfen;Mindestabstand"),
		DISCORD_REMIND("Erinnerung", "Discord-Link;Erinnerung;discord.gg;30 Minuten;Link im Chat;nur lokal;Jetzt anzeigen"),
		BOOKANIM("Buch-Animation", "Animation;Löwenherz;Seelenschild;Buch-Animation;Bass;Bass-Drop;Belohnung;Belohnungskiste;Island-Kiste;Ton;Vorschau;Goldbarren"),
		BOOKLEVEL("Buch-Stufe", "römische Zahl;Level im Slot;Buch-Stufe;Stufe im Slot;In der Hotbar;Buchfarbe;Farbe der Zahl;Wie das Buch;Seltenheitsfarbe;Weiß"),
		LOCK("Item-Lock", "Slots sperren;Alle entsperren;rotes X"),
		INVVALUE("Inventarwert", "Gesamtwert;Gems;Preisliste"),
		TOOLTIP("Itemwert im Tooltip", "Wert im Tooltip;Chance im Item-Tooltip;Enchant-Chance"),
		PLANNER("Crafting-Planer", "Rezept;fehlende Zutaten;Plan"),
		BOOSTERTIMERS("Booster-Timer", "Minen-Booster;Angel-Booster;Insel-Booster;XP-Booster;Restzeiten"),
		KIT("Kit-Timer", "Kit abholen;Countdown;Wartezeit"),
		SKILLTREE("Skill Tree", "gemaxte Skills;Stufe auf dem Slot;/skilltree"),
		AREAS("Bereiche", "Mine;Angelmine;Island;Plot;Warzone;Sichtbar in"),
		SKINS("Skins", "eigene PNGs;Island 10;Rüstungs-Aussehen;Skin-Taste O;Skin-Ordner;Glitzern;Verzauberungs-Glanz;Enchant-Glint"),
		TOOLLOOK("Werkzeug-Aussehen", "Material;Netherite;Diamant;Holz;Matrix;Server-Items umfärben"),
		TEXTURES("Server-Texturen", "Server-Textur ausschalten;Taste H"),
		STYLE("Allgemein", "Schriftart;Farben;Hintergrund;Deckkraft;Akzentfarbe"),
		STYLEBOXES("Je Anzeige", "Aussehen je Anzeige;eigenes Aussehen;Größe"),
		PERF("Leistungsmodus", "schwache PCs;weniger Updates;Performance"),
		HUDLIST("Anzeigen", "Position bearbeiten;Taste J;Ausgeblendete wieder einblenden;HUD im Chat/Esc-Menü bearbeiten"),
		PROF_EXPORT("Exportieren", "Profil exportieren;LQCFG1;Profil-Code;HUD-Layout"),
		PROF_IMPORT("Importieren", "Profil importieren;Profil-Code einfügen"),
		PROF_OWN("Eigene Profile", "Profil speichern;Profil laden;umschalten"),
		PROF_BACKUPS("Backups", "Sicherung;Wiederherstellen;automatische Backups"),
		WIKI("Enchants", "Verzauberungen;Auslösechance je Stufe;Seltenheit;Wiki"),
		CATALOG("Item-Katalog", "Items;Rezepte;Fundorte;Wiki-Daten aktualisieren");

		final String label;
		final String[] keys;

		Tab(String l, String k) {
			label = l;
			keys = k.split(";");
		}
	}

	/** Karten im Tab MODS (cat != null) und die festen Seiten der anderen Tabs (cat == null). */
	private enum Card {
		WAVES(Cat.PVE, "Wellen-Tracker", "Insel-Kämpfe: Wellen- und Run-Zeiten, Bestzeiten und Runs pro Stunde", Items.TRIAL_SPAWNER, true,
				Tab.WAVES_HUD, Tab.WAVES_STATS, Tab.WAVES_HISTORY, Tab.WAVES_SETTINGS),
		ISLANDTRACK(Cat.PVE, "Island-Tracker", "Belohnungskiste: Items und Bücher pro Stunde, Item-Auswahl", Items.TRIAL_KEY, false, Tab.ISLANDTRACK),
		PVEXP(Cat.PVE, "PvE-XP", "Skill-XP auf der Island: XP pro Stunde, Level-Up-Zeit und Ziel-Level", Items.EXPERIENCE_BOTTLE, true, Tab.PVEXP),
		BOOKANIM(Cat.PVE, "Buch-Animation", "Löwenherz oder Seelenschild aus der Island-Kiste: Buch, Schätze und Bass-Sound", Items.ENCHANTED_BOOK, true, Tab.BOOKANIM),
		MOBS(Cat.PVE, "Vanilla-Mobs", "Custom-Mob-Modelle aus, echte Mobs und Hitboxen zeigen (F7)", Items.SKELETON_SKULL, false, Tab.MOBS),

		TEAM(Cat.PVP, "Team & Gegner", "Team, Gegner, Namensschilder, Tab-Liste und Online-Meldungen", Items.SHIELD, false,
				Tab.MYTEAM, Tab.ENEMIES, Tab.NAMETAGS, Tab.TABLIST, Tab.PRESENCE),
		CHESTFILTER(Cat.PVP, "Kisten-Filter", "Beim Plündern: Item-Highlight, Buch-Filter und Case-Sperre", Items.CHEST, false,
				Tab.CASES, Tab.BOOKFILTER, Tab.CASELOCK),
		CASETRACKER(Cat.PVP, "Case-Tracker", "Cases je Seltenheit, Total und geöffnete Kisten", Items.END_CRYSTAL, false, Tab.CASETRACKER),
		SPOTS(Cat.PVP, "Kisten-Spots", "Waypoints, Route mit Pfeilen, Aussehen und Teilen", Items.BEACON, false,
				Tab.WAYPOINTS, Tab.ROUTE, Tab.WPSTYLE, Tab.WPSHARE),
		CHESTBOOSTER(Cat.PVP, "Chest-Booster", "Restzeit, Endzeit, Zünder und Verlauf der Chest-Booster", Items.ENDER_CHEST, false,
				Tab.CHEST, Tab.CHESTHISTORY),

		GEMGOAL(Cat.MINING, "Gem-Ziel", "Leiste oben in der Mitte: Gems bis zum nächsten Mine-Kauf, mit Gold-Regen", Items.GOLD_BLOCK, true,
				Tab.GEM_GOAL, Tab.GEM_LOOK, Tab.GEM_ANIM),
		SESSION(Cat.MINING, "Mining-Session", "Gems pro Stunde, Aufschlüsselung je Erz, Schatzkisten", Items.DIAMOND, false, Tab.SESSION),
		TOOL(Cat.MINING, "Werkzeug", "Wie lange dein Werkzeug noch hält und Tool-Schutz", Items.ANVIL, false, Tab.DURABILITY, Tab.TOOLGUARD),
		ORES(Cat.MINING, "Erz-Highlight", "RGB-Rahmen, Preis und Ton beim Abbauen (Taste B)", Items.GOLD_ORE, false, Tab.BLOCKS, Tab.BLOCKSTYLE),
		MININGXP(Cat.MINING, "Mining-XP", "Skill-XP in der Mine: XP pro Stunde, Level-Up-Zeit und Ziel-Level", Items.EXPERIENCE_BOTTLE, true, Tab.MININGXP),

		FISHTRACK(Cat.FISHING, "Angel-Tracker", "Geangelte Items pro Stunde je Sorte", Items.COD, false, Tab.FISHTRACK),
		FISHINGXP(Cat.FISHING, "Fishing-XP", "Skill-XP in der Angelmine: XP pro Stunde, Level-Up-Zeit und Ziel-Level", Items.EXPERIENCE_BOTTLE, true, Tab.FISHINGXP),

		INVENTORY(Cat.QOL, "Inventar", "Suche mit Trefferzahl, Buch-Stufe im Slot, Item-Lock, Inventarwert, Tooltip und Crafting-Planer", Items.BUNDLE, false,
				Tab.SEARCH, Tab.BOOKLEVEL, Tab.LOCK, Tab.INVVALUE, Tab.TOOLTIP, Tab.PLANNER),
		DISCORD(Cat.QOL, "Discord", "Booster-Meldung per Webhook mit @everyone und Discord-Link im eigenen Chat", Items.BELL, true,
				Tab.DISCORD_ALERT, Tab.DISCORD_REMIND),
		BOOSTERTIMERS(Cat.QOL, "Booster-Timer", "Restzeiten aller Booster: Minen, Angel, Insel, XP und Chest", Items.CLOCK, false, Tab.BOOSTERTIMERS),
		KIT(Cat.QOL, "Kit-Timer", "Countdown bis du dein nächstes Kit abholen kannst", Items.BARREL, false, Tab.KIT),
		SKILLTREE(Cat.QOL, "Skill Tree", "Gemaxte Skills grün, sonst Stufe „x/y“ auf dem Slot", Items.OAK_SAPLING, false, Tab.SKILLTREE),
		AREAS(Cat.QOL, "Bereiche", "Welche Anzeige in welchem Bereich: Mine, Angelmine, Island, Plot, Warzone", Items.FILLED_MAP, false, Tab.AREAS),

		SKINS(Cat.OPTIK, "Skins", "Eigene PNGs, Island-10-Ausrüstung, Rüstungs-Aussehen (Taste O)", Items.DIAMOND_SWORD, false, Tab.SKINS),
		TOOLLOOK(Cat.OPTIK, "Werkzeug-Aussehen", "Jedes Werkzeug optisch in ein anderes Material, z. B. Holz wie Netherite", Items.NETHERITE_PICKAXE, true, Tab.TOOLLOOK),
		TEXTURES(Cat.OPTIK, "Server-Texturen", "Server-Textur einzelner Items ausschalten (Taste H)", Items.ITEM_FRAME, false, Tab.TEXTURES),
		STYLE(Cat.OPTIK, "HUD-Aussehen", "Schrift, Farben, Hintergrund und Deckkraft – auch je Anzeige", Items.DYE.pick(net.minecraft.world.item.DyeColor.CYAN), false, Tab.STYLE, Tab.STYLEBOXES),
		PERF(Cat.OPTIK, "Leistungsmodus", "Für schwache PCs: weniger Updates, einfachere Effekte", Items.REDSTONE, false, Tab.PERF),

		HUDTAB(null, "HUD", "Alle Anzeigen, Positionen und das Bearbeiten im Chat/Esc-Menü", Items.COMPASS, false, Tab.HUDLIST),
		WPTAB(null, "Waypoints", "Waypoints und Route dieser Welt, Exportieren und Importieren", Items.BEACON, false,
				Tab.WAYPOINTS, Tab.ROUTE, Tab.WPSTYLE, Tab.WPSHARE),
		PROFTAB(null, "Profile", "Einstellungen als Profil exportieren, importieren und sichern", Items.WRITABLE_BOOK, false,
				Tab.PROF_EXPORT, Tab.PROF_IMPORT, Tab.PROF_OWN, Tab.PROF_BACKUPS),
		WIKITAB(null, "Wiki", "Enchants mit Chancen je Stufe und der Item-Katalog", Items.ENCHANTED_BOOK, false, Tab.WIKI, Tab.CATALOG);

		final Cat cat;
		final String title, desc;
		final ItemStack icon;
		final boolean isNew;
		final Tab[] subs;

		Card(Cat c, String t, String d, Item i, boolean n, Tab... s) {
			cat = c;
			title = t;
			desc = d;
			icon = new ItemStack(i);
			isNew = n;
			subs = s;
		}
	}

	private static Card cardOf(Top t) {
		return switch (t) {
			case HUD -> Card.HUDTAB;
			case WAYPOINTS -> Card.WPTAB;
			case PROFILE -> Card.PROFTAB;
			case WIKI -> Card.WIKITAB;
			default -> null;
		};
	}

	private static Top topOf(Card c) {
		return switch (c) {
			case HUDTAB -> Top.HUD;
			case WPTAB -> Top.WAYPOINTS;
			case PROFTAB -> Top.PROFILE;
			case WIKITAB -> Top.WIKI;
			default -> Top.MODS;
		};
	}

	/** Bereichs-Schlüssel (Areas) einer Karte, deren AN/AUS = „im aktuellen Bereich sichtbar“ ist. */
	private static String areaKeyOf(Card c) {
		return switch (c) {
			case WAVES -> "waves";
			case ISLANDTRACK -> "island";
			case CASETRACKER -> "cases";
			case SESSION -> "session";
			case TOOL -> "durability";
			case FISHTRACK -> "fishing";
			case BOOSTERTIMERS -> "boostertimers";
			case KIT -> "kit";
			default -> null;
		};
	}

	private static de.blazetracker.SkillXp.Skill skillOf(Card c) {
		return switch (c) {
			case PVEXP -> de.blazetracker.SkillXp.Skill.PVE;
			case MININGXP -> de.blazetracker.SkillXp.Skill.MINING;
			case FISHINGXP -> de.blazetracker.SkillXp.Skill.FISHING;
			default -> null;
		};
	}

	/** AN/AUS einer Karte (null = die Karte hat keinen Schalter, Klick öffnet die Seite). */
	private BooleanSupplier onOf(Card c) {
		String area = areaKeyOf(c);
		if (area != null) return () -> de.blazetracker.Areas.visible(de.blazetracker.Areas.current(), area);
		var skill = skillOf(c);
		if (skill != null) return () -> de.blazetracker.SkillXp.data(skill).hud;
		return switch (c) {
			case MOBS -> () -> cfg().vanillaMobs;
			case TEAM -> () -> cfg().nametagMark || cfg().tabMarkEnemies;
			case CHESTFILTER -> () -> cfg().caseHighlight || cfg().bookFilterEnabled;
			case SPOTS -> () -> cfg().waypointsShow;
			case CHESTBOOSTER -> () -> de.blazetracker.Areas.visible(de.blazetracker.Areas.current(), "booster")
					|| de.blazetracker.Areas.visible(de.blazetracker.Areas.current(), "chesthistory");
			case ORES -> () -> cfg().blockHighlight;
			case SKILLTREE -> () -> cfg().skillTreeMark;
			case PERF -> () -> cfg().performanceMode;
			case BOOKANIM -> () -> cfg().bookAnim;
			case GEMGOAL -> () -> cfg().gemGoalOn;
			default -> null;
		};
	}

	private void toggle(Card c) {
		var cur = de.blazetracker.Areas.current();
		String area = areaKeyOf(c);
		if (area != null) {
			de.blazetracker.Areas.toggle(cur, area);
			return;
		}
		var skill = skillOf(c);
		if (skill != null) {
			var d = de.blazetracker.SkillXp.data(skill);
			d.hud = !d.hud;
			cfg().save();
			return;
		}
		switch (c) {
			case MOBS -> cfg().vanillaMobs = !cfg().vanillaMobs;
			case TEAM -> {
				boolean on = !(cfg().nametagMark || cfg().tabMarkEnemies);
				cfg().nametagMark = on;
				cfg().tabMarkEnemies = on;
			}
			case CHESTFILTER -> {
				boolean on = !(cfg().caseHighlight || cfg().bookFilterEnabled);
				cfg().caseHighlight = on;
				cfg().bookFilterEnabled = on;
			}
			case SPOTS -> cfg().waypointsShow = !cfg().waypointsShow;
			case CHESTBOOSTER -> {
				boolean on = !onOf(c).getAsBoolean();
				de.blazetracker.Areas.set(cur, "booster", on);
				de.blazetracker.Areas.set(cur, "chesthistory", on);
			}
			case ORES -> {
				cfg().blockHighlight = !cfg().blockHighlight;
				BlockHighlighter.markDirty();
			}
			case SKILLTREE -> cfg().skillTreeMark = !cfg().skillTreeMark;
			case PERF -> cfg().performanceMode = !cfg().performanceMode;
			case BOOKANIM -> cfg().bookAnim = !cfg().bookAnim;
			case GEMGOAL -> {
				if (!cfg().gemGoalOn && cfg().gemGoalPrice <= 0) {
					toast("Trag zuerst deinen Mine-Preis ein", UiDraw.GOLD);
					return;
				}
				cfg().gemGoalOn = !cfg().gemGoalOn;
			}
			default -> { }
		}
		cfg().save();
	}

	/** „Zurücksetzen“ einer Seite (null = keins). */
	private Runnable resetOf(Tab t) {
		return switch (t) {
			case STYLE -> () -> { cfg().style = new BlazeConfig.Style(); cfg().save(); };
			case SESSION -> de.blazetracker.MiningSession::reset;
			case PRESENCE -> de.blazetracker.PresenceFeed::clear;
			case LOCK -> de.blazetracker.ItemLock::unlockAll;
			case PLANNER -> () -> { cfg().craftTargets.clear(); cfg().save(); };
			case BOOKFILTER -> () -> { cfg().bookFilter.clear(); cfg().save(); };
			case TEXTURES -> TextureOverrides::clear;
			case CASETRACKER -> de.blazetracker.CaseTracker::reset;
			case CHESTHISTORY -> de.blazetracker.ChestHistoryHud::clear;
			case FISHTRACK -> de.blazetracker.ItemRateTracker.FISHING::reset;
			case ISLANDTRACK -> de.blazetracker.ItemRateTracker.ISLAND::reset;
			case WAVES_HUD, WAVES_STATS -> de.blazetracker.WaveTracker::resetSession;
			case TOOLLOOK -> de.blazetracker.ToolLook::resetAll;
			default -> null;
		};
	}

	/** Die Anzeige zu einer Seite (für „Aussehen …“), oder null. */
	private static de.blazetracker.HudBox boxOf(Tab t) {
		if (t == null) return null;
		return switch (t) {
			case SESSION -> de.blazetracker.SessionHud.INSTANCE;
			case DURABILITY -> de.blazetracker.DurabilityHud.INSTANCE;
			case BOOSTERTIMERS -> de.blazetracker.BoosterTimersHud.INSTANCE;
			case CHEST -> de.blazetracker.BoosterHud.INSTANCE;
			case CHESTHISTORY -> de.blazetracker.ChestHistoryHud.INSTANCE;
			case KIT -> de.blazetracker.KitHud.INSTANCE;
			case PRESENCE -> de.blazetracker.PresenceHud.INSTANCE;
			case INVVALUE -> de.blazetracker.InventoryValueBox.INSTANCE;
			case CASETRACKER -> de.blazetracker.CaseHud.INSTANCE;
			case FISHTRACK -> de.blazetracker.RateHud.FISHING;
			case ISLANDTRACK -> de.blazetracker.RateHud.ISLAND;
			case WAVES_HUD, WAVES_STATS, WAVES_HISTORY, WAVES_SETTINGS -> de.blazetracker.WaveHud.INSTANCE;
			case PVEXP, MININGXP, FISHINGXP -> de.blazetracker.SkillHud.INSTANCE;
			case GEM_GOAL, GEM_LOOK, GEM_ANIM -> GemBar.INSTANCE;
			default -> null;
		};
	}

	/** Karte + Unterseite zu einer Anzeige (Rechtsklick auf die Anzeige im Chat/Esc-Menü). */
	private static Object[] pageOfBox(String key) {
		return switch (key) {
			case "session" -> new Object[]{Card.SESSION, Tab.SESSION};
			case "durability" -> new Object[]{Card.TOOL, Tab.DURABILITY};
			case "boostertimers" -> new Object[]{Card.BOOSTERTIMERS, Tab.BOOSTERTIMERS};
			case "booster" -> new Object[]{Card.CHESTBOOSTER, Tab.CHEST};
			case "chesthistory" -> new Object[]{Card.CHESTBOOSTER, Tab.CHESTHISTORY};
			case "kit" -> new Object[]{Card.KIT, Tab.KIT};
			case "presence" -> new Object[]{Card.TEAM, Tab.PRESENCE};
			case "inventory" -> new Object[]{Card.INVENTORY, Tab.INVVALUE};
			case "cases" -> new Object[]{Card.CASETRACKER, Tab.CASETRACKER};
			case "fishing" -> new Object[]{Card.FISHTRACK, Tab.FISHTRACK};
			case "island" -> new Object[]{Card.ISLANDTRACK, Tab.ISLANDTRACK};
			case "waves" -> new Object[]{Card.WAVES, Tab.WAVES_HUD};
			case "gemgoal" -> new Object[]{Card.GEMGOAL, Tab.GEM_GOAL};
			case "skillxp" -> switch (de.blazetracker.Areas.current()) {
				case ISLAND -> new Object[]{Card.PVEXP, Tab.PVEXP};
				case FISHMINE -> new Object[]{Card.FISHINGXP, Tab.FISHINGXP};
				default -> new Object[]{Card.MININGXP, Tab.MININGXP};
			};
			default -> null;
		};
	}

	// ================================================================== Zustand

	private enum ColorTarget { TEXT("Text"), VALUE("Zahlen"), BG("Hintergr."), BORDER("Rahmen"), MENU("Akzent");
		final String label; ColorTarget(String l) { label = l; } }

	/** Menü-Gedächtnis (Kategorie, Tab und Scroll-Position kommen beim ersten Öffnen aus der Config). */
	private static boolean loaded;
	private static Top topTab = Top.MODS;
	private static Cat cat = Cat.PVE;
	/** Geöffnete Karte im Tab MODS (null = Raster). In den anderen Tabs immer deren feste Karte. */
	private static Card card;
	private static Tab page;
	private static final Map<Card, Tab> LAST_SUB = new EnumMap<>(Card.class);
	/** Aussehen einer Anzeige (zusätzliche Ebene in der Brotkrumen-Zeile), sonst null. */
	private static de.blazetracker.HudBox styleBox;
	private static String query = "";
	private static int gridScroll;
	private static int pageScroll;
	private static boolean confirmClear;
	private static ColorTarget colorTarget = ColorTarget.TEXT;

	private final Screen parent;
	private final long openedAt = System.currentTimeMillis();

	// ---- Layout
	private static final int SB = 54, HEAD = 34, FOOT = 14, GAP = 8, CARD_H = 46;
	/** Mindesthöhe einer Seite (darunter wird gescrollt), damit Listen immer ein paar Zeilen haben. */
	private static final int MIN_PAGE_H = 190;
	private int left, ptop, pw, ph;
	/** Inhalt: x, y (um die Scroll-Position verschoben), Breite. */
	private int cx0, cy0, cw;
	private int viewTop, viewBot;
	private int pageH, pageMax;
	private boolean usedBot;
	private int extraBottom;
	private boolean iconsOnly;

	// ---- Seiten-Bausteine
	private final List<int[]> cards = new ArrayList<>();
	private final List<Object[]> headings = new ArrayList<>();
	private final List<Object[]> fields = new ArrayList<>();
	private EditBox hexBox;
	private int listScroll;
	/** Größter Scrollwert der Liste auf der Seite (-1 = keine Liste). */
	private int listMax = -1;
	private int rowY;
	private final List<Object[]> rowLabels = new ArrayList<>();
	private final List<Object[]> rowInfos = new ArrayList<>();

	// ---- Widgets: Inhalt (scrollt, wird abgeschnitten) und Rahmen (Suchfeld)
	private boolean building;
	private final List<Renderable> contentR = new ArrayList<>();
	private final List<AbstractWidget> contentW = new ArrayList<>();
	private EditBox searchBox;

	// ---- Klickflächen
	private record Hit(int x, int y, int w, int h, Runnable left, Runnable right) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private final List<Hit> chromeHits = new ArrayList<>();
	private final List<Hit> contentHits = new ArrayList<>();
	private int mouseXLast, mouseYLast;

	// ---- Kopfzeile, Seitenkopf, Raster
	private record Rect(int x, int y, int w, int h) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private final Map<Top, Rect> tabRects = new EnumMap<>(Top.class);
	private float tabScale = 1f;
	private Rect searchRect, sunRect, closeRect, logoRect, figureRect, crumbBack;
	private final List<Object[]> pills = new ArrayList<>();          // {Tab, Rect}
	private final List<Object[]> headButtons = new ArrayList<>();    // {Rect, Supplier<Component>, Runnable, kind}
	private String crumb = "";

	private record Slot(Card card, Tab sub, String title, String line1, String line2, ItemStack icon, boolean special) {}

	private final List<Slot> slots = new ArrayList<>();
	private int cols = 2, colW;
	private float[] hoverT = new float[0];
	private long lastFrame;

	// ---- Easter Egg (Pixel-Figur)
	private final List<Long> figureClicks = new ArrayList<>();
	private long figureJumpAt = -100_000L;

	// ---- Meldungen im Menü („Code kopiert …“)
	private String toast = "";
	private int toastColor = UiDraw.GREEN;
	private long toastUntil;

	// ---- Rückfragen („Wirklich …?“) – Schlüssel + Zeit
	private String confirmKey = "";
	private long confirmAt;

	private boolean pendingRebuild;
	private String lastViewKey = "";

	/** Menü direkt auf der Einstellungsseite einer Anzeige öffnen (Rechtsklick auf die Anzeige im Chat/Esc-Menü). */
	public static void openFor(String hudKey, Screen parent) {
		restoreMemory();
		Object[] p = hudKey == null ? null : pageOfBox(hudKey);
		if (p != null) {
			Card c = (Card) p[0];
			topTab = Top.MODS;
			cat = c.cat;
			card = c;
			page = (Tab) p[1];
			styleBox = null;
			query = "";
			pageScroll = 0;
			BlazeConfig.get().seenCards.add(c.name());
		}
		net.minecraft.client.Minecraft.getInstance().gui.setScreen(new SettingsScreen(parent));
	}

	public SettingsScreen(Screen parent) {
		super(Component.literal("Lenzo QOL"));
		this.parent = parent;
		restoreMemory();
		de.blazetracker.WikiData.resetIcons(); // Server-Pack kann sich geändert haben
	}

	private static void restoreMemory() {
		if (loaded) return;
		loaded = true;
		BlazeConfig c = BlazeConfig.get();
		try {
			cat = Cat.valueOf(c.menuCategory);
		} catch (IllegalArgumentException | NullPointerException ignored) {
			cat = Cat.PVE;
		}
		try {
			topTab = Top.valueOf(c.menuTab);
		} catch (IllegalArgumentException | NullPointerException ignored) {
			topTab = Top.MODS;
		}
		gridScroll = Math.max(0, c.menuScroll);
		pageScroll = topTab == Top.MODS ? gridScroll : 0;
		card = cardOf(topTab);
		page = card == null ? null : card.subs[0];
	}

	private BlazeConfig cfg() {
		return BlazeConfig.get();
	}

	private boolean light() {
		return cfg().menuLight;
	}

	private boolean perf() {
		return cfg().performanceMode;
	}

	// ================================================================== Layout + Aufbau

	private enum Mode { GRID, RESULTS, PAGE }

	private Mode mode() {
		if (topTab != Top.WIKI && !query.isBlank()) return Mode.RESULTS;
		if (topTab == Top.MODS && card == null) return Mode.GRID;
		return Mode.PAGE;
	}

	private String viewKey() {
		return topTab + "|" + card + "|" + page + "|" + (styleBox == null ? "" : styleBox.key()) + "|" + mode();
	}

	/** Unterseite der aktuellen Karte (gemerkt je Karte). */
	private static Tab subOf(Card c) {
		Tab t = LAST_SUB.get(c);
		if (t != null) for (Tab s : c.subs) if (s == t) return t;
		return c.subs[0];
	}

	@Override
	protected void init() {
		for (int pass = 0; pass < 2; pass++) {
			build();
			if (pageScroll <= pageMax) break;
			pageScroll = pageMax;   // Inhalt ist kürzer geworden: einmal neu aufbauen
			clearWidgets();
		}
		if (mode() == Mode.GRID) gridScroll = pageScroll;
		lastViewKey = viewKey();
	}

	private void build() {
		cards.clear();
		headings.clear();
		fields.clear();
		rowLabels.clear();
		rowInfos.clear();
		textLines.clear();
		contentR.clear();
		contentW.clear();
		chromeHits.clear();
		tabRects.clear();
		pills.clear();
		headButtons.clear();
		slots.clear();
		hexBox = null;
		listMax = -1;
		usedBot = false;
		extraBottom = 0;

		if (card != null && page != null) {
			boolean ok = false;
			for (Tab s : card.subs) ok |= s == page;
			if (!ok) page = card.subs[0];
		}
		if (topTab != Top.MODS) {
			card = cardOf(topTab);
			if (page == null || !List.of(card.subs).contains(page)) page = subOf(card);
		}

		// ---- Panel
		pw = Math.min(this.width - 40, 560);
		ph = Math.min(this.height - 30, 340);
		left = (this.width - pw) / 2;
		ptop = (this.height - ph) / 2;
		cx0 = left + SB + 8;
		cw = pw - SB - 8 - 10;
		iconsOnly = (ph - 30 - 40) / Cat.values().length < 34;

		buildSidebar();
		buildHeader();

		// ---- Inhalt
		int contentTop = ptop + HEAD, contentBot = ptop + ph - FOOT;
		Mode m = mode();
		if (m == Mode.PAGE) {
			viewTop = buildPageHead(contentTop);
		} else {
			viewTop = contentTop + 17;
		}
		viewBot = contentBot - 3;
		cy0 = viewTop + 2 - pageScroll;
		rowY = cy0;

		building = true;
		try {
			switch (m) {
				case GRID -> buildGrid(gridSlots());
				case RESULTS -> buildGrid(searchSlots());
				case PAGE -> buildPage();
			}
		} finally {
			building = false;
		}

		if (m == Mode.PAGE && styleBox == null && LIST_PAGES.contains(page)) usedBot = true;

		// ---- Seitenhöhe
		int bottom = rowY;
		for (AbstractWidget w : contentW) bottom = Math.max(bottom, w.getY() + w.getHeight());
		for (int[] c : cards) bottom = Math.max(bottom, c[1] + c[3]);
		for (Object[] f : fields) bottom = Math.max(bottom, ((int[]) f[1])[1] + 16);
		if (usedBot) bottom = Math.max(bottom, botRaw() - 8);
		bottom = Math.max(bottom, extraBottom);
		pageH = bottom - (cy0 - 2) + 4;
		pageMax = Math.max(0, pageH - (viewBot - viewTop));
	}

	/** Entspricht „Panel-Unterkante“ der alten Seiten: Listen enden 32 px darüber, Hinweise 21 px darüber. */
	private int bot() {
		usedBot = true;
		return botRaw();
	}

	private int botRaw() {
		return cy0 - 2 + Math.max(viewBot - viewTop, MIN_PAGE_H) + 8;
	}

	@Override
	protected <T extends GuiEventListener & Renderable & NarratableEntry> T addRenderableWidget(T w) {
		if (building) {
			contentR.add(w);
			if (w instanceof AbstractWidget aw) contentW.add(aw);
			return addWidget(w);
		}
		return super.addRenderableWidget(w);
	}

	@Override
	protected void rebuildWidgets() {
		String key = viewKey();
		// Suchfeld behält den Fokus immer (auch wenn aus dem Raster die Trefferliste wird)
		boolean searchFocus = searchBox != null && getFocused() == searchBox;
		int searchCur = searchFocus ? searchBox.getCursorPosition() : 0;
		int fi = -1, cur = 0;
		if (!searchFocus && getFocused() instanceof EditBox eb) {
			fi = contentBoxes().indexOf(eb);
			cur = eb.getCursorPosition();
		}
		boolean sameView = key.equals(lastViewKey);
		super.rebuildWidgets();
		if (searchFocus && searchBox != null) {
			setFocused(searchBox);
			searchBox.setCursorPosition(Math.min(searchCur, searchBox.getValue().length()));
		} else if (fi >= 0 && sameView) {
			List<EditBox> boxes = contentBoxes();
			if (fi < boxes.size()) {
				EditBox nb = boxes.get(fi);
				setFocused(nb);
				nb.setCursorPosition(Math.min(cur, nb.getValue().length()));
			}
		}
	}

	/** Textfelder im Inhalt (ohne das Suchfeld), in Aufbau-Reihenfolge. */
	private List<EditBox> contentBoxes() {
		List<EditBox> l = new ArrayList<>();
		for (AbstractWidget w : contentW) if (w instanceof EditBox eb) l.add(eb);
		return l;
	}

	@Override
	public void tick() {
		super.tick();
		if (pendingRebuild) {
			pendingRebuild = false;
			rebuildWidgets();
		}
		if (!confirmKey.isEmpty() && System.currentTimeMillis() - confirmAt > 4000) confirmKey = "";
		// Discord-Verlauf: neue Zeilen erkannt → Seite neu aufbauen (Platz für die Liste)
		if (page == Tab.DISCORD_ALERT && de.blazetracker.discord.DiscordAlerts.history().size() != discordHistoryShown) pendingRebuild = true;
		// 3.5: Mine-Preis kurz nach dem Tippen übernehmen (nicht bei jedem Zeichen)
		if (gemPriceDraft != null && System.currentTimeMillis() - gemPriceAt >= 700) applyGemDraft();
	}

	// ---------------------------------------------------------------- Seitenleiste

	private void buildSidebar() {
		int x = left + 4, w = SB - 8;
		logoRect = new Rect(left + (SB - 22) / 2, ptop + 7, 22, 22);
		int figH = ph >= 260 ? 34 : 18;
		figureRect = new Rect(left + (SB - (figH / 2)) / 2, ptop + ph - 6 - figH, figH / 2, figH);
		int top0 = ptop + 34, bottom0 = figureRect.y() - 4;
		int n = Cat.values().length;
		int slotH = Math.min(44, (bottom0 - top0) / n);
		for (int i = 0; i < n; i++) {
			Cat c = Cat.values()[i];
			Rect r = new Rect(x, top0 + i * slotH, w, slotH - 2);
			chromeHits.add(new Hit(r.x(), r.y(), r.w(), r.h(), () -> selectCat(c), null));
		}
		chromeHits.add(new Hit(figureRect.x() - 3, figureRect.y() - 2, figureRect.w() + 6, figureRect.h() + 4, this::clickFigure, null));
	}

	private Rect catRect(int i) {
		int top0 = ptop + 34, bottom0 = figureRect.y() - 4;
		int n = Cat.values().length;
		int slotH = Math.min(44, (bottom0 - top0) / n);
		return new Rect(left + 4, top0 + i * slotH, SB - 8, slotH - 2);
	}

	private void selectCat(Cat c) {
		if (topTab == Top.MODS && card == null && cat == c && query.isBlank()) return;
		cat = c;
		topTab = Top.MODS;
		card = null;
		styleBox = null;
		query = "";
		gridScroll = 0;
		pageScroll = 0;
		listScroll = 0;
		clearFocus();
		rebuildWidgets();
	}

	private void clickFigure() {
		long now = System.currentTimeMillis();
		figureClicks.removeIf(t -> now - t > 1500);
		figureClicks.add(now);
		if (figureClicks.size() >= 3) {
			figureClicks.clear();
			figureJumpAt = now;
			this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, 1.6f));
		}
	}

	// ---------------------------------------------------------------- Kopfzeile

	private void buildHeader() {
		int x0 = left + SB + 8, right = left + pw - 8;
		int y = ptop + 10, h = 15;
		int iconW = 15;
		float[] scales = {1f, 0.75f, 0.6f};
		int[] pads = {8, 5, 3}, gaps = {3, 2, 2}, mins = {60, 50, 36};
		int level = 3;
		boolean withClose = true;
		outer:
		for (int pass = 0; pass < 2; pass++) {
			withClose = pass == 0;   // sehr schmal: ✕ weglassen (Esc schließt ja auch)
			int searchRight0 = right - (withClose ? 2 * iconW + 3 : iconW) - 5;
			for (level = 0; level < 3; level++) {
				if (x0 + tabsWidth(scales[level], pads[level], gaps[level]) + 8 + mins[level] <= searchRight0) break outer;
			}
		}
		if (level > 2) level = 2;
		tabScale = scales[level];
		int pad = pads[level], gap = gaps[level];
		int need = tabsWidth(tabScale, pad, gap);
		closeRect = withClose ? new Rect(right - iconW, y, iconW, h) : null;
		sunRect = new Rect((withClose ? closeRect.x() - 3 : right) - iconW, y, iconW, h);
		int searchRight = sunRect.x() - 5;
		int sw = Math.max(20, Math.min(130, searchRight - (x0 + need + 8)));
		searchRect = new Rect(searchRight - sw, y, sw, h);
		int tx = x0;
		for (Top t : Top.values()) {
			int tw = Math.round(this.font.width(Component.literal(t.label).withStyle(st -> st.withBold(true))) * tabScale) + 2 * pad;
			Rect r = new Rect(tx, y, tw, h);
			tabRects.put(t, r);
			chromeHits.add(new Hit(r.x(), r.y(), r.w(), r.h(), () -> selectTop(t), null));
			tx += tw + gap;
		}
		chromeHits.add(new Hit(sunRect.x(), sunRect.y(), sunRect.w(), sunRect.h(), () -> {
			cfg().menuLight = !cfg().menuLight;
			cfg().save();
		}, null));
		if (closeRect != null) chromeHits.add(new Hit(closeRect.x(), closeRect.y(), closeRect.w(), closeRect.h(), this::onClose, null));

		searchBox = new EditBox(this.font, searchRect.x() + 5, searchRect.y() + 4, searchRect.w() - 10, 10, Component.literal("Suchen"));
		searchBox.setBordered(false);
		searchBox.setMaxLength(40);
		searchBox.setValue(query);
		searchBox.setTextColor(UiDraw.TEXT);
		searchBox.setHint(Component.literal(topTab == Top.WIKI ? (page == Tab.CATALOG ? "Item suchen…" : "Enchant suchen…") : "Suchen…")
				.withStyle(st -> st.withColor(0x6A7480)));
		searchBox.setResponder(v -> {
			if (v.equals(query)) return;
			boolean modeChange = v.isBlank() != query.isBlank();
			query = v;
			if (topTab == Top.WIKI) {
				catalogFiltered = null;
				listScroll = 0;
			}
			pageScroll = 0;
			if (modeChange || topTab == Top.WIKI || mode() == Mode.RESULTS) pendingRebuild = true;
		});
		addRenderableWidget(searchBox);
	}

	private int tabsWidth(float scale, int pad, int gap) {
		int w = 0;
		for (Top t : Top.values()) w += Math.round(this.font.width(Component.literal(t.label).withStyle(st -> st.withBold(true))) * scale) + 2 * pad + gap;
		return w - gap;
	}

	private void selectTop(Top t) {
		if (topTab == t && query.isBlank() && (t != Top.MODS || card == null)) return;
		if (topTab == Top.MODS && card == null) gridScroll = pageScroll;
		topTab = t;
		styleBox = null;
		query = "";
		listScroll = 0;
		if (t == Top.MODS) {
			card = null;
			pageScroll = gridScroll;
		} else {
			card = cardOf(t);
			page = subOf(card);
			pageScroll = 0;
			if (t == Top.WIKI) { detailId = null; HISTORY.clear(); }
		}
		clearFocus();
		rebuildWidgets();
	}

	// ---------------------------------------------------------------- Navigation

	/** Karte öffnen (optional direkt auf einer Unterseite). */
	private void open(Card c, Tab sub) {
		if (topTab == Top.MODS && card == null) gridScroll = pageScroll;
		query = "";
		if (c.cat != null) {
			topTab = Top.MODS;
			cat = c.cat;
		} else {
			topTab = topOf(c);
		}
		card = c;
		page = sub != null ? sub : subOf(c);
		LAST_SUB.put(c, page);
		styleBox = null;
		listScroll = 0;
		pageScroll = 0;
		confirmClear = false;
		if (page == Tab.CATALOG) { detailId = null; HISTORY.clear(); }
		if (c.isNew && cfg().seenCards.add(c.name())) cfg().save();
		clearFocus();
		rebuildWidgets();
	}

	private void openSub(Tab t) {
		if (page == t && styleBox == null) return;
		page = t;
		LAST_SUB.put(card, t);
		styleBox = null;
		listScroll = 0;
		pageScroll = 0;
		confirmClear = false;
		if (t == Tab.CATALOG) { detailId = null; HISTORY.clear(); }
		clearFocus();
		rebuildWidgets();
	}

	private void openStyle(de.blazetracker.HudBox box) {
		styleBox = box;
		pageScroll = 0;
		clearFocus();
		rebuildWidgets();
	}

	/** Eine Ebene zurück. false = es gibt keine Ebene mehr (dann schließt Esc das Menü). */
	private boolean back() {
		if (!query.isBlank()) {
			query = "";
			catalogFiltered = null;
			clearFocus();
			rebuildWidgets();
			return true;
		}
		if (styleBox != null) {
			styleBox = null;
			pageScroll = 0;
			rebuildWidgets();
			return true;
		}
		if (page == Tab.CATALOG && detailId != null) {
			detailId = HISTORY.isEmpty() ? null : HISTORY.pop();
			detailScroll = 0;
			rebuildWidgets();
			return true;
		}
		if (wpPreview != null || wpError != null || profPreview != null || profError != null) {
			wpPreview = null;
			wpError = null;
			profPreview = null;
			profError = null;
			rebuildWidgets();
			return true;
		}
		if (topTab == Top.MODS && card != null) {
			card = null;
			pageScroll = gridScroll;
			listScroll = 0;
			clearFocus();
			rebuildWidgets();
			return true;
		}
		return false;
	}

	// ---------------------------------------------------------------- Seitenkopf (Brotkrumen + Unter-Tabs)

	/** Baut Brotkrumen-Zeile, Knöpfe und Pill-Leiste. Rückgabe: Oberkante des Scroll-Bereichs. */
	private int buildPageHead(int contentTop) {
		int y = contentTop + 2, right = cx0 + cw;
		// Zurück-Pfeil nur, wenn es eine Ebene darüber gibt
		boolean canBack = styleBox != null || (topTab == Top.MODS && card != null) || (page == Tab.CATALOG && detailId != null);
		crumbBack = canBack ? new Rect(cx0, y, 16, 16) : null;
		if (crumbBack != null) chromeHits.add(new Hit(crumbBack.x(), crumbBack.y(), crumbBack.w(), crumbBack.h(), this::back, null));

		// Brotkrumen-Text, z. B. „Mining › Werkzeug › Haltbarkeit“
		List<String> parts = new ArrayList<>();
		if (card != null) {
			if (card.cat != null) parts.add(card.cat.label);
			parts.add(card.title);
			if (card.subs.length > 1) parts.add(page.label);
		}
		if (styleBox != null) parts.add(page == Tab.STYLEBOXES || page == Tab.HUDLIST ? styleBox.name() : "Aussehen");
		if (page == Tab.CATALOG && detailId != null) {
			var w = de.blazetracker.WikiData.item(detailId);
			if (w != null) parts.add(w.name.getString());
		}
		crumb = String.join(" › ", parts);

		// Knöpfe rechts: AN/AUS · Aussehen … · Zurücksetzen (bzw. Wiki-Daten aktualisieren)
		List<Object[]> specs = new ArrayList<>();   // {Breite, Supplier<Component>, Runnable, kind}
		if (topTab == Top.WIKI) {
			int w = Math.min(130, this.font.width("Wiki-Daten aktualisieren") + 12);
			specs.add(new Object[]{w, (java.util.function.Supplier<Component>) () -> Component.literal(de.blazetracker.WikiUpdater.running() ? "Lädt …" : "Wiki-Daten aktualisieren"),
					(Runnable) () -> de.blazetracker.WikiUpdater.start(this.minecraft), 0});
		}
		Runnable reset = styleBox == null && page != null ? resetOf(page) : null;
		if (reset != null) {
			String ck = "reset:" + page;
			specs.add(new Object[]{this.font.width("Zurücksetzen") + 12,
					(java.util.function.Supplier<Component>) () -> confirming(ck) ? Component.literal("Sicher?").withStyle(st -> st.withColor(0xFF5C5C)) : Component.literal("Zurücksetzen"),
					(Runnable) () -> {
						if (confirm(ck)) {
							reset.run();
							toast("Zurückgesetzt", UiDraw.GREEN);
							rebuildWidgets();
						}
					}, 0});
		}
		de.blazetracker.HudBox box = boxOf(page);
		if (styleBox == null && box != null) {
			specs.add(new Object[]{this.font.width("Aussehen …") + 12, (java.util.function.Supplier<Component>) () -> Component.literal("Aussehen …"),
					(Runnable) () -> openStyle(box), 0});
		}
		BooleanSupplier on = card != null && card.cat != null && styleBox == null ? onOf(card) : null;
		if (on != null) {
			Card c = card;
			specs.add(new Object[]{34, (java.util.function.Supplier<Component>) () -> Component.literal(on.getAsBoolean() ? "AN" : "AUS")
					.withStyle(st -> st.withBold(true).withColor(on.getAsBoolean() ? 0x4ADE80 : 0xFF5C5C)), (Runnable) () -> toggle(c), 1});
		}
		int btnW = 0;
		for (Object[] sp : specs) btnW += (int) sp[0] + 4;
		int crumbW = width(crumb, true) + (crumbBack != null ? 21 : 0) + 8;
		boolean ownRow = !specs.isEmpty() && crumbW + btnW > cw;
		int by = ownRow ? y + 19 : y;
		int bx = right;
		for (Object[] sp : specs) {
			int w = (int) sp[0];
			bx -= w;
			@SuppressWarnings("unchecked") java.util.function.Supplier<Component> lbl = (java.util.function.Supplier<Component>) sp[1];
			addHeadButton(new Rect(bx, by, w, 16), lbl, (Runnable) sp[2], (int) sp[3]);
			bx -= 4;
		}
		crumbRight = ownRow ? right : bx;
		int rowEnd = ownRow ? by + 16 : y + 16;

		int py = rowEnd + 4;
		if (styleBox != null || card == null || card.subs.length <= 1) return rowEnd + 5;
		// Pill-Leiste (bricht bei Bedarf in eine zweite Zeile um)
		int px = cx0;
		for (Tab t : card.subs) {
			int w = this.font.width(t.label) + 14;
			if (px + w > right && px > cx0) {
				px = cx0;
				py += 16;
			}
			Rect r = new Rect(px, py, Math.min(w, right - px), 14);
			pills.add(new Object[]{t, r});
			chromeHits.add(new Hit(r.x(), r.y(), r.w(), r.h(), () -> openSub(t), null));
			px += w + 4;
		}
		return py + 14 + 5;
	}

	private int crumbRight;

	private void addHeadButton(Rect r, java.util.function.Supplier<Component> label, Runnable action, int kind) {
		headButtons.add(new Object[]{r, label, action, kind});
		chromeHits.add(new Hit(r.x(), r.y(), r.w(), r.h(), action, null));
	}

	/** Zweistufige Rückfrage: erster Klick fragt „Sicher?“, zweiter (innerhalb von 4 s) führt aus. */
	private boolean confirm(String key) {
		if (confirming(key)) {
			confirmKey = "";
			return true;
		}
		confirmKey = key;
		confirmAt = System.currentTimeMillis();
		return false;
	}

	private boolean confirming(String key) {
		return key.equals(confirmKey) && System.currentTimeMillis() - confirmAt <= 4000;
	}

	private void toast(String msg, int color) {
		toast = msg;
		toastColor = color;
		toastUntil = System.currentTimeMillis() + 2600;
	}

	// ---------------------------------------------------------------- Seiten

	private void buildPage() {
		if (styleBox != null) {
			initBoxStyle(styleBox);
			return;
		}
		switch (page) {
			case WAVES_HUD -> initWavesHud();
			case WAVES_STATS -> initWavesStats();
			case WAVES_HISTORY -> initWavesHistory();
			case WAVES_SETTINGS -> initWavesSettings();
			case ISLANDTRACK -> initRateTracker(de.blazetracker.ItemRateTracker.ISLAND,
					"Gezählt werden die 20 Island-Items (Totenranke, Sonnenstaub, Chorusperle …) und alle Verzauberungsbücher, die auf der Island "
							+ "in dein Inventar kommen – auch aus der Belohnungskiste nach den Wellen. Umlagern aus der Enderkiste zählt nicht.");
			case PVEXP -> initSkill(de.blazetracker.SkillXp.Skill.PVE);
			case MININGXP -> initSkill(de.blazetracker.SkillXp.Skill.MINING);
			case FISHINGXP -> initSkill(de.blazetracker.SkillXp.Skill.FISHING);
			case MOBS -> {
				section("VANILLA-MOBS");
				rowToggle("Custom-Modelle ausblenden (echte Mobs zeigen)", () -> cfg().vanillaMobs, () -> cfg().vanillaMobs = !cfg().vanillaMobs);
				rowToggle("Echte Hitboxen der Mobs anzeigen", () -> cfg().vanillaMobsHitbox, () -> cfg().vanillaMobsHitbox = !cfg().vanillaMobsHitbox);
				rowSlider("Umkreis für Modell-Teile", 1, 8, cfg().vanillaMobsRadius, v -> cfg().vanillaMobsRadius = v, " Blöcken");
				info("Taste F7 (änderbar unter Steuerung) schaltet um. Server-Mobmodelle bestehen aus schwebenden Item-/Block-Displays rund um einen "
						+ "echten, oft unsichtbaren Mob: Die Teile werden ausgeblendet, der echte Mob wird sichtbar, seine Hitbox weiß (Augenhöhe rot). "
						+ "Namen und Lebensanzeigen bleiben. Fehlen Teile von Deko in der Nähe von Mobs, den Umkreis verkleinern.");
			}
			case MYTEAM -> initMyTeam();
			case ENEMIES -> initEnemies();
			case NAMETAGS -> {
				section("NAMENSSCHILDER");
				rowToggle("Gegner und Teammates über dem Kopf markieren", () -> cfg().nametagMark, () -> cfg().nametagMark = !cfg().nametagMark);
				info("Über Gegnern und Teammates steht der Name in der Teamfarbe, dahinter „| Teamname“. "
						+ "Teams trägst du unter „Team“ bzw. „Gegner“ ein.");
			}
			case TABLIST -> initTabList();
			case PRESENCE -> initPresence();
			case BOOKLEVEL -> initBookLevel();
			case DISCORD_ALERT -> initDiscordAlert();
			case DISCORD_REMIND -> initDiscordRemind();
			case BOOKANIM -> initBookAnim();
			case GEM_GOAL -> initGemGoal();
			case GEM_LOOK -> initGemLook();
			case GEM_ANIM -> initGemAnim();
			case CASES -> initCases();
			case BOOKFILTER -> initBookFilter();
			case CASELOCK -> initCaseLock();
			case CASETRACKER -> initCaseTracker();
			case WAYPOINTS -> initWaypoints();
			case ROUTE -> initRoute();
			case WPSTYLE -> initWaypointStyle();
			case WPSHARE -> initShare();
			case CHEST -> initChest();
			case CHESTHISTORY -> {
				section("ANZEIGE");
				rowSlider("Einträge anzeigen", 1, 20, cfg().chestHistoryLines, v -> cfg().chestHistoryLines = v, "");
				rowToggle("Booster-Art zeigen, wenn es kein normaler Chest Booster ist", () -> cfg().chestHistoryShowType,
						() -> cfg().chestHistoryShowType = !cfg().chestHistoryShowType);
				addRenderableWidget(areaToggle(cx0, rowY, cw, "Verlauf im aktuellen Bereich anzeigen", "chesthistory"));
				rowY += 19;
				rowButton(cfg().chestHistory.size() + " gespeichert (max. 50)", "Verlauf leeren", de.blazetracker.ChestHistoryHud::clear);
				info("Jeder Chest-Booster aus dem Chat („Name hat den Chest Booster aktiviert“) wird mit Uhrzeit gespeichert – neueste oben, "
						+ "nummeriert, Gegner/Teammates in Teamfarbe. Bleibt nach Neustart erhalten. Verschieben mit J, Aussehen über „Aussehen …“.");
			}
			case SESSION -> initSession();
			case DURABILITY -> initDurability();
			case TOOLGUARD -> initToolGuard();
			case BLOCKS -> initBlocks();
			case BLOCKSTYLE -> initBlockStyle();
			case FISHTRACK -> initRateTracker(de.blazetracker.ItemRateTracker.FISHING,
					"Gezählt werden die 20 Angel-Items (Blütenschuppe, Irrlichtlaich, Eisgräte …), sobald sie beim Angeln in dein Inventar kommen – "
							+ "nur in der Angelmine und nicht, solange ein Inventar oder eine Kiste offen ist.");
			case SEARCH -> {
				section("INVENTAR-SUCHE");
				rowToggle("Suchleiste über Inventaren und Kisten", () -> cfg().invSearchEnabled, () -> cfg().invSearchEnabled = !cfg().invSearchEnabled);
				info("Über jedem Inventar und jeder Kiste erscheint eine Suchleiste. Sie durchsucht den kompletten Tooltip – "
						+ "z. B. findet „Erfahrung 1“ das Buch „Erfahrung I“. Treffer werden gelb umrandet, der Rest abgedunkelt. "
						+ "Buch-Kategorien (Angeln, Mining, Insel …) findest du über ihren Namen.");
				info("Über der Suchleiste steht die Trefferzahl, z. B. „10 Treffer · Kiste 6 · Inventar 4 · 140 Stück“, und bei Büchern die Stufen "
						+ "(„Tank: 5× I · 5× II“). Ist die Zeile zu lang, steht der ganze Text im Tooltip.");
			}
			case LOCK -> initLock();
			case INVVALUE -> {
				section("INVENTARWERT");
				addRenderableWidget(areaToggle(cx0, rowY, cw, "Anzeige im aktuellen Bereich", "inventory"));
				rowY += 19;
				info("Solange dein Inventar offen ist, zeigt eine Box den Gesamtwert aller Items aus deiner Preisliste "
						+ "(Anzahl × Preis). Verschieben mit J. Preise: config/blazetracker-preise.json");
			}
			case TOOLTIP -> {
				section("ITEMWERT");
				rowToggle("Gems-Wert eines Stacks im Tooltip", () -> cfg().tooltipValue, () -> cfg().tooltipValue = !cfg().tooltipValue);
				info("Fährst du über ein Item aus deiner Preisliste, steht im Tooltip z. B. „Wert: 64 × 2 = 128 Gems“.");
				section("ENCHANTS");
				rowToggle("Chance im Item-Tooltip", () -> cfg().enchantChanceTooltip, () -> cfg().enchantChanceTooltip = !cfg().enchantChanceTooltip);
				info("Hinter jeder Enchant-Zeile eines Items steht die Chance seiner Stufe in Grau, z. B. „Doppelfang V  (35,4 %)“ – "
						+ "bei „Wirkt immer“ der aus dem Wiki errechnete Wert (≈). Alle Stufen siehst du im Tab WIKI.");
			}
			case PLANNER -> {
				rowToggle("Crafting-Planer im Inventar", () -> cfg().plannerEnabled, () -> cfg().plannerEnabled = !cfg().plannerEnabled);
				initPlanner();
			}
			case BOOSTERTIMERS -> initBoosterTimers();
			case KIT -> initKit();
			case SKILLTREE -> {
				section("SKILL TREE");
				rowToggle("Stufen im Menü /skilltree markieren", () -> cfg().skillTreeMark, () -> cfg().skillTreeMark = !cfg().skillTreeMark);
				info("Im Menü /skilltree: Skills auf maximaler Stufe (z. B. 5 / 5, 10 / 10) werden leicht grün hinterlegt. "
						+ "Bei allen anderen steht die aktuelle Stufe klein unten rechts auf dem Slot, z. B. „4/5“ (gelb) oder „0/5“ (rot). "
						+ "Gelesen wird die Zeile „Stufe: X / Y“ aus dem Tooltip.");
			}
			case AREAS -> initAreas();
			case SKINS -> initSkins();
			case TOOLLOOK -> initToolLook();
			case TEXTURES -> initTextures();
			case STYLE -> initStyle();
			case STYLEBOXES -> initStyleBoxes();
			case PERF -> {
				section("LEISTUNGSMODUS");
				rowToggle("Leistungsmodus an", () -> cfg().performanceMode, () -> cfg().performanceMode = !cfg().performanceMode);
				info("Für schwache PCs. Wenn an: alle Anzeigen und Scans aktualisieren halb so oft, "
						+ "Leucht-Rahmen (Block-Highlight, Waypoints, Route) ohne die durchsichtige Glow-Ebene, Menü ohne Animationen. "
						+ "Auch die Neuen: Trefferzahl höchstens 2× pro Sekunde, Buch-Animation mit weniger Items und ohne Lichtstrahlen.");
				info("Auch ohne Leistungsmodus ist Lenzo QOL sparsam: teure Arbeit (Inventar-Scans, Tooltips, Suchmuster, "
						+ "Bodenhöhe der Pfeile, Skins, Bossleiste) läuft nur alle paar Ticks statt in jedem Bild.");
			}
			case HUDLIST -> initHudList();
			case PROF_EXPORT -> initProfExport();
			case PROF_IMPORT -> initProfImport();
			case PROF_OWN -> initProfOwn();
			case PROF_BACKUPS -> initProfBackups();
			case WIKI -> initEnchants();
			case CATALOG -> initCatalog();
		}
	}

	/** Zeichnet die Teile einer Seite, die keine Widgets sind. */
	private void drawPage(GuiGraphicsExtractor g, int mx, int my) {
		if (styleBox != null) {
			drawBoxPreview(g);
			return;
		}
		switch (page) {
			case WAVES_STATS -> drawWavesStats(g);
			case WAVES_HISTORY -> drawWavesHistory(g);
			case PVEXP -> drawSkill(g, de.blazetracker.SkillXp.Skill.PVE);
			case MININGXP -> drawSkill(g, de.blazetracker.SkillXp.Skill.MINING);
			case FISHINGXP -> drawSkill(g, de.blazetracker.SkillXp.Skill.FISHING);
			case MYTEAM -> drawMyTeam(g);
			case ENEMIES -> drawEnemies(g);
			case BOOKLEVEL -> drawBookLevel(g);
			case DISCORD_ALERT -> drawDiscordAlert(g);
			case DISCORD_REMIND -> drawDiscordRemind(g);
			case BOOKANIM -> drawBookAnim(g);
			case GEM_GOAL, GEM_LOOK, GEM_ANIM -> drawGem(g);
			case CASES -> drawCases(g);
			case BOOKFILTER -> drawBookFilter(g);
			case CASELOCK -> drawCaseLock(g);
			case WAYPOINTS -> drawWaypoints(g);
			case ROUTE -> drawRoute(g);
			case WPSHARE -> drawShare(g);
			case BLOCKS -> drawBlocks(g);
			case LOCK -> drawLockWarning(g, cx0, lockWarnY);
			case PLANNER -> drawPlannerPage(g);
			case AREAS -> drawAreas(g);
			case SKINS -> drawSkins(g, mx, my);
			case TOOLLOOK -> drawToolLook(g, mx, my);
			case TEXTURES -> drawTextures(g);
			case STYLE -> drawStyle(g);
			case STYLEBOXES -> drawStyleBoxes(g);
			case HUDLIST -> drawHudList(g);
			case PROF_IMPORT, PROF_OWN -> drawProfPreview(g);
			case PROF_BACKUPS -> drawProfBackups(g);
			case WIKI -> drawEnchants(g, mx, my);
			case CATALOG -> drawCatalog(g, mx, my);
			default -> { }
		}
	}

	// ================================================================== Karten-Raster und Suche

	private List<Slot> gridSlots() {
		List<Slot> l = new ArrayList<>();
		for (Card c : Card.values()) if (c.cat == cat) l.add(new Slot(c, null, c.title, null, null, c.icon, false));
		return l;
	}

	private static String norm(String s) {
		return s.toLowerCase(Locale.ROOT).replace('-', ' ').replace('/', ' ').replaceAll("\\s+", " ").strip();
	}

	/** Suchtreffer: Karten (Titel/Beschreibung) und Unterseiten (Name/Suchbegriffe) – Klick springt direkt dorthin. */
	private List<Slot> searchSlots() {
		List<Slot> out = new ArrayList<>();
		String q = norm(query);
		if (q.isEmpty()) return out;
		if (q.contains("lenzo")) out.add(new Slot(null, null, CREATOR_CODE, "Danke für deinen Support ♥", "", ItemStack.EMPTY, true));
		for (Card c : Card.values()) {
			if (c == Card.WPTAB) continue;   // gleiche Seiten wie „Kisten-Spots“
			String path = c.cat != null ? c.cat.label + " › " + c.title : topOf(c).label;
			boolean cardHit = norm(c.title).contains(q) || norm(c.desc).contains(q);
			if (cardHit && c.cat != null) out.add(new Slot(c, null, c.title, path, c.desc, c.icon, false));
			for (Tab t : c.subs) {
				String kw = null;
				if (norm(t.label).contains(q)) kw = t.label;
				else for (String k : t.keys) if (norm(k).contains(q)) { kw = k; break; }
				if (kw == null && !(cardHit && c.cat == null)) continue;
				if (cardHit && c.cat != null && c.subs.length == 1 && kw != null && kw.equals(t.label)) continue;   // gleiche Seite wie die Karte
				String where = c.subs.length > 1 || c.cat == null ? path + " › " + t.label : path;
				String hint = kw == null || kw.equals(t.label) ? "" : "„" + kw + "“";
				out.add(new Slot(c, t, t.label, where, hint, c.icon, false));
			}
		}
		return out;
	}

	private void buildGrid(List<Slot> list) {
		slots.addAll(list);
		cols = cw >= 470 ? 3 : cw >= 290 ? 2 : 1;
		colW = (cw - (cols - 1) * GAP) / cols;
		int rows = (slots.size() + cols - 1) / cols;
		extraBottom = cy0 + Math.max(0, rows * (CARD_H + GAP) - GAP);
		if (slots.isEmpty()) extraBottom = cy0 + 40;
		if (hoverT.length != slots.size()) hoverT = new float[slots.size()];
	}

	private void drawGrid(GuiGraphicsExtractor g, int mx, int my) {
		long now = System.currentTimeMillis();
		float dt = lastFrame == 0 ? 0 : Math.min(100, now - lastFrame);
		if (slots.isEmpty()) {
			emptyState(g, cy0, mode() == Mode.RESULTS ? "Nichts gefunden – andere Suche probieren" : "Keine Module");
			return;
		}
		for (int i = 0; i < slots.size(); i++) {
			int r = i / cols, c = i % cols;
			int x = cx0 + c * (colW + GAP), y = cy0 + r * (CARD_H + GAP);
			boolean hov = mx >= x && mx < x + colW && my >= y && my < y + CARD_H;
			// Hover-Animation (80 ms), im Leistungsmodus sofort
			if (i < hoverT.length) {
				float target = hov ? 1f : 0f;
				hoverT[i] = perf() ? target : hoverT[i] + Math.signum(target - hoverT[i]) * Math.min(Math.abs(target - hoverT[i]), dt / 80f);
			}
			if (y + CARD_H < viewTop - 2 || y > viewBot + 2) continue;
			drawCard(g, slots.get(i), x, y, colW, i < hoverT.length ? hoverT[i] : (hov ? 1 : 0), mx, my);
		}
	}

	private int cardBg() {
		return light() ? 0xFF243040 : UiDraw.CARD;
	}

	private void drawCard(GuiGraphicsExtractor g, Slot s, int x, int y0, int w, float hv, int mx, int my) {
		int y = y0 - Math.round(hv);   // hebt sich beim Hovern leicht ab
		int h = CARD_H;
		if (s.special()) {
			// Goldene Sonder-Karte (Suche „lenzo“)
			g.fillGradient(x, y, x + w, y + h, 0xFF4A3A12, 0xFF2A210A);
			UiDraw.round2Outline(g, x, y, w, h, UiDraw.GOLD);
			drawHeart(g, x + 10, y + (h - 14) / 2);
			// „Creator Code: Lenzo“ immer vollständig: notfalls verkleinert, die Dankeszeile bricht um
			int room = w - 44;
			int tw = width(s.title(), true);
			float sc = tw <= room ? 1f : Math.max(0.6f, room / (float) tw);
			g.pose().pushMatrix();
			g.pose().translate(x + 36, y + 8 + (1 - sc) * 4);
			g.pose().scale(sc, sc);
			g.text(this.font, Component.literal(fit(s.title(), (int) (room / sc), true)).withStyle(st -> st.withBold(true)), 0, 0, UiDraw.GOLD, true);
			g.pose().popMatrix();
			List<String> thanks = wrapWords(s.line1(), room);
			for (int k = 0; k < Math.min(2, thanks.size()); k++)
				g.text(this.font, fit(thanks.get(k), room, false), x + 36, y + 20 + k * 10, 0xFFF5E6B8, false);
			return;
		}
		Card c = s.card();
		boolean toggleCard = s.sub() == null && onOf(c) != null;
		boolean on = toggleCard && onOf(c).getAsBoolean();
		UiDraw.round2(g, x, y, w, h, UiDraw.mix(cardBg(), light() ? 0xFF2E3B4D : 0xFF222C38, hv));
		UiDraw.round2Outline(g, x, y, w, h, UiDraw.mix(UiDraw.BORDER, UiDraw.alpha(UiDraw.accent(), 0xC0), hv));
		if (on) g.fill(x, y + 4, x + 2, y + h - 4, UiDraw.GREEN);
		// Icon groß
		g.pose().pushMatrix();
		g.pose().translate(x + 8, y + (h - 24) / 2f);
		g.pose().scale(1.5f, 1.5f);
		g.item(s.icon(), 0, 0);
		g.pose().popMatrix();
		int tx = x + 38, right = x + w - 6;
		// AN/AUS-Pill oben rechts
		int pillW = 0;
		if (toggleCard) {
			String t = on ? "AN" : "AUS";
			pillW = this.font.width(t) + 8;
			int px = right - pillW, py = y + 5;
			UiDraw.round2(g, px, py, pillW, 11, on ? 0x334ADE80 : 0x33FF5C5C);
			UiDraw.round2Outline(g, px, py, pillW, 11, on ? 0xA04ADE80 : 0x80FF5C5C);
			g.text(this.font, t, px + 4, py + 2, on ? UiDraw.GREEN : 0xFFFF8080, false);
			hit(px - 1, py - 1, pillW + 2, 13, () -> { toggle(c); }, null);
		}
		// „…“-Knopf unten rechts öffnet die Einstellungen
		int dx = right - 14, dy = y + h - 15;
		boolean dh = mx >= dx && mx < dx + 14 && my >= dy && my < dy + 11;
		UiDraw.round2(g, dx, dy, 14, 11, dh ? UiDraw.SURFACE_HOVER : UiDraw.SURFACE);
		if (dh) UiDraw.round2Outline(g, dx, dy, 14, 11, UiDraw.accent());
		g.centeredText(this.font, "…", dx + 7, dy + 1, dh ? UiDraw.accent() : UiDraw.TEXT_DIM);
		hit(dx - 1, dy - 1, 16, 13, () -> open(c, s.sub()), null);
		// Titel (Versalien, fett) und zwei Zeilen Beschreibung
		int titleW = right - tx - (pillW > 0 ? pillW + 4 : 0);
		String tt = s.title().toUpperCase(Locale.ROOT);
		int ttw = this.font.width(Component.literal(tt).withStyle(st -> st.withBold(true)));
		if (ttw <= titleW) {
			g.text(this.font, Component.literal(tt).withStyle(st -> st.withBold(true)), tx, y + 7, UiDraw.TEXT, false);
		} else {
			// zu lang: erst bis 75 % verkleinern, erst danach mit „…“ kürzen
			float sc = Math.max(0.75f, titleW / (float) ttw);
			g.pose().pushMatrix();
			g.pose().translate(tx, y + 7 + (1 - sc) * 4);
			g.pose().scale(sc, sc);
			g.text(this.font, Component.literal(fit(tt, (int) (titleW / sc), true)).withStyle(st -> st.withBold(true)), 0, 0, UiDraw.TEXT, false);
			g.pose().popMatrix();
		}
		int dw = right - tx - 18;
		if (s.sub() == null && s.line1() == null) {
			List<String> lines = cardDesc(c.desc, Math.max(20, dw));
			for (int k = 0; k < lines.size(); k++) g.text(this.font, lines.get(k), tx, y + 19 + k * 10, 0xFF9AA4B2, false);
		} else {
			g.text(this.font, fit(s.line1() == null ? "" : s.line1(), dw, false), tx, y + 19, 0xFF9AA4B2, false);
			if (s.line2() != null && !s.line2().isEmpty()) g.text(this.font, fit(s.line2(), dw, false), tx, y + 29, UiDraw.accent(), false);
		}
		// NEU-Abzeichen oben links
		if (c.isNew && !cfg().seenCards.contains(c.name())) {
			g.pose().pushMatrix();
			g.pose().translate(x + 3, y + 3);
			g.pose().scale(0.75f, 0.75f);
			int bw = this.font.width("NEU") + 5;
			UiDraw.round2(g, 0, 0, bw, 11, UiDraw.GOLD);
			g.text(this.font, Component.literal("NEU").withStyle(st -> st.withBold(true)), 2, 2, 0xFF2A2108, false);
			g.pose().popMatrix();
		}
		// Ganze Karte: AN/AUS (Karte mit Schalter) bzw. öffnen
		hit(x, y, w, h, toggleCard ? () -> toggle(c) : () -> open(c, s.sub()), () -> open(c, s.sub()));
	}

	private final Map<String, Wrapped> cardDescCache = new HashMap<>();

	/** Höchstens 2 Zeilen Kartenbeschreibung; gibt es mehr, endet die zweite mit „…“. Zwischengespeichert. */
	private List<String> cardDesc(String desc, int w) {
		Wrapped c = cardDescCache.get(desc);
		if (c != null && c.w() == w) return c.lines();
		List<String> all = wrapWords(desc, w);
		List<String> out = new ArrayList<>(2);
		if (!all.isEmpty()) out.add(fit(all.get(0), w, false));
		if (all.size() == 2) out.add(fit(all.get(1), w, false));
		else if (all.size() > 2) out.add(fit(all.get(1) + " " + all.get(2), w, false));
		cardDescCache.put(desc, new Wrapped(w, out));
		return out;
	}

	/** Text auf eine Breite kürzen (mit „…“). */
	private String fit(String s, int w, boolean bold) {
		if (s == null) return "";
		if (width(s, bold) <= w) return s;
		String e = "…";
		int lo = 0, hi = s.length();
		while (lo < hi) {
			int mid = (lo + hi + 1) / 2;
			if (width(s.substring(0, mid) + e, bold) <= w) lo = mid;
			else hi = mid - 1;
		}
		return s.substring(0, lo).stripTrailing() + e;
	}

	private int width(String s, boolean bold) {
		return bold ? this.font.width(Component.literal(s).withStyle(st -> st.withBold(true))) : this.font.width(s);
	}

	/** Kleines Pixel-Herz (14×12). */
	private static void drawHeart(GuiGraphicsExtractor g, int x, int y) {
		String[] px = {
				".XX...XX.",
				"XXXX.XXXX",
				"XXXXXXXXX",
				"XXXXXXXXX",
				".XXXXXXX.",
				"..XXXXX..",
				"...XXX...",
				"....X...."};
		for (int r = 0; r < px.length; r++)
			for (int c = 0; c < px[r].length(); c++)
				if (px[r].charAt(c) == 'X') g.fill(x + c * 2, y + r * 2, x + c * 2 + 2, y + r * 2 + 2, r < 2 && c % 4 == 1 ? 0xFFFF8FA8 : 0xFFE8344E);
	}

	/** Klickfläche im Inhalt (nur der sichtbare Teil zählt). */
	private void hit(int x, int y, int w, int h, Runnable left, Runnable right) {
		int y0 = Math.max(y, viewTop), y1 = Math.min(y + h, viewBot);
		if (y1 <= y0) return;
		contentHits.add(new Hit(x, y0, w, y1 - y0, left, right));
	}

	// ================================================================== Eingaben

	private boolean inView(double mx, double my) {
		return mx >= cx0 - 4 && mx < cx0 + cw + 4 && my >= viewTop && my < viewBot;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x(), my = event.y();
		int button = event.button();
		if (button == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) {
			for (Hit h : List.copyOf(chromeHits)) {
				if (h.contains(mx, my)) {
					h.left().run();
					return true;
				}
			}
		}
		boolean in = inView(mx, my);
		List<AbstractWidget> hidden = new ArrayList<>();
		if (!in) {
			// Inhalt außerhalb des sichtbaren Bereichs darf keine Klicks bekommen
			for (AbstractWidget w : contentW) if (w.visible) { w.visible = false; hidden.add(w); }
		}
		try {
			if (super.mouseClicked(event, doubleClick)) return true;
		} finally {
			for (AbstractWidget w : hidden) w.visible = true;
		}
		if (in) {
			for (Hit h : List.copyOf(contentHits)) {
				if (!h.contains(mx, my)) continue;
				Runnable r = button == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT ? h.right() : h.left();
				if (button != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT
						&& button != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT) return false;
				if (r == null) return true;
				r.run();
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double sx, double sy) {
		if (sy == 0 || !inView(mx, my)) return super.mouseScrolled(mx, my, sx, sy);
		int dir = sy < 0 ? 1 : -1;
		boolean detail = page == Tab.CATALOG && detailId != null && mode() == Mode.PAGE && styleBox == null;
		int lmax = detail ? detailMax : listMax;
		int lcur = detail ? detailScroll : listScroll;
		boolean pageCan = dir > 0 ? pageScroll < pageMax : pageScroll > 0;
		boolean listCan = lmax >= 0 && (dir > 0 ? lcur < lmax : lcur > 0);
		// Runter: erst die Seite, dann die Liste – hoch: erst die Liste, dann die Seite
		if (dir > 0 ? (pageCan || !listCan) : (!listCan)) {
			if (!pageCan) return true;
			pageScroll = Math.clamp(pageScroll + dir * 24L, 0, pageMax);
			if (mode() == Mode.GRID) gridScroll = pageScroll;
			rebuildWidgets();
			return true;
		}
		if (detail) {
			detailScroll = Math.clamp(detailScroll + dir * 14L, 0, Math.max(0, detailMax));
			return true;
		}
		listScroll = Math.max(0, listScroll + dir);
		rebuildWidgets();
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int k = event.key();
		if (k == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
			if (!back()) onClose();
			return true;
		}
		if (k == com.mojang.blaze3d.platform.InputConstants.KEY_F && (event.hasControlDown() || event.hasControlDownWithQuirk())) {
			if (searchBox != null) {
				setFocused(searchBox);
				searchBox.moveCursorToEnd(false);
			}
			return true;
		}
		if (k == com.mojang.blaze3d.platform.InputConstants.KEY_TAB && !(getFocused() instanceof EditBox)) {
			int n = Cat.values().length;
			int i = (topTab == Top.MODS ? cat.ordinal() : -1) + (event.hasShiftDown() ? -1 : 1);
			selectCat(Cat.values()[Math.floorMod(i, n)]);
			return true;
		}
		return super.keyPressed(event);
	}

	// ================================================================== Zeichnen

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		super.extractBackground(g, mouseX, mouseY, delta);   // Spielwelt unscharf + abgedunkelt
	}

	private int panelColor() {
		int a = Math.round(Math.clamp(cfg().style.menuAlpha, 20, 100) * 2.48f);
		return UiDraw.alpha(light() ? 0xFF1F2A36 : 0xFF0F1419, a);
	}

	private int sideColor() {
		int a = Math.round(Math.clamp(cfg().style.menuAlpha + 6, 20, 100) * 2.5f);
		return UiDraw.alpha(light() ? 0xFF26323F : 0xFF141A21, a);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		if (lastViewKey.isEmpty()) lastViewKey = viewKey();
		long now = System.currentTimeMillis();
		float t = perf() ? 1f : Math.clamp((now - openedAt) / 120f, 0f, 1f);
		boolean anim = t < 1f;
		if (anim) {
			float s = 0.95f + 0.05f * (1f - (1f - t) * (1f - t));
			g.pose().pushMatrix();
			g.pose().translate(this.width / 2f, this.height / 2f);
			g.pose().scale(s, s);
			g.pose().translate(-this.width / 2f, -this.height / 2f);
		}

		// Glas-Panel mit Schatten
		UiDraw.round2(g, left + 2, ptop + 3, pw, ph, 0x50000000);
		UiDraw.round2(g, left, ptop, pw, ph, panelColor());
		UiDraw.round2Outline(g, left, ptop, pw, ph, light() ? 0x50FFFFFF : 0x38FFFFFF);
		// Seitenleiste als eigene, abgerundete Spalte
		UiDraw.round2(g, left + 3, ptop + 3, SB - 6, ph - 6, sideColor());
		UiDraw.round2Outline(g, left + 3, ptop + 3, SB - 6, ph - 6, 0x22FFFFFF);
		// Trennlinien Kopf- und Fußzeile
		g.fill(left + SB + 4, ptop + HEAD - 1, left + pw - 4, ptop + HEAD, 0x26FFFFFF);
		g.fill(left + SB + 4, ptop + ph - FOOT, left + pw - 4, ptop + ph - FOOT + 1, 0x1AFFFFFF);

		drawSidebar(g, mouseX, mouseY);
		drawHeader(g, mouseX, mouseY);
		drawContent(g, mouseX, mouseY, delta);
		super.extractRenderState(g, mouseX, mouseY, delta);   // Suchfeld
		drawFooter(g, mouseX, mouseY);
		drawToast(g);
		drawBubble(g);

		if (anim) {
			UiDraw.round2(g, left, ptop, pw, ph, UiDraw.alpha(light() ? 0xFF1F2A36 : 0xFF0F1419, Math.round((1f - t) * 230)));
			g.pose().popMatrix();
		}
		lastFrame = now;
	}

	private void drawSidebar(GuiGraphicsExtractor g, int mx, int my) {
		// Logo (RandyMC-„R“)
		g.blit(RenderPipelines.GUI_TEXTURED, LOGO, logoRect.x(), logoRect.y(), 0f, 0f, logoRect.w(), logoRect.h(), 64, 64, 64, 64);
		g.fill(left + 10, ptop + 32, left + SB - 10, ptop + 33, 0x22FFFFFF);
		// Kategorien: großes Icon, kleine Beschriftung darunter
		for (int i = 0; i < Cat.values().length; i++) {
			Cat c = Cat.values()[i];
			Rect r = catRect(i);
			boolean sel = topTab == Top.MODS && cat == c && query.isBlank();
			boolean hov = r.contains(mx, my);
			if (sel) {
				UiDraw.round2(g, r.x(), r.y(), r.w(), r.h(), UiDraw.alpha(UiDraw.accent(), 0x2A));
				UiDraw.round2Outline(g, r.x(), r.y(), r.w(), r.h(), UiDraw.alpha(UiDraw.accent(), 0x90));
				g.fill(r.x() - 1, r.y() + 4, r.x() + 1, r.y() + r.h() - 4, UiDraw.accent());
			} else if (hov) {
				UiDraw.round2(g, r.x(), r.y(), r.w(), r.h(), 0x18FFFFFF);
				UiDraw.round2Outline(g, r.x(), r.y(), r.w(), r.h(), UiDraw.alpha(UiDraw.accent(), 0x40));
			}
			boolean label = !iconsOnly && r.h() >= 32;
			float sc = r.h() >= 40 ? 1.5f : r.h() >= 26 ? 1.25f : 1f;
			int isz = Math.round(16 * sc);
			int iy = label ? r.y() + Math.max(2, (r.h() - isz - 9) / 2) : r.y() + (r.h() - isz) / 2;
			g.pose().pushMatrix();
			g.pose().translate(r.x() + (r.w() - isz) / 2f, iy);
			g.pose().scale(sc, sc);
			g.item(c.icon, 0, 0);
			g.pose().popMatrix();
			if (label) {
				g.pose().pushMatrix();
				g.pose().translate(r.x() + r.w() / 2f, iy + isz + 1);
				g.pose().scale(0.75f, 0.75f);
				g.centeredText(this.font, c.label, 0, 0, sel ? UiDraw.TEXT : hov ? 0xFFC8D0DA : UiDraw.TEXT_DIM);
				g.pose().popMatrix();
			}
			if (iconsOnly && hov) g.setTooltipForNextFrame(Component.literal(c.label), mx, my);
		}
		drawFigure(g, mx, my);
	}

	/** Selbst gezeichnete Pixel-Figur (Steve-artig) unten in der Seitenleiste. */
	private static final String[] FIGURE = {
			"HHHHHHHH",
			"HHHHHHHH",
			"HSSSSSSH",
			"SWBSSBWS",
			"SSSNNSSS",
			"SSMMMMSS",
			"STTTTTTS",
			"STTTTTTS",
			"STTTTTTS",
			"..PPPP..",
			"..PP.PP.",
			"..PP.PP.",
			"..PP.PP.",
			"..GG.GG."};

	private void drawFigure(GuiGraphicsExtractor g, int mx, int my) {
		int u = figureRect.h() >= 30 ? 2 : 1;
		int fw = 8 * u, fh = FIGURE.length * u;
		long since = System.currentTimeMillis() - figureJumpAt;
		int jump = since < 450 && !perf() ? Math.round((float) Math.sin(Math.PI * since / 450.0) * 8) : 0;
		int x = left + (SB - fw) / 2, y = figureRect.y() + figureRect.h() - fh - jump;
		boolean hov = figureRect.contains(mx, my);
		for (int r = 0; r < FIGURE.length; r++) {
			String row = FIGURE[r];
			for (int c = 0; c < row.length(); c++) {
				int col = switch (row.charAt(c)) {
					case 'H' -> 0xFF4A3220;
					case 'S' -> 0xFFC9946E;
					case 'W' -> 0xFFFFFFFF;
					case 'B' -> 0xFF4655B8;
					case 'N' -> 0xFFA9714F;
					case 'M' -> 0xFF7A4532;
					case 'T' -> 0xFF2FB5B5;
					case 'P' -> 0xFF35408F;
					case 'G' -> 0xFF5C5C5C;
					default -> 0;
				};
				if (col != 0) g.fill(x + c * u, y + r * u, x + (c + 1) * u, y + (r + 1) * u, col);
			}
		}
		if (hov && since > 3000) g.setTooltipForNextFrame(Component.literal("…?").withStyle(st -> st.withColor(0x9AA4B2)), mx, my);
	}

	/** Sprechblase der Figur („Creator Code: Lenzo“, 3 s). */
	private void drawBubble(GuiGraphicsExtractor g) {
		long since = System.currentTimeMillis() - figureJumpAt;
		if (since > 3000) return;
		int tw = this.font.width(CREATOR_CODE);
		int bx = left + SB - 8, by = figureRect.y() - 6;
		int w = tw + 10, h = 14;
		if (bx + w > left + pw - 4) bx = left + pw - 4 - w;
		g.nextStratum();
		UiDraw.round2(g, bx, by - h, w, h, 0xF0F5F7FA);
		UiDraw.round2Outline(g, bx, by - h, w, h, UiDraw.GOLD);
		// Spitze zur Figur
		g.fill(bx + 2, by - 1, bx + 6, by, 0xF0F5F7FA);
		g.fill(bx, by, bx + 3, by + 1, 0xF0F5F7FA);
		g.text(this.font, CREATOR_CODE, bx + 5, by - h + 3, 0xFF8A6A10, false);
	}

	private void drawHeader(GuiGraphicsExtractor g, int mx, int my) {
		// Tabs in Versalien, aktiver Tab mit hellem Rahmen
		for (Top t : Top.values()) {
			Rect r = tabRects.get(t);
			if (r == null) continue;
			boolean sel = topTab == t && (t != Top.MODS || query.isBlank() || true);
			boolean hov = r.contains(mx, my);
			if (sel) {
				UiDraw.round2(g, r.x(), r.y(), r.w(), r.h(), 0x18FFFFFF);
				UiDraw.round2Outline(g, r.x(), r.y(), r.w(), r.h(), light() ? 0xD0FFFFFF : 0xB0E9EEF3);
			} else if (hov) {
				UiDraw.round2(g, r.x(), r.y(), r.w(), r.h(), 0x10FFFFFF);
				UiDraw.round2Outline(g, r.x(), r.y(), r.w(), r.h(), UiDraw.alpha(UiDraw.accent(), 0x50));
			}
			Component lbl = Component.literal(t.label).withStyle(st -> st.withBold(true));
			int col = sel ? UiDraw.TEXT : hov ? 0xFFC8D0DA : UiDraw.TEXT_DIM;
			g.pose().pushMatrix();
			g.pose().translate(r.x() + r.w() / 2f, r.y() + (r.h() - 8 * tabScale) / 2f + (tabScale < 1 ? 0.5f : 0f));
			g.pose().scale(tabScale, tabScale);
			g.centeredText(this.font, lbl, 0, 0, col);
			g.pose().popMatrix();
		}
		// Suchfeld-Hintergrund
		boolean focus = searchBox != null && searchBox.isFocused();
		UiDraw.round2(g, searchRect.x(), searchRect.y(), searchRect.w(), searchRect.h(), light() ? 0xC0202A35 : 0xC00A0E12);
		UiDraw.round2Outline(g, searchRect.x(), searchRect.y(), searchRect.w(), searchRect.h(),
				focus ? UiDraw.accent() : searchRect.contains(mx, my) ? UiDraw.alpha(UiDraw.accent(), 0x60) : UiDraw.BORDER);
		// ☀ Hell/Dunkel
		boolean sh = sunRect.contains(mx, my);
		UiDraw.round2(g, sunRect.x(), sunRect.y(), sunRect.w(), sunRect.h(), light() ? 0x40F2C94C : sh ? 0x24FFFFFF : 0x12FFFFFF);
		UiDraw.round2Outline(g, sunRect.x(), sunRect.y(), sunRect.w(), sunRect.h(), light() ? 0xA0F2C94C : sh ? UiDraw.alpha(UiDraw.accent(), 0x80) : UiDraw.BORDER);
		g.centeredText(this.font, "☀", sunRect.x() + sunRect.w() / 2, sunRect.y() + 4, light() ? UiDraw.GOLD : sh ? UiDraw.TEXT : UiDraw.TEXT_DIM);
		if (sh) g.setTooltipForNextFrame(Component.literal(light() ? "Dunkles Glas" : "Helleres Glas"), mx, my);
		if (closeRect != null) {
			boolean ch = closeRect.contains(mx, my);
			UiDraw.round2(g, closeRect.x(), closeRect.y(), closeRect.w(), closeRect.h(), ch ? 0x40FF5C5C : 0x12FFFFFF);
			UiDraw.round2Outline(g, closeRect.x(), closeRect.y(), closeRect.w(), closeRect.h(), ch ? 0xC0FF5C5C : UiDraw.BORDER);
			g.centeredText(this.font, "✕", closeRect.x() + closeRect.w() / 2, closeRect.y() + 4, ch ? 0xFFFF8080 : UiDraw.TEXT_DIM);
		}
	}

	private void drawContent(GuiGraphicsExtractor g, int mx, int my, float delta) {
		contentHits.clear();
		boolean in = inView(mx, my);
		int cmx = in ? mx : -10_000, cmy = in ? my : -10_000;
		mouseXLast = cmx;
		mouseYLast = cmy;
		Mode m = mode();
		int titleY = ptop + HEAD + 4;
		if (m == Mode.GRID) {
			String t = cat.label.toUpperCase(Locale.ROOT);
			g.text(this.font, Component.literal(t).withStyle(st -> st.withBold(true)), cx0, titleY, UiDraw.GOLD, false);
			g.text(this.font, "  ·  " + slots.size() + (slots.size() == 1 ? " Modul" : " Module"),
					cx0 + this.font.width(Component.literal(t).withStyle(st -> st.withBold(true))), titleY, UiDraw.TEXT_DIM, false);
		} else if (m == Mode.RESULTS) {
			Component t = Component.literal("SUCHE").withStyle(st -> st.withBold(true));
			g.text(this.font, t, cx0, titleY, UiDraw.GOLD, false);
			g.text(this.font, "  ·  " + slots.size() + (slots.size() == 1 ? " Treffer" : " Treffer") + " für „" + fit(query.strip(), 120, false) + "“",
					cx0 + this.font.width(t), titleY, UiDraw.TEXT_DIM, false);
		} else {
			drawPageHead(g, mx, my);
		}

		g.enableScissor(cx0 - 4, viewTop, cx0 + cw + 4, viewBot);
		for (int[] c : cards) {
			UiDraw.round2(g, c[0], c[1], c[2], c[3], light() ? 0x24FFFFFF : 0x14FFFFFF);
			UiDraw.round2Outline(g, c[0], c[1], c[2], c[3], 0x18FFFFFF);
		}
		for (Object[] f : fields) {
			EditBox box = (EditBox) f[0];
			int[] r = (int[]) f[1];
			UiDraw.round2(g, r[0], r[1], r[2], r[3], 0xFF0B0F13);
			UiDraw.round2Outline(g, r[0], r[1], r[2], r[3], box.isFocused() ? UiDraw.accent() : UiDraw.BORDER);
		}
		for (Renderable r : contentR) {
			if (r instanceof AbstractWidget w && (w.getY() + w.getHeight() < viewTop || w.getY() > viewBot)) continue;
			r.extractRenderState(g, cmx, cmy, delta);
		}
		drawRows(g);
		for (Object[] h : headings) g.text(this.font, (String) h[0], (int) h[1], (int) h[2], UiDraw.GOLD, false);
		switch (m) {
			case GRID, RESULTS -> drawGrid(g, cmx, cmy);
			case PAGE -> drawPage(g, cmx, cmy);
		}
		g.disableScissor();

		// Scrollbalken rechts
		if (pageMax > 0) {
			int x = left + pw - 7, vh = viewBot - viewTop;
			int barH = Math.max(14, vh * vh / Math.max(1, pageH));
			int barY = viewTop + (vh - barH) * Math.clamp(pageScroll, 0, pageMax) / pageMax;
			g.fill(x, viewTop, x + 2, viewBot, 0x18FFFFFF);
			g.fill(x, barY, x + 2, barY + barH, UiDraw.accent());
		}
	}

	private void drawPageHead(GuiGraphicsExtractor g, int mx, int my) {
		int y = ptop + HEAD + 2;
		int tx = cx0;
		if (crumbBack != null) {
			boolean h = crumbBack.contains(mx, my);
			UiDraw.round2(g, crumbBack.x(), crumbBack.y(), crumbBack.w(), crumbBack.h(), h ? UiDraw.SURFACE_HOVER : UiDraw.SURFACE);
			UiDraw.round2Outline(g, crumbBack.x(), crumbBack.y(), crumbBack.w(), crumbBack.h(), h ? UiDraw.accent() : UiDraw.BORDER);
			g.centeredText(this.font, "‹", crumbBack.x() + 8, crumbBack.y() + 4, h ? UiDraw.accent() : UiDraw.TEXT);
			tx += 21;
		}
		// Brotkrumen: Teile davor gedimmt, letzter Teil hell
		int room = crumbRight - 6 - tx;
		String shown = fit(crumb, room, true);
		int sep = shown.lastIndexOf(" › ");
		if (sep >= 0 && shown.equals(crumb)) {
			String head = shown.substring(0, sep + 3), last = shown.substring(sep + 3);
			g.text(this.font, head, tx, y + 4, UiDraw.TEXT_DIM, false);
			g.text(this.font, Component.literal(last).withStyle(st -> st.withBold(true)), tx + this.font.width(head), y + 4, UiDraw.TEXT, false);
		} else {
			g.text(this.font, Component.literal(shown).withStyle(st -> st.withBold(true)), tx, y + 4, UiDraw.TEXT, false);
		}
		for (Object[] b : headButtons) {
			Rect r = (Rect) b[0];
			@SuppressWarnings("unchecked") Component lbl = ((java.util.function.Supplier<Component>) b[1]).get();
			boolean h = r.contains(mx, my);
			UiDraw.round2(g, r.x(), r.y(), r.w(), r.h(), h ? UiDraw.SURFACE_HOVER : UiDraw.SURFACE);
			UiDraw.round2Outline(g, r.x(), r.y(), r.w(), r.h(), h ? UiDraw.accent() : UiDraw.BORDER);
			g.centeredText(this.font, lbl, r.x() + r.w() / 2, r.y() + 4, UiDraw.TEXT);
		}
		// Pills
		for (Object[] p : pills) {
			Tab t = (Tab) p[0];
			Rect r = (Rect) p[1];
			boolean sel = t == page;
			boolean h = r.contains(mx, my);
			int bg = sel ? UiDraw.alpha(UiDraw.accent(), 0x30) : h ? 0x18FFFFFF : 0x0CFFFFFF;
			UiDraw.round2(g, r.x(), r.y(), r.w(), r.h(), bg);
			UiDraw.round2Outline(g, r.x(), r.y(), r.w(), r.h(), sel ? UiDraw.accent() : h ? UiDraw.alpha(UiDraw.accent(), 0x60) : UiDraw.BORDER);
			g.centeredText(this.font, fit(t.label, r.w() - 6, false), r.x() + r.w() / 2, r.y() + 3, sel ? UiDraw.TEXT : UiDraw.TEXT_DIM);
		}
	}

	private void drawFooter(GuiGraphicsExtractor g, int mx, int my) {
		int y = ptop + ph - FOOT + 3;
		int x0 = left + SB + 8, right = left + pw - 8;
		String areaLabel = de.blazetracker.Areas.current().label;
		// Creator Code ganz unten rechts, fast in Hintergrundfarbe
		g.pose().pushMatrix();
		float cs = 0.75f;
		int ccw = Math.round(this.font.width(CREATOR_CODE) * cs);
		int ccx = right - ccw, ccy = y + 1;
		boolean ch = mx >= ccx - 1 && mx < right + 1 && my >= ccy - 1 && my < ccy + 8;
		g.pose().translate(ccx, ccy);
		g.pose().scale(cs, cs);
		g.text(this.font, CREATOR_CODE, 0, 0, ch ? UiDraw.GOLD : (light() ? 0xFF2A3541 : 0xFF19212A), false);
		g.pose().popMatrix();
		if (ch) g.setTooltipForNextFrame(Component.literal("Danke für deinen Support ♥").withStyle(st -> st.withColor(0xF2C94C)), mx, my);
		// Online-Status
		String host = this.minecraft.getCurrentServer() != null ? this.minecraft.getCurrentServer().ip : null;
		boolean connected = this.minecraft.getConnection() != null;
		String status;
		int dot;
		if (host != null && connected) {
			if (!host.equals(footHost)) {
				footHost = host;
				footOnline = de.blazetracker.Waypoints.normalizeServer(host).contains("randymc") ? "Online: RandyMC.de" : "Online: " + host;
			}
			status = footOnline;
			dot = UiDraw.GREEN;
		} else if (connected && this.minecraft.isLocalServer()) {
			status = "Einzelspieler";
			dot = 0xFFF2C94C;
		} else {
			status = "Nicht verbunden";
			dot = 0xFF6A7480;
		}
		int stRight = ccx - 10;
		int avail = stRight - x0;
		// Text nur neu bauen, wenn sich Bereich, Status oder Breite ändern (keine Allokationen pro Frame).
		if (avail != footAvail || !areaLabel.equals(footArea) || !status.equals(footStatusRaw)) {
			footAvail = avail;
			footArea = areaLabel;
			footStatusRaw = status;
			layoutFooter(areaLabel, status, avail);
		}
		g.text(this.font, footL, x0, y, 0xFF6A7480, false);
		int sw = this.font.width(footS);
		int sx = stRight - sw;
		UiDraw.round(g, sx - 8, y + 2, 5, 5, dot);
		g.text(this.font, footS, sx, y, UiDraw.TEXT_DIM, false);
	}

	private String footHost, footOnline, footArea, footStatusRaw, footL = "", footS = "";
	private int footAvail = -1;

	/** Fußzeile: der Verbindungsstatus hat Vorrang, links wird zuerst gekürzt – „v3.0“ bleibt immer sichtbar. */
	private void layoutFooter(String areaLabel, String status, int avail) {
		final int gap = 20; // Punkt + Abstände
		int sw = this.font.width(status);
		String l = VERSION_LABEL + " · RandyMC · Bereich: " + areaLabel;
		if (this.font.width(l) + gap + sw > avail) l = VERSION_LABEL + " · Bereich: " + areaLabel;
		if (this.font.width(l) + gap + sw > avail) {
			int verW = this.font.width(VERSION_LABEL);
			if (verW + gap + sw > avail) {
				status = fit(status, Math.max(30, avail - verW - gap), false);
				sw = this.font.width(status);
			}
			int room = avail - sw - gap;
			String cut = fit(l, room, false);
			// Lohnt sich das Anschneiden nicht (nur „v3.0 · …“), steht nur die Version da.
			l = cut.length() <= VERSION_LABEL.length() + 4 ? VERSION_LABEL : cut;
		}
		footL = l;
		footS = status;
	}

	private void drawToast(GuiGraphicsExtractor g) {
		long left0 = toastUntil - System.currentTimeMillis();
		if (left0 <= 0 || toast.isEmpty()) return;
		int a = left0 < 300 ? (int) (left0 * 255 / 300) : 255;
		int w = this.font.width(toast) + 16, h = 16;
		int x = cx0 + (cw - w) / 2, y = viewBot - h - 4;
		g.nextStratum();
		UiDraw.round2(g, x, y, w, h, UiDraw.alpha(0xFF0B0F13, Math.min(a, 235)));
		UiDraw.round2Outline(g, x, y, w, h, UiDraw.alpha(toastColor, a));
		g.centeredText(this.font, toast, x + w / 2, y + 4, UiDraw.alpha(toastColor, Math.max(a, 8)));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		applyGemDraft();
		BlazeConfig c = BlazeConfig.get();
		c.menuCategory = cat.name();
		c.menuTab = topTab.name();
		c.menuScroll = topTab == Top.MODS && card == null ? pageScroll : gridScroll;
		c.save();
		this.minecraft.gui.setScreen(parent);
	}

	// ================================================================== Bausteine der Seiten (aus 2.x übernommen)

	// ================================================================== Bausteine der Seiten (3.0)

	/** Freie Textzeilen einer Seite: {Text, x, y, Farbe, max. Breite}. */
	private final List<Object[]> textLines = new ArrayList<>();
	private int detailMax = -1;
	private WaypointShare.Preview wpPreview;
	private String wpError;
	private JsonObject profPreview;
	private String profError;
	private int lockWarnY;
	private static final DateTimeFormatter DT_SHORT = DateTimeFormatter.ofPattern("HH:mm");
	private static final DateTimeFormatter DT_DAY = DateTimeFormatter.ofPattern("dd.MM. HH:mm");
	private static final DateTimeFormatter DT_FULL = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
	/** Seiten, deren Listen erst beim Zeichnen bis an die Unterkante gehen (Seite ist dann mindestens MIN_PAGE_H hoch). */
	private static final Set<Tab> LIST_PAGES = EnumSet.of(Tab.BOOKFILTER, Tab.SKINS, Tab.CATALOG, Tab.WAYPOINTS, Tab.TEXTURES,
			Tab.BLOCKS, Tab.CASES, Tab.MYTEAM, Tab.ENEMIES, Tab.ROUTE);

	private void card(int x, int y, int w, int h) {
		cards.add(new int[]{x, y, w, h});
	}

	private void heading(String text, int x, int y) {
		headings.add(new Object[]{text, x, y});
	}

	private EditBox field(int x, int y, int w, String value, int maxLen) {
		EditBox box = new EditBox(this.font, x + 5, y + 4, w - 10, 10, Component.empty());
		box.setBordered(false);
		box.setMaxLength(maxLen);
		box.setValue(value);
		box.setTextColor(UiDraw.TEXT);
		fields.add(new Object[]{box, new int[]{x, y, w, 16}});
		return addRenderableWidget(box);
	}

	private void section(String title) {
		rowLabels.add(new Object[]{"§SEC" + title, cx0, rowY + 2, cw});
		rowY += 15;
	}

	private void rowToggle(String label, BooleanSupplier get, Runnable flip) {
		addRenderableWidget(new FlatToggle(cx0, rowY, cw, 16, label, get, b -> { flip.run(); cfg().save(); }));
		rowY += 19;
	}

	private void rowSlider(String label, int min, int max, int cur, IntConsumer set, String suffix) {
		// Regler halb so breit wie die Seite; passt die Beschriftung nicht, wird er schmaler (bis 38 %)
		int sw = Math.min(cw / 2, Math.max(cw - this.font.width(label) - 16, Math.max(90, Math.round(cw * 0.38f))));
		rowLabels.add(new Object[]{label, cx0 + 6, rowY + 4, cw - sw - 10});
		addRenderableWidget(new FlatSlider(cx0 + cw - sw, rowY, sw, 16, "", min, max, cur, v -> { set.accept(v); cfg().save(); }).suffix(suffix));
		rowY += 19;
	}

	private EditBox rowField(String label, String value, int maxLen, java.util.function.Consumer<String> onChange) {
		rowLabels.add(new Object[]{label, cx0 + 6, rowY + 4, cw - 90 - 12});
		EditBox b = field(cx0 + cw - 90, rowY, 90, value, maxLen);
		b.setResponder(v -> { onChange.accept(v); cfg().save(); });
		rowY += 19;
		return b;
	}

	/** Zeile mit Beschriftung links und einem Knopf rechts, der bei jedem Klick weiterschaltet (Text wechselt). */
	private void rowCycle(String label, java.util.function.Supplier<String> text, Runnable next) {
		int bw = Math.min(150, Math.max(110, cw / 3));
		rowLabels.add(new Object[]{label, cx0 + 6, rowY + 4, cw - bw - 12});
		addRenderableWidget(new FlatButton(cx0 + cw - bw, rowY, bw, 16, () -> Component.literal(text.get()), b -> { next.run(); cfg().save(); }));
		rowY += 19;
	}

	private void rowButton(String label, String text, Runnable action) {
		int bw = Math.min(130, Math.max(70, this.font.width(text) + 14));
		rowLabels.add(new Object[]{label, cx0 + 6, rowY + 4, cw - bw - 12});
		addRenderableWidget(new FlatButton(cx0 + cw - bw, rowY, bw, 16, text, b -> { action.run(); rebuildWidgets(); }));
		rowY += 19;
	}

	/** Knopf mit Rückfrage („Sicher?“ – zweiter Klick innerhalb von 4 s führt aus). */
	private void rowConfirm(String label, String text, String key, Runnable action) {
		int bw = Math.min(130, Math.max(70, this.font.width(text) + 14));
		rowLabels.add(new Object[]{label, cx0 + 6, rowY + 4, cw - bw - 12});
		addRenderableWidget(confirmButton(cx0 + cw - bw, rowY, bw, text, key, action));
		rowY += 19;
	}

	private FlatButton confirmButton(int x, int y, int w, String text, String key, Runnable action) {
		return new FlatButton(x, y, w, 16,
				() -> confirming(key) ? Component.literal("Sicher?").withStyle(st -> st.withColor(0xFF5C5C)) : Component.literal(text),
				b -> {
					if (confirm(key)) {
						action.run();
						rebuildWidgets();
					}
				});
	}

	private void info(String text) {
		rowInfos.add(new Object[]{text, cx0, rowY + 2});
		rowY += 10 * this.font.split(Component.literal(text), cw).size() + 8;
	}

	/** Eine Textzeile in Farbe; ist sie zu lang, wird sie an Wortgrenzen umgebrochen. */
	private void line(String text, int color) {
		List<String> parts = wrapWords(text, cw - 12);
		for (int i = 0; i < parts.size(); i++) {
			textLines.add(new Object[]{parts.get(i), cx0 + 6, rowY + 1, color, cw - 12});
			rowY += i == parts.size() - 1 ? 11 : 10;
		}
	}

	private record Wrapped(int w, List<String> lines) {}

	private final Map<String, Wrapped> wrapCache = new HashMap<>();

	/**
	 * Wortumbruch an Leerzeichen; ein Wort, das allein nicht in die Zeile passt, wird an Bindestrichen getrennt
	 * („Custom-Mob-|Modelle“). Ergebnisse werden zwischengespeichert (keine Neuberechnung pro Bild).
	 */
	private List<String> wrapWords(String text, int w) {
		Wrapped cached = wrapCache.get(text);
		if (cached != null && cached.w() == w) return cached.lines();
		List<String> out = new ArrayList<>();
		if (this.font.width(text) <= w) {
			out.add(text);
		} else {
			// Teile: Wörter, zu lange Wörter zusätzlich nach jedem „-“ getrennt; space = Leerzeichen davor
			List<String> parts = new ArrayList<>();
			List<Boolean> space = new ArrayList<>();
			for (String word : text.split(" ")) {
				if (word.isEmpty()) continue;
				boolean first = true;
				if (this.font.width(word) > w && word.indexOf('-') > 0) {
					int start = 0;
					for (int i = 0; i < word.length(); i++) {
						if (word.charAt(i) == '-' && i > start && i < word.length() - 1) {
							parts.add(word.substring(start, i + 1));
							space.add(first);
							first = false;
							start = i + 1;
						}
					}
					parts.add(word.substring(start));
					space.add(first);
				} else {
					parts.add(word);
					space.add(true);
				}
			}
			StringBuilder cur = new StringBuilder();
			for (int i = 0; i < parts.size(); i++) {
				String t = cur.isEmpty() ? parts.get(i) : cur + (space.get(i) ? " " : "") + parts.get(i);
				if (cur.isEmpty() || this.font.width(t) <= w) {
					cur.setLength(0);
					cur.append(t);
				} else {
					out.add(cur.toString());
					cur.setLength(0);
					cur.append(parts.get(i));
				}
			}
			if (!cur.isEmpty()) out.add(cur.toString());
		}
		if (wrapCache.size() > 400) wrapCache.clear();
		wrapCache.put(text, new Wrapped(w, out));
		return out;
	}

	private void textAt(String text, int x, int y, int color, int maxW) {
		textLines.add(new Object[]{text, x, y, color, maxW});
	}

	private void drawRows(GuiGraphicsExtractor g) {
		for (Object[] r : rowLabels) {
			String t = (String) r[0];
			int x = (int) r[1], y = (int) r[2];
			if (y > viewBot || y + 10 < viewTop) continue;
			int mw = r.length > 3 ? (int) r[3] : cx0 + cw - x;
			if (t.startsWith("§SEC")) {
				String h = fit(t.substring(4), cw - 30, false);
				g.text(this.font, h, x + 14, y, UiDraw.GOLD, false);
				g.fill(x, y + 4, x + 10, y + 5, 0x40FFFFFF);
				g.fill(x + 18 + this.font.width(h), y + 4, x + cw, y + 5, 0x40FFFFFF);
			} else {
				String s = fit(t, mw, false);
				g.text(this.font, s, x, y, UiDraw.TEXT, false);
				if (!s.equals(t) && mouseXLast >= x && mouseXLast < x + mw && mouseYLast >= y - 2 && mouseYLast < y + 10)
					g.setTooltipForNextFrame(Component.literal(t), mouseXLast, mouseYLast);
			}
		}
		for (Object[] r : rowInfos) {
			int y = (int) r[2];
			if (y > viewBot) continue;
			g.textWithWordWrap(this.font, Component.literal((String) r[0]), (int) r[1], y, cw, UiDraw.TEXT_DIM, false);
		}
		for (Object[] r : textLines) {
			int y = (int) r[2];
			if (y > viewBot || y + 10 < viewTop) continue;
			g.text(this.font, fit((String) r[0], (int) r[4], false), (int) r[1], y, (int) r[3], false);
		}
	}

	/** Schalter für eine Anzeige im aktuellen Bereich. */
	private FlatToggle areaToggle(int x, int y, int w, String label, String key) {
		return new FlatToggle(x, y, w, 16, label,
				() -> Areas.visible(Areas.current(), key),
				b -> Areas.toggle(Areas.current(), key));
	}

	private static String keyName(net.minecraft.client.KeyMapping k) {
		if (k == null) return "?";
		String s = k.getTranslatedKeyMessage().getString();
		return s.isBlank() ? "–" : s;
	}

	private void openDir(Path dir) {
		try {
			Files.createDirectories(dir);
		} catch (IOException ignored) {
		}
		com.mojang.blaze3d.Blaze3D.openPath(dir);
	}

	private static String when(long ms) {
		if (ms <= 0) return "–";
		LocalDateTime t = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault());
		return t.toLocalDate().equals(LocalDate.now()) ? t.format(DT_SHORT) : t.format(DT_DAY);
	}

	/** Drei gleich breite Knöpfe in einer Zeile. */
	private int[] thirds() {
		int w = (cw - 8) / 3;
		return new int[]{cx0, cx0 + w + 4, cx0 + 2 * (w + 4), w, cw - 2 * (w + 4)};
	}

	// ================================================================== PvE › Wellen-Tracker

	private void waveToggle(int x, int w, String label, BooleanSupplier get, Runnable flip) {
		addRenderableWidget(new FlatToggle(x, rowY, w, 16, label, get, b -> {
			flip.run();
			cfg().save();
			de.blazetracker.WaveHud.INSTANCE.invalidate();
		}));
	}

	private void initWavesHud() {
		section("ZEILEN IM HUD");
		int tw = (cw - 4) / 2;
		waveToggle(cx0, tw, "Aktuelle Welle", () -> cfg().waveLineCurrent, () -> cfg().waveLineCurrent = !cfg().waveLineCurrent);
		waveToggle(cx0 + tw + 4, cw - tw - 4, "Run-Zeit · Ø · Best", () -> cfg().waveLineRun, () -> cfg().waveLineRun = !cfg().waveLineRun);
		rowY += 19;
		waveToggle(cx0, tw, "Ø je Welle", () -> cfg().waveLineWaves, () -> cfg().waveLineWaves = !cfg().waveLineWaves);
		waveToggle(cx0 + tw + 4, cw - tw - 4, "Runs · Wellen · Runs/h", () -> cfg().waveLineTotals, () -> cfg().waveLineTotals = !cfg().waveLineTotals);
		rowY += 19;
		addRenderableWidget(areaToggle(cx0, rowY, cw, "Anzeige im aktuellen Bereich (" + Areas.current().label + ")", "waves"));
		rowY += 19;
		section("SESSION");
		String pk = keyName(BlazeTrackerClient.wavePauseKey);
		boolean paused = cfg().wavePaused;
		rowButton(paused ? "Session ist pausiert" : "Session läuft", paused ? "Fortsetzen" : "Pausieren", () -> {
			boolean p = WaveTracker.togglePause();
			toast(p ? "Session pausiert" : "Session läuft weiter", p ? UiDraw.GOLD : UiDraw.GREEN);
		});
		info("Pause hält die Session an (Runs zählen dann nur noch für „Gesamt“). Taste dafür: [" + pk + "] – "
				+ "einstellbar unter Optionen › Steuerung. „Zurücksetzen“ oben setzt nur die Session zurück.");
		info("Gelesen werden nur die Bossleiste („Welle 2/3 » 5/12 Mobs“, „Geschafft » Neuer Kampf in 1:40“) und die Chat-Meldung "
				+ "„Welle n beginnt“. Ein Run = alle Wellen bis „Geschafft“. Verschwindet die Bossleiste mitten im Kampf länger als 20 s, "
				+ "zählt der Run als abgebrochen.");
	}

	private List<String[]> waveRows = List.of();
	private long waveRowsAt;
	private String waveIslandHead = "";

	private static boolean waveArrays(BlazeConfig.WaveStats s) {
		return s.waveCount != null && s.waveSumMs != null && s.waveBestMs != null;
	}

	private static int waveCount(BlazeConfig.WaveStats s, int i) {
		return waveArrays(s) && i < s.waveCount.length && i < s.waveSumMs.length && i < s.waveBestMs.length ? s.waveCount[i] : 0;
	}

	private static String[] waveRow(String label, BlazeConfig.WaveStats[] cols, java.util.function.Function<BlazeConfig.WaveStats, String> f) {
		String[] r = new String[cols.length + 1];
		r[0] = label;
		for (int i = 0; i < cols.length; i++) r[i + 1] = f.apply(cols[i]);
		return r;
	}

	/** Tabelle Session / Gesamt / Insel n (höchstens alle 0,5 s neu). */
	private List<String[]> waveRows() {
		long now = System.currentTimeMillis();
		if (now - waveRowsAt < 500 && !waveRows.isEmpty()) return waveRows;
		waveRowsAt = now;
		BlazeConfig c = cfg();
		int isl = WaveTracker.island();
		if (isl <= 0 && !c.waveHistory.isEmpty() && c.waveHistory.getFirst() != null) isl = c.waveHistory.getFirst().island;
		BlazeConfig.WaveStats is = isl > 0 ? c.waveByIsland.get(String.valueOf(isl)) : null;
		waveIslandHead = is != null ? "Insel " + isl : "";
		BlazeConfig.WaveStats[] cols = is != null
				? new BlazeConfig.WaveStats[]{c.waveSession, c.waveTotal, is}
				: new BlazeConfig.WaveStats[]{c.waveSession, c.waveTotal};
		List<String[]> out = new ArrayList<>();
		out.add(waveRow("Runs", cols, s -> Fmt.num(s.runs)));
		out.add(waveRow("Wellen", cols, s -> Fmt.num(s.waves)));
		out.add(waveRow("Abgebrochen", cols, s -> Fmt.num(s.aborts)));
		out.add(waveRow("Letzter Run", cols, s -> s.lastRunMs > 0 ? Fmt.clock(s.lastRunMs) : "–"));
		out.add(waveRow("Bester Run", cols, s -> s.bestRunMs > 0 ? Fmt.clock(s.bestRunMs) : "–"));
		out.add(waveRow("Ø Run", cols, s -> s.runs > 0 ? Fmt.clock(s.avgRunMs()) : "–"));
		int waves = 0;
		for (BlazeConfig.WaveStats s : cols)
			for (int i = 0; i < de.blazetracker.WaveMachine.MAX_WAVES; i++) if (waveCount(s, i) > 0) waves = Math.max(waves, i + 1);
		for (int i = 0; i < waves; i++) {
			int k = i;
			out.add(waveRow("Ø Welle " + (i + 1) + " (Best)", cols,
					s -> waveCount(s, k) > 0 ? Fmt.clock(s.avgWaveMs(k)) + " (" + Fmt.clock(s.waveBestMs[k]) + ")" : "–"));
		}
		out.add(waveRow("Runs/h", cols, s -> s.activeMs >= 60_000 ? Fmt.dec(s.runs * 3_600_000.0 / s.activeMs, 1) : "–"));
		out.add(waveRow("Wellen/h", cols, s -> s.activeMs >= 60_000 ? Fmt.dec(s.waves * 3_600_000.0 / s.activeMs, 1) : "–"));
		out.add(waveRow("Ø Wartezeit", cols, s -> s.waitCount > 0 ? Fmt.clock(s.waitSumMs / s.waitCount) : "–"));
		out.add(waveRow("Aktive Zeit", cols, s -> s.activeMs > 0 ? Fmt.hm(s.activeMs) : "–"));
		waveRows = out;
		return out;
	}

	private void initWavesStats() {
		waveRowsAt = 0;
		int n = waveRows().size();
		extraBottom = cy0 + 15 + n * 11 + 18;
	}

	private void drawWavesStats(GuiGraphicsExtractor g) {
		List<String[]> rows = waveRows();
		int ncol = waveIslandHead.isEmpty() ? 2 : 3;
		int lw = Math.clamp(cw * 36 / 100, 92, 150);
		int colW = (cw - lw) / ncol;
		int y = cy0;
		UiDraw.round2(g, cx0, y, cw, 13, 0x14FFFFFF);
		String[] heads = {"Session", "Gesamt", waveIslandHead};
		for (int c = 0; c < ncol; c++) {
			String h = fit(heads[c], colW - 6, false);
			g.text(this.font, h, cx0 + lw + (c + 1) * colW - 6 - this.font.width(h), y + 3, UiDraw.GOLD, false);
		}
		g.text(this.font, "Wert", cx0 + 6, y + 3, UiDraw.GOLD, false);
		y += 15;
		for (int i = 0; i < rows.size(); i++) {
			String[] r = rows.get(i);
			if (i % 2 == 1) g.fill(cx0, y - 1, cx0 + cw, y + 10, 0x0AFFFFFF);
			g.text(this.font, fit(r[0], lw - 10, false), cx0 + 6, y + 1, UiDraw.TEXT_DIM, false);
			for (int c = 0; c < ncol && c + 1 < r.length; c++) {
				String v = fit(r[c + 1], colW - 6, false);
				g.text(this.font, v, cx0 + lw + (c + 1) * colW - 6 - this.font.width(v), y + 1, "–".equals(v) ? 0xFF6A7480 : UiDraw.TEXT, false);
			}
			y += 11;
		}
		if (cfg().waveTotal.runs == 0 && cfg().waveSession.runs == 0)
			g.text(this.font, fit("Noch keine Runs – auf der Island kämpfen, die Bossleiste wird gelesen.", cw - 6, false), cx0 + 3, y + 4, UiDraw.TEXT_DIM, false);
	}

	private void initWavesHistory() {
		extraBottom = cy0 + 15 + Math.max(1, cfg().waveHistory.size()) * 12 + 22;
	}

	private void drawWavesHistory(GuiGraphicsExtractor g) {
		var hist = cfg().waveHistory;
		if (hist.isEmpty()) {
			emptyState(g, cy0, "Noch keine Runs gespeichert");
			return;
		}
		long best = Long.MAX_VALUE;
		for (BlazeConfig.WaveRun r : hist) if (r != null && r.totalMs > 0) best = Math.min(best, r.totalMs);
		int xNo = cx0 + 4, xTime = cx0 + 24, xIsl = xTime + 62, xRun = xIsl + 44, xWaves = xRun + 44;
		int y = cy0;
		UiDraw.round2(g, cx0, y, cw, 13, 0x14FFFFFF);
		g.text(this.font, "#", xNo, y + 3, UiDraw.GOLD, false);
		g.text(this.font, "Uhrzeit", xTime, y + 3, UiDraw.GOLD, false);
		g.text(this.font, "Insel", xIsl, y + 3, UiDraw.GOLD, false);
		g.text(this.font, "Run", xRun, y + 3, UiDraw.GOLD, false);
		g.text(this.font, fit("Wellen", cx0 + cw - xWaves - 4, false), xWaves, y + 3, UiDraw.GOLD, false);
		y += 15;
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < hist.size(); i++) {
			BlazeConfig.WaveRun r = hist.get(i);
			if (r == null) continue;
			if (y > viewBot) break;
			if (y + 12 >= viewTop) {
				if (i % 2 == 1) g.fill(cx0, y - 1, cx0 + cw, y + 10, 0x0AFFFFFF);
				g.text(this.font, String.valueOf(i + 1), xNo, y + 1, UiDraw.TEXT_DIM, false);
				g.text(this.font, when(r.at), xTime, y + 1, UiDraw.TEXT, false);
				g.text(this.font, r.island > 0 ? String.valueOf(r.island) : "–", xIsl, y + 1, UiDraw.TEXT_DIM, false);
				g.text(this.font, Fmt.clock(r.totalMs), xRun, y + 1, r.totalMs == best ? UiDraw.GREEN : UiDraw.TEXT, false);
				sb.setLength(0);
				if (r.wavesMs != null) {
					for (int k = 0; k < r.wavesMs.length; k++) {
						if (k > 0) sb.append(" · ");
						sb.append('W').append(k + 1).append(' ').append(Fmt.clock(r.wavesMs[k]));
					}
				}
				g.text(this.font, fit(sb.toString(), cx0 + cw - xWaves - 4, false), xWaves, y + 1, UiDraw.TEXT_DIM, false);
			}
			y += 12;
		}
		g.text(this.font, fit("Neueste oben · grün = schnellster Run der Liste · max. 20 Runs", cw - 6, false), cx0 + 3, y + 5, 0xFF6A7480, false);
	}

	private void initWavesSettings() {
		section("MELDUNGEN");
		rowToggle("Chat-Meldung nach jedem Run (nur für dich)", () -> cfg().waveChat, () -> cfg().waveChat = !cfg().waveChat);
		rowToggle("Ton bei neuer Bestzeit", () -> cfg().waveBestSound, () -> cfg().waveBestSound = !cfg().waveBestSound);
		section("TASTE");
		line("Session pausieren/fortsetzen: [" + keyName(BlazeTrackerClient.wavePauseKey) + "]", UiDraw.TEXT);
		info("Ändern unter Optionen › Steuerung › Lenzo QOL („Wellen-Session pausieren“). Standard: keine Taste.");
		section("DATEN");
		rowConfirm("Session, Gesamt, je Insel und Verlauf", "Alles löschen", "waves:all", () -> {
			WaveTracker.resetAll();
			toast("Wellen-Statistik gelöscht", UiDraw.GREEN);
		});
	}

	// ================================================================== Skill-XP (PvE / Mining / Fishing)

	private int skillStatusY, skillTableY;

	private void initSkill(SkillXp.Skill s) {
		BlazeConfig.SkillData d = SkillXp.data(s);
		section("ANZEIGE");
		rowToggle(s.xpLabel() + " im HUD zeigen", () -> d.hud, () -> d.hud = !d.hud);
		rowToggle("Alle Skills zeigen (nicht nur den des Bereichs)", () -> cfg().skillShowAll, () -> cfg().skillShowAll = !cfg().skillShowAll);
		rowToggle("XP/h über echte Zeit statt Zeit im Bereich", () -> cfg().skillRealTime, () -> cfg().skillRealTime = !cfg().skillRealTime);
		addRenderableWidget(areaToggle(cx0, rowY, cw, "Skill-XP-Anzeige im aktuellen Bereich (" + Areas.current().label + ")", "skillxp"));
		rowY += 19;
		section("ZIEL & SESSION");
		rowField("Ziel-Level (leer = keins)", d.target > 0 ? String.valueOf(d.target) : "", 4, v -> {
			String digits = v.replaceAll("\\D", "");
			try {
				d.target = digits.isEmpty() ? 0 : Math.clamp(Integer.parseInt(digits), 0, 1000);
			} catch (NumberFormatException e) {
				d.target = 0;
			}
			de.blazetracker.SkillHud.INSTANCE.invalidate();
		});
		rowConfirm("Session-XP und XP/h", "Neu starten", "skill:" + s.name(), () -> {
			SkillXp.resetSession(s);
			toast(s.label + "-Session neu gestartet", UiDraw.GREEN);
		});
		section("STAND");
		skillStatusY = rowY;
		rowY += 5 * 11 + 4;
		section("LETZTE MESSPUNKTE");
		skillTableY = rowY;
		rowY += 14 + Math.max(1, Math.min(10, d.points.size())) * 11 + 6;
		info("Level und EXP kommen aus dem Menü „Skills & Level“, das du selbst öffnest – es wird nichts automatisch geöffnet. "
				+ "Dazwischen zählen „+120 EXP“-Meldungen im Chat und die Sidebar-Zeile „Level: n“ live mit (dann mit „≈“).");
	}

	private void drawSkill(GuiGraphicsExtractor g, SkillXp.Skill s) {
		BlazeConfig.SkillData d = SkillXp.data(s);
		SkillXp.Cur c = SkillXp.current(d);
		String ap = c.estimated() ? "≈" : "";
		int x = cx0 + 6, y = skillStatusY, w = cw - 12;
		if (c.level() < 0) {
			g.text(this.font, fit("Noch nie gelesen – öffne im Spiel das Menü „Skills & Level“.", w, false), x, y + 1, UiDraw.GOLD, false);
		} else {
			String pct = c.need() > 0 ? " (" + (int) Math.floor(c.exp() * 100.0 / c.need()) + " %)" : "";
			g.text(this.font, fit("Level " + ap + c.level() + " · " + ap + Fmt.num(c.exp()) + " / " + Fmt.num(c.need()) + " EXP" + pct, w, false),
					x, y + 1, UiDraw.TEXT, false);
			double xph = SkillXp.perHour(d);
			String rate;
			if (xph > 0) {
				long ms = SkillMath.msFor(Math.max(0, c.need() - c.exp()), xph);
				rate = "+" + Fmt.num(Math.round(xph)) + " XP/h" + (ms >= 0 ? " · Level-Up in " + ap + Fmt.hm(ms) : "");
			} else {
				rate = "XP/h: – (noch zu wenig Daten in dieser Session)";
			}
			g.text(this.font, fit(rate, w, false), x, y + 12, xph > 0 ? UiDraw.GREEN : UiDraw.TEXT_DIM, false);
			String target;
			if (d.target > c.level()) {
				boolean[] est = {false};
				long need = SkillMath.toTarget(new SkillMath.Reading(c.level(), c.exp(), c.need()), d.target, d.needs, est);
				String a = est[0] || c.estimated() ? "≈" : "";
				long ms = SkillMath.msFor(need, xph);
				target = "Ziel Level " + d.target + ": noch " + a + Fmt.num(need) + " EXP" + (ms >= 0 ? " · " + a + Fmt.hm(ms) : "");
			} else if (d.target > 0) {
				target = "Ziel Level " + d.target + " erreicht ✔";
			} else {
				target = "Kein Ziel-Level gesetzt";
			}
			g.text(this.font, fit(target, w, false), x, y + 23, d.target > 0 ? UiDraw.GOLD : UiDraw.TEXT_DIM, false);
			long sms = SkillXp.sessionMs(d);
			String ses = "Session: +" + (d.sessionEstimated ? "≈" : "") + Fmt.num(d.sessionXp) + " XP in " + Fmt.hm(sms)
					+ " · insgesamt +" + Fmt.num(d.totalXp) + " XP";
			g.text(this.font, fit(ses, w, false), x, y + 34, UiDraw.TEXT_DIM, false);
			if (SkillXp.stale(d)) {
				g.text(this.font, fit("Letzter Messpunkt " + when(d.at) + " – Menü „Skills & Level“ öffnen zum Aktualisieren", w, false),
						x, y + 45, 0xFFFFAA55, false);
			} else {
				g.text(this.font, fit("Letzter Messpunkt: " + when(d.at), w, false), x, y + 45, 0xFF6A7480, false);
			}
		}
		// Messpunkte (neueste oben)
		int ty = skillTableY;
		int xT = cx0 + 6, xL = cx0 + 60, xE = cx0 + 100, xG = cx0 + cw - 6;
		g.text(this.font, "Uhrzeit", xT, ty + 1, UiDraw.GOLD, false);
		g.text(this.font, "Level", xL, ty + 1, UiDraw.GOLD, false);
		g.text(this.font, "EXP", xE, ty + 1, UiDraw.GOLD, false);
		g.text(this.font, "Gewonnen", xG - this.font.width("Gewonnen"), ty + 1, UiDraw.GOLD, false);
		ty += 14;
		if (d.points.isEmpty()) {
			g.text(this.font, "Noch keine Messpunkte", xT, ty + 1, UiDraw.TEXT_DIM, false);
			return;
		}
		int shown = 0;
		for (int i = d.points.size() - 1; i >= 0 && shown < 10; i--, shown++) {
			BlazeConfig.SkillPoint p = d.points.get(i);
			if (p == null) continue;
			if (shown % 2 == 1) g.fill(cx0, ty - 1, cx0 + cw, ty + 10, 0x0AFFFFFF);
			g.text(this.font, when(p.at), xT, ty + 1, UiDraw.TEXT_DIM, false);
			g.text(this.font, String.valueOf(p.level), xL, ty + 1, UiDraw.TEXT, false);
			g.text(this.font, fit(Fmt.num(p.exp) + " / " + Fmt.num(p.need), xG - 60 - xE, false), xE, ty + 1, UiDraw.TEXT, false);
			String gain = p.gained > 0 ? "+" + (p.estimated ? "≈" : "") + Fmt.num(p.gained) : "–";
			g.text(this.font, gain, xG - this.font.width(gain), ty + 1, p.gained > 0 ? UiDraw.GREEN : 0xFF6A7480, false);
			ty += 11;
		}
	}

	// ================================================================== PvP › Kisten-Filter › Case-Sperre

	private int caseLockY;

	private void initCaseLock() {
		section("CASE-SPERRE");
		rowToggle("Case-Sperre an (nur Warzone)", () -> cfg().caseLock, () -> cfg().caseLock = !cfg().caseLock);
		info("Eine Kiste oder Enderkiste, in der noch eine Case liegt, lässt sich mit Esc/E nicht schließen, bis alle Cases herausgenommen "
				+ "sind. Ein Smiley-Knopf neben der Kiste hebt die Sperre auf (und setzt sie wieder).");
		caseLockY = rowY;
		rowY += 34 * (4 / caseLockCols());
		boolean wz = Areas.current() == Areas.Area.WARZONE;
		line(wz ? "Du bist in der Warzone – die Sperre ist " + (cfg().caseLock ? "aktiv." : "ausgeschaltet.")
				: "Du bist gerade nicht in der Warzone (" + Areas.current().label + ") – hier wirkt sie nicht.", wz ? UiDraw.GREEN : UiDraw.TEXT_DIM);
		rowY += 4;
		info("Es wird nichts automatisch genommen, geklickt oder gesendet – die Sperre hält nur das Fenster offen, bis du selbst fertig bist.");
	}

	private static final String[] CASELOCK_LABELS = {"Gesperrt", "Schließversuch", "Alle raus", "Entsperrt"};

	/** 4 Smiley-Kacheln nebeneinander, bei wenig Platz 2 × 2. */
	private int caseLockCols() {
		int need = 0;
		for (String l : CASELOCK_LABELS) need = Math.max(need, this.font.width(l) + 30);
		return (cw - 3 * 4) / 4 >= need ? 4 : 2;
	}

	private void drawCaseLock(GuiGraphicsExtractor g) {
		String[] labels = CASELOCK_LABELS;
		int n = labels.length, gap = 4, cols = caseLockCols();
		int w = (cw - (cols - 1) * gap) / cols;
		for (int i = 0; i < n; i++) {
			int x = cx0 + (i % cols) * (w + gap), y = caseLockY + (i / cols) * 34;
			UiDraw.round2(g, x, y, w, 30, 0x12FFFFFF);
			UiDraw.round2Outline(g, x, y, w, 30, 0x18FFFFFF);
			g.pose().pushMatrix();
			g.pose().translate(x + 4, y + 7);
			g.pose().scale(0.67f, 0.67f);
			CaseLock.drawFacePreview(g, 0, 0, i);
			g.pose().popMatrix();
			g.text(this.font, fit(labels[i], w - 26, false), x + 24, y + 11, UiDraw.TEXT_DIM, false);
		}
	}

	// ================================================================== Mining › Werkzeug › Tool-Schutz

	private void initToolGuard() {
		section("TOOL-SCHUTZ");
		rowSlider("Nicht mehr abbauen unter", 1, 50, cfg().lockMinDurability, v -> cfg().lockMinDurability = v, " %");
		info("Liegt ein Werkzeug in einem gesperrten Slot (Item-Lock, Taste [" + keyName(BlazeTrackerClient.lockKey) + "]) und fällt seine "
				+ "Haltbarkeit unter diese Schwelle, kannst du damit nicht mehr abbauen oder schlagen – so geht kein teures Werkzeug kaputt. "
				+ "Reparieren oder den Slot entsperren hebt das auf.");
		section("IN DER HAND");
		var p = this.minecraft.player;
		ItemStack st = p == null ? ItemStack.EMPTY : p.getInventory().getSelectedItem();
		if (st.isEmpty() || !st.isDamageableItem()) {
			line("Kein Werkzeug mit Haltbarkeit in der Hand", UiDraw.TEXT_DIM);
			return;
		}
		int max = st.getMaxDamage(), left0 = max - st.getDamageValue();
		line(st.getHoverName().getString() + " · " + Fmt.num(left0) + " / " + Fmt.num(max) + " (" + Fmt.pct(left0 * 100.0 / Math.max(1, max)) + ")", UiDraw.TEXT);
		boolean locked = ItemLock.isLocked(p.getInventory().getSelectedSlot());
		if (!locked) line("Slot nicht gesperrt – der Tool-Schutz greift nur in gesperrten Slots", UiDraw.TEXT_DIM);
		else if (ItemLock.tooLow(st)) line("Gesperrt und unter der Schwelle – Abbauen/Schlagen ist blockiert", 0xFFFF7777);
		else line("Gesperrt – Schutz greift unter " + cfg().lockMinDurability + " %", UiDraw.GREEN);
	}

	/** QoL › Inventar › Item-Lock (ohne Tool-Schutz, der liegt jetzt unter Mining › Werkzeug). */
	private void initLock() {
		section("SLOTS");
		lockWarnY = rowY - 2;
		rowY += 14;
		rowButton("Gesperrte Slots: " + cfg().lockedSlots.size(), "Alle entsperren", de.blazetracker.ItemLock::unlockAll);
		String k = BlazeTrackerClient.lockKey.getTranslatedKeyMessage().getString();
		info("[" + k + "] sperrt den Slot in der Hand bzw. im Inventar den Slot unter der Maus. Gesperrt = rotes X über dem Slot.");
		info("Tool-Schutz (nicht mehr abbauen unter x % Haltbarkeit) findest du unter Mining › Werkzeug › Tool-Schutz.");
		info("Zweites Schloss oben links? Das zeichnet der NoRisk-Client (Mods → Inventory → Slots sperren). "
				+ "Dort die Slot-Sperre ausschalten, dann gibt es nur noch das rote X von Lenzo QOL.");
	}

	// ================================================================== Kisten-Spots › Route

	private static boolean routeEdit;
	private int routeListTop;

	/** Reihenfolge wie im Spiel: eigene Route (falls gesetzt), sonst automatisch geplant. */
	private List<BlazeConfig.Waypoint> routeList() {
		List<BlazeConfig.Waypoint> vis = new ArrayList<>();
		for (BlazeConfig.Waypoint p : Waypoints.current()) if (p.visible) vis.add(p);
		List<int[]> custom = cfg().routeOrder.get(Waypoints.worldKey());
		if (custom != null && custom.size() >= 2) {
			List<BlazeConfig.Waypoint> out = new ArrayList<>();
			for (int[] c : custom) {
				if (c == null || c.length < 3) continue;
				for (BlazeConfig.Waypoint p : vis) {
					if (p.x == c[0] && p.y == c[1] && p.z == c[2] && !out.contains(p)) {
						out.add(p);
						break;
					}
				}
			}
			if (out.size() >= 2) return out;
		}
		return WaypointRoute.autoOrder();
	}

	private void moveRoute(int i, int dir) {
		List<BlazeConfig.Waypoint> l = new ArrayList<>(routeList());
		for (BlazeConfig.Waypoint p : Waypoints.current()) if (p.visible && !l.contains(p)) l.add(p);
		int j = i + dir;
		if (i < 0 || j < 0 || i >= l.size() || j >= l.size()) return;
		Collections.swap(l, i, j);
		List<int[]> order = new ArrayList<>();
		for (BlazeConfig.Waypoint p : l) order.add(new int[]{p.x, p.y, p.z});
		cfg().routeOrder.put(Waypoints.worldKey(), order);
		cfg().save();
		WaypointRoute.restart();
		rebuildWidgets();
	}

	private void initRoute() {
		section("ROUTE");
		int tw = (cw - 4) / 2;
		addRenderableWidget(new FlatToggle(cx0, rowY, tw, 16, "Grüne Pfeile zur Kiste", () -> cfg().waypointRoute,
				b -> { cfg().waypointRoute = !cfg().waypointRoute; cfg().save(); }));
		addRenderableWidget(new FlatToggle(cx0 + tw + 4, rowY, cw - tw - 4, 16, "Ganze Runde zeigen", () -> cfg().waypointRouteAll,
				b -> { cfg().waypointRouteAll = !cfg().waypointRouteAll; cfg().save(); }));
		rowY += 19;
		int[] t = thirds();
		addRenderableWidget(new FlatButton(t[0], rowY, t[3], 16, "Neu starten", b -> {
			WaypointRoute.restart();
			toast("Route startet bei der nächsten Kiste", UiDraw.GREEN);
		}));
		addRenderableWidget(new FlatButton(t[1], rowY, t[3], 16, "Überspringen", b -> WaypointRoute.skip()));
		addRenderableWidget(new FlatButton(t[2], rowY, t[4], 16, () -> Component.literal(routeEdit ? "Fertig" : "Route bearbeiten"),
				b -> { routeEdit = !routeEdit; rebuildWidgets(); }).selected(() -> routeEdit));
		rowY += 19;
		List<BlazeConfig.Waypoint> list = routeList();
		if (WaypointRoute.hasCustom()) {
			rowConfirm("Eigene Reihenfolge aktiv", "Eigene Route löschen", "route:del", () -> {
				cfg().routeOrder.remove(Waypoints.worldKey());
				cfg().save();
				WaypointRoute.restart();
				toast("Route wird wieder automatisch geplant", UiDraw.GREEN);
			});
			int missing = 0;
			for (BlazeConfig.Waypoint p : Waypoints.current()) if (p.visible && !list.contains(p)) missing++;
			if (missing > 0) line(missing + (missing == 1 ? " sichtbarer Waypoint fehlt" : " sichtbare Waypoints fehlen")
					+ " in der eigenen Route – beim Bearbeiten werden sie hinten angehängt", 0xFFFFAA55);
		} else {
			line("Automatisch geplant: kürzeste Runde ab der Kiste mit der kleinsten Nummer", UiDraw.TEXT_DIM);
		}
		rowY += 2;
		routeListTop = rowY;
		int rows = listRows(routeListTop);
		listScroll = Math.clamp(listScroll, 0, Math.max(0, list.size() - rows));
		listMax = Math.max(0, list.size() - rows);
		if (routeEdit && list.size() >= 2) {
			int ry = routeListTop;
			for (int i = listScroll; i < Math.min(list.size(), listScroll + rows); i++) {
				int idx = i;
				FlatButton up = new FlatButton(cx0 + cw - 38, ry + 1, 17, 16, "↑", b -> moveRoute(idx, -1));
				FlatButton down = new FlatButton(cx0 + cw - 19, ry + 1, 17, 16, "↓", b -> moveRoute(idx, 1));
				up.active = idx > 0;
				down.active = idx < list.size() - 1;
				addRenderableWidget(up);
				addRenderableWidget(down);
				ry += 20;
			}
		}
	}

	private void drawRoute(GuiGraphicsExtractor g) {
		List<BlazeConfig.Waypoint> list = routeList();
		if (list.size() < 2) {
			emptyState(g, routeListTop, "Mindestens 2 sichtbare Waypoints für eine Route");
			return;
		}
		int rows = listRows(routeListTop);
		int ry = routeListTop;
		BlazeConfig.Waypoint target = cfg().waypointRoute ? WaypointRoute.target() : null;
		int right = cx0 + cw - (routeEdit ? 42 : 4);
		for (int i = listScroll; i < Math.min(list.size(), listScroll + rows); i++) {
			BlazeConfig.Waypoint p = list.get(i);
			boolean tgt = p == target;
			UiDraw.round2(g, cx0, ry, cw, 18, tgt ? 0x1E4ADE80 : 0x12FFFFFF);
			if (tgt) UiDraw.round2Outline(g, cx0, ry, cw, 18, 0x804ADE80);
			g.text(this.font, "#" + (i + 1), cx0 + 5, ry + 5, UiDraw.accent(), false);
			g.fill(cx0 + 28, ry + 5, cx0 + 34, ry + 11, 0xFF000000 | p.color);
			double d = Waypoints.distance(this.minecraft, p);
			int hs = Waypoints.hiddenSeconds(p);
			String dist = hs > 0 ? "weg " + de.blazetracker.WaypointHide.clock(hs) : (tgt ? "▶ " : "") + (d >= 0 ? Math.round(d) + " m" : "");
			int dw = this.font.width(dist);
			g.text(this.font, dist, right - dw, ry + 5, hs > 0 ? 0xFFFFAA00 : tgt ? UiDraw.GREEN : UiDraw.TEXT_DIM, false);
			String coords = p.x + ", " + p.y + ", " + p.z;
			int nameMax = Math.max(30, right - dw - 8 - (cx0 + 38));
			String name = fit(p.name, nameMax / 2, false);
			g.text(this.font, name, cx0 + 38, ry + 5, UiDraw.TEXT, false);
			int nx = cx0 + 38 + this.font.width(name) + 6;
			g.text(this.font, fit(coords, right - dw - 8 - nx, false), nx, ry + 5, 0xFF6A7480, false);
			ry += 20;
		}
		scrollHint(g, list.size(), rows);
	}

	// ================================================================== Waypoints › Teilen (Export/Import)

	private static WaypointShare.Scope shareScope = WaypointShare.Scope.ALL;
	private final Set<BlazeConfig.Waypoint> unchecked = Collections.newSetFromMap(new IdentityHashMap<>());
	private static boolean shareFiles;

	private List<BlazeConfig.Waypoint> shareSelection() {
		return switch (shareScope) {
			case ALL -> new ArrayList<>(Waypoints.current());
			case CHECKED -> {
				List<BlazeConfig.Waypoint> l = new ArrayList<>();
				for (BlazeConfig.Waypoint p : Waypoints.current()) if (!unchecked.contains(p)) l.add(p);
				yield l;
			}
			case ROUTE -> routeList();
		};
	}

	private WaypointShare.Payload sharePayload() {
		List<BlazeConfig.Waypoint> sel = shareSelection();
		List<int[]> route = new ArrayList<>();
		for (BlazeConfig.Waypoint p : routeList()) if (sel.contains(p)) route.add(new int[]{p.x, p.y, p.z});
		return WaypointShare.build(Waypoints.worldKey(), sel, route.size() >= 2 ? route : null);
	}

	private void importWaypoints(java.util.function.Supplier<WaypointShare.Payload> src) {
		wpPreview = null;
		wpError = null;
		try {
			WaypointShare.Payload p = src.get();
			wpPreview = WaypointShare.preview(p, Waypoints.current(), Waypoints.worldKey());
		} catch (RuntimeException e) {
			wpError = e.getCause() instanceof WaypointShare.ShareException se ? se.getMessage() : "Nicht lesbar: " + e.getMessage();
		}
		shareFiles = false;
		rebuildWidgets();
	}

	private WaypointShare.Payload parseOrThrow(String text) {
		try {
			return WaypointShare.parse(text, WaypointShare.MAX_CODE_CHARS);
		} catch (WaypointShare.ShareException e) {
			throw new RuntimeException(e);
		}
	}

	private WaypointShare.Payload readOrThrow(Path f) {
		try {
			return WaypointShare.readFile(f);
		} catch (WaypointShare.ShareException e) {
			throw new RuntimeException(e);
		}
	}

	private void initShare() {
		var all = Waypoints.current();
		unchecked.retainAll(new HashSet<>(all));
		section("EXPORTIEREN");
		int[] t = thirds();
		WaypointShare.Scope[] scopes = WaypointShare.Scope.values();
		for (int i = 0; i < scopes.length; i++) {
			WaypointShare.Scope s = scopes[i];
			addRenderableWidget(new FlatButton(t[i], rowY, i == 2 ? t[4] : t[3], 16, s.label, b -> {
				shareScope = s;
				listScroll = 0;
				rebuildWidgets();
			}).selected(() -> shareScope == s));
		}
		rowY += 19;
		if (shareScope == WaypointShare.Scope.CHECKED) {
			if (all.isEmpty()) {
				line("Keine Waypoints in dieser Welt", UiDraw.TEXT_DIM);
			} else {
				int perRow = 2, rows = 5, tw = (cw - 4) / 2;
				int totalRows = (all.size() + perRow - 1) / perRow;
				listScroll = Math.clamp(listScroll, 0, Math.max(0, totalRows - rows));
				listMax = Math.max(0, totalRows - rows);
				for (int r = 0; r < Math.min(rows, totalRows); r++) {
					for (int c = 0; c < perRow; c++) {
						int idx = (listScroll + r) * perRow + c;
						if (idx >= all.size()) break;
						BlazeConfig.Waypoint p = all.get(idx);
						addRenderableWidget(new FlatToggle(cx0 + c * (tw + 4), rowY, c == 0 ? tw : cw - tw - 4, 16,
								"#" + (idx + 1) + " " + p.name, () -> !unchecked.contains(p),
								b -> { if (!unchecked.remove(p)) unchecked.add(p); }));
					}
					rowY += 18;
				}
				if (totalRows > rows) line("Zeile " + (listScroll + 1) + "–" + Math.min(totalRows, listScroll + rows) + " von " + totalRows + " · Mausrad", 0xFF6A7480);
				rowY += 2;
			}
		}
		int count = shareSelection().size();
		line(count + (count == 1 ? " Waypoint" : " Waypoints") + " ausgewählt · Welt: " + Waypoints.worldKey(), UiDraw.TEXT_DIM);
		rowY += 2;
		addRenderableWidget(new FlatButton(t[0], rowY, t[3], 16, "Code kopieren", b -> {
			List<BlazeConfig.Waypoint> sel = shareSelection();
			if (sel.isEmpty()) { toast("Keine Waypoints ausgewählt", UiDraw.RED); return; }
			String code = WaypointShare.toCode(sharePayload());
			if (code.length() > WaypointShare.MAX_CODE_CHARS) { toast("Zu viele für einen Code – als Datei speichern", UiDraw.RED); return; }
			this.minecraft.keyboardHandler.setClipboard(code);
			toast("Code kopiert (" + sel.size() + (sel.size() == 1 ? " Waypoint)" : " Waypoints)"), UiDraw.GREEN);
		}).primary());
		addRenderableWidget(new FlatButton(t[1], rowY, t[3], 16, "Als Datei speichern", b -> {
			if (shareSelection().isEmpty()) { toast("Keine Waypoints ausgewählt", UiDraw.RED); return; }
			try {
				Path f = WaypointShare.writeFile(sharePayload(), "waypoints");
				toast("Gespeichert: " + f.getFileName(), UiDraw.GREEN);
			} catch (IOException e) {
				toast("Speichern fehlgeschlagen", UiDraw.RED);
			}
		}));
		addRenderableWidget(new FlatButton(t[2], rowY, t[4], 16, "Ordner öffnen", b -> openDir(WaypointShare.exportDir())));
		rowY += 19;
		info("Der Code beginnt mit „LQWP1:“ und lässt sich z. B. in Discord teilen. Dateien landen in config/lenzoqol/exports.");

		section("ALLE WELTEN – FÜR DEN MOD");
		{
			int total = 0;
			Set<String> worlds = new HashSet<>();
			for (BlazeConfig.Waypoint w : cfg().waypoints) if (w != null && w.world != null) { total++; worlds.add(w.world); }
			int nW = worlds.size(), nT = total;
			rowButton(nT + (nT == 1 ? " Waypoint" : " Waypoints") + " aus " + nW + (nW == 1 ? " Welt" : " Welten"), "Kopieren + speichern", () -> {
				if (nT == 0) { toast("Noch keine Waypoints", UiDraw.RED); return; }
				WaypointShare.Bundle b = WaypointShare.buildAll(cfg());
				this.minecraft.keyboardHandler.setClipboard(WaypointShare.toBundleCode(b));
				try {
					Path f = WaypointShare.writeBundleFile(b);
					toast("Kopiert + gespeichert: " + f.getFileName(), UiDraw.GREEN);
				} catch (IOException e) {
					toast("Code kopiert (Datei ging nicht)", UiDraw.GREEN);
				}
			});
		}
		info("Kopiert alle Waypoints aller Welten samt Routen als Code „LQWB1:“ und speichert sie als Datei. "
				+ "Damit werden sie fest in den Mod eingebaut – wer den Mod bekommt, hat sie gleich mit.");

		section("IMPORTIEREN");
		int hw = (cw - 4) / 2;
		addRenderableWidget(new FlatButton(cx0, rowY, hw, 16, "Aus Zwischenablage",
				b -> importWaypoints(() -> parseOrThrow(this.minecraft.keyboardHandler.getClipboard()))));
		addRenderableWidget(new FlatButton(cx0 + hw + 4, rowY, cw - hw - 4, 16, () -> Component.literal(shareFiles ? "Aus Datei ▴" : "Aus Datei …"),
				b -> { shareFiles = !shareFiles; rebuildWidgets(); }).selected(() -> shareFiles));
		rowY += 19;
		if (shareFiles) {
			List<Path> files = WaypointShare.files();
			if (files.isEmpty()) line("Keine Dateien in config/lenzoqol/exports", UiDraw.TEXT_DIM);
			for (int i = 0; i < Math.min(6, files.size()); i++) {
				Path f = files.get(i);
				String name = f.getFileName().toString();
				addRenderableWidget(new FlatButton(cx0, rowY, cw, 16, fit(name, cw - 12, false), b -> importWaypoints(() -> readOrThrow(f))));
				rowY += 18;
			}
			if (files.size() > 6) line("… nur die 6 neuesten – weitere über „Ordner öffnen“", 0xFF6A7480);
			rowY += 2;
		}
		if (wpError != null) {
			int y0 = rowY;
			rowY += 4;
			line("✕ " + wpError, 0xFFFF7777);
			addRenderableWidget(new FlatButton(cx0 + 6, rowY, 80, 16, "Schließen", b -> { wpError = null; rebuildWidgets(); }));
			rowY += 22;
			card(cx0, y0, cw, rowY - y0 - 2);
		}
		WaypointShare.Preview pv = wpPreview;
		if (pv != null) {
			int y0 = rowY;
			rowY += 4;
			textAt("VORSCHAU", cx0 + 6, rowY + 1, UiDraw.GOLD, cw - 12);
			rowY += 12;
			line("Aus: " + pv.source(), UiDraw.TEXT_DIM);
			line(pv.all.size() + " Waypoints · " + pv.newCount() + " neu · " + pv.dupes.size() + " schon vorhanden"
					+ (pv.invalid > 0 ? " · " + pv.invalid + " ungültig" : "")
					+ (pv.internalDupes > 0 ? " · " + pv.internalDupes + " doppelt im Code" : ""), UiDraw.TEXT);
			if (pv.route != null) line("Mit Route (" + pv.route.size() + " Punkte)", UiDraw.TEXT_DIM);
			if (pv.otherWorld) line("⚠ Aus einer anderen Welt/einem anderen Server – Koordinaten prüfen", 0xFFFFAA55);
			StringBuilder names = new StringBuilder();
			for (int i = 0; i < Math.min(8, pv.all.size()); i++) {
				if (i > 0) names.append(", ");
				names.append(pv.all.get(i).name);
			}
			if (pv.all.size() > 8) names.append(", …");
			if (!names.isEmpty()) line(names.toString(), 0xFF6A7480);
			rowY += 2;
			int bw = (cw - 12 - 8) / 3;
			FlatButton add = new FlatButton(cx0 + 6, rowY, bw, 16, "Hinzufügen (" + pv.newCount() + " neu)", b -> {
				int n = WaypointShare.add(cfg(), pv);
				wpPreview = null;
				toast(n + (n == 1 ? " Waypoint hinzugefügt" : " Waypoints hinzugefügt"), UiDraw.GREEN);
				rebuildWidgets();
			}).primary();
			add.active = pv.newCount() > 0;
			addRenderableWidget(add);
			addRenderableWidget(confirmButton(cx0 + 6 + bw + 4, rowY, bw, "Alle ersetzen", "wp:replace", () -> {
				try {
					Path backup = WaypointShare.replaceAll(cfg(), pv);
					toast(backup != null ? "Ersetzt – Sicherung: " + backup.getFileName() : "Ersetzt", UiDraw.GREEN);
				} catch (IOException e) {
					toast("Sicherung fehlgeschlagen – nichts ersetzt", UiDraw.RED);
				}
				wpPreview = null;
			}));
			addRenderableWidget(new FlatButton(cx0 + 6 + 2 * (bw + 4), rowY, cw - 12 - 2 * (bw + 4), 16, "Abbrechen",
					b -> { wpPreview = null; rebuildWidgets(); }));
			rowY += 22;
			card(cx0, y0, cw, rowY - y0 - 2);
			info("„Hinzufügen“ überspringt Waypoints, die schon da sind (±1 Block). „Alle ersetzen“ löscht die Waypoints dieser Welt – "
					+ "vorher wird automatisch eine Sicherung in exports gespeichert.");
		}
	}

	private void drawShare(GuiGraphicsExtractor g) {
		// alles als Widgets und Textzeilen
	}

	// ================================================================== Optik › Werkzeug-Aussehen

	private static boolean toolMatrixOpen;
	private int toolQuickTop, toolMatrixTop;
	private static final Map<Item, ItemStack> TOOL_ICONS = new HashMap<>();

	private static ItemStack toolIcon(String material, String tool) {
		Item it = ToolLook.item(material, tool);
		if (it == null) return ItemStack.EMPTY;
		return TOOL_ICONS.computeIfAbsent(it, ItemStack::new);
	}

	private void initToolLook() {
		section("SCHNELLREGELN – GANZES MATERIAL");
		toolQuickTop = rowY;
		int bw = Math.min(110, cw / 3);
		for (String src : ToolLook.MATERIALS) {
			addRenderableWidget(new FlatButton(cx0 + cw - bw, rowY + 1, bw, 16, () -> {
				String q = ToolLook.quick(src);
				return Component.literal(ToolLook.materialLabel(q) + "  ›").withStyle(st -> st.withColor(q == null ? 0x9AA4B2 : 0x3FE0FF));
			}, b -> ToolLook.setQuick(src, ToolLook.next(src, ToolLook.quick(src)))));
			rowY += 20;
		}
		rowY += 2;
		rowToggle("Auch Server-Items mit eigenem Modell umfärben", () -> cfg().toolLookServerItems, () -> {
			cfg().toolLookServerItems = !cfg().toolLookServerItems;
			ToolLook.invalidate();
		});
		addRenderableWidget(new FlatButton(cx0, rowY, cw, 16, () -> Component.literal(toolMatrixOpen ? "Feineinstellung je Werkzeug ▴" : "Feineinstellung je Werkzeug ▾"),
				b -> { toolMatrixOpen = !toolMatrixOpen; rebuildWidgets(); }).selected(() -> toolMatrixOpen));
		rowY += 20;
		toolMatrixTop = rowY;
		if (toolMatrixOpen) rowY += 14 + ToolLook.MATERIALS.length * 22 + 14;
		info("Rein optisch und nur bei dir: Ein Holzschwert sieht z. B. aus wie ein Netherite-Schwert, bleibt aber ein Holzschwert "
				+ "(Schaden, Haltbarkeit und Tooltip bleiben). Items anderer Spieler bleiben unverändert.");
	}

	private void drawToolLook(GuiGraphicsExtractor g, int mx, int my) {
		boolean prev = TextureOverrides.bypass;
		TextureOverrides.bypass = true;   // im Menü immer das echte Original-Icon zeigen
		try {
			int y = toolQuickTop;
			int bw = Math.min(110, cw / 3);
			for (int i = 0; i < ToolLook.MATERIALS.length; i++) {
				String src = ToolLook.MATERIALS[i];
				String q = ToolLook.quick(src);
				if (y + 18 >= viewTop && y <= viewBot) {
					UiDraw.round2(g, cx0, y, cw, 18, q != null ? UiDraw.alpha(UiDraw.accent(), 0x14) : 0x0CFFFFFF);
					g.item(toolIcon(src, "pickaxe"), cx0 + 2, y + 1);
					g.text(this.font, ToolLook.MATERIAL_LABELS[i], cx0 + 22, y + 5, UiDraw.TEXT, false);
					int ax = cx0 + cw - bw - 40;
					g.text(this.font, "→", ax, y + 5, q != null ? UiDraw.accent() : 0xFF4A5462, false);
					ItemStack to = q != null ? toolIcon(q, "pickaxe") : toolIcon(src, "pickaxe");
					g.item(to, ax + 12, y + 1);
					if (q == null) g.fill(ax + 12, y + 1, ax + 28, y + 17, 0x88141A21);
				}
				y += 20;
			}
			if (!toolMatrixOpen) return;
			// Matrix: Zeilen = Material, Spalten = Werkzeug
			int labelW = 56, cell = 22;
			int y0 = toolMatrixTop;
			int cols = ToolLook.TOOLS.length;
			int gx = cx0 + labelW;
			int mw = Math.min(cell, (cw - labelW) / cols);
			for (int c = 0; c < cols; c++) {
				String lbl = ToolLook.TOOL_LABELS[c];
				g.pose().pushMatrix();
				g.pose().translate(gx + c * mw + mw / 2f, y0 + 2);
				g.pose().scale(0.6f, 0.6f);
				g.centeredText(this.font, fit(lbl, Math.round(mw / 0.6f), false), 0, 0, UiDraw.TEXT_DIM);
				g.pose().popMatrix();
			}
			int ry = y0 + 12;
			List<Component> tip = null;
			for (int r = 0; r < ToolLook.MATERIALS.length; r++) {
				String src = ToolLook.MATERIALS[r];
				g.text(this.font, fit(ToolLook.MATERIAL_LABELS[r], labelW - 6, false), cx0 + 2, ry + 6, UiDraw.TEXT_DIM, false);
				for (int c = 0; c < cols; c++) {
					String tool = ToolLook.TOOLS[c];
					int x = gx + c * mw, yy = ry;
					if (ToolLook.item(src, tool) == null) {
						UiDraw.round2(g, x, yy, mw - 2, 20, 0x08FFFFFF);
						continue;
					}
					String eff = ToolLook.effective(src, tool);
					boolean own = ToolLook.cell(src, tool) != null;
					boolean hov = mx >= x && mx < x + mw - 2 && my >= yy && my < yy + 20;
					UiDraw.round2(g, x, yy, mw - 2, 20, hov ? 0x30FFFFFF : eff != null ? UiDraw.alpha(UiDraw.accent(), 0x1C) : 0x10FFFFFF);
					if (own) UiDraw.round2Outline(g, x, yy, mw - 2, 20, UiDraw.accent());
					ItemStack icon = toolIcon(eff != null ? eff : src, tool);
					if (icon.isEmpty()) icon = toolIcon(src, tool);
					g.item(icon, x + (mw - 2 - 16) / 2, yy + 2);
					String s = src, tl = tool;
					hit(x, yy, mw - 2, 20, () -> ToolLook.cycleCell(s, tl), () -> ToolLook.setCell(s, tl, null));
					if (hov) {
						tip = new ArrayList<>();
						tip.add(Component.literal(ToolLook.MATERIAL_LABELS[r] + " " + ToolLook.TOOL_LABELS[c] + " → " + ToolLook.materialLabel(eff)));
						tip.add(Component.literal(own ? "Eigene Einstellung" : "Wie Schnellregel").withStyle(st -> st.withColor(0x9AA4B2)));
						tip.add(Component.literal("Linksklick: weiterschalten · Rechtsklick: wie Schnellregel").withStyle(st -> st.withColor(0x3FE0FF)));
					}
				}
				ry += cell;
			}
			g.text(this.font, fit("Umrandet = eigene Einstellung für dieses Werkzeug", cw - 4, false), cx0 + 2, ry + 3, 0xFF6A7480, false);
			if (tip != null) g.setComponentTooltipForNextFrame(this.font, tip, mx, my);
		} finally {
			TextureOverrides.bypass = prev;
		}
	}

	// ================================================================== HUD-Tab und Aussehen je Anzeige

	private void initHudList() {
		section("POSITIONEN");
		int hw = (cw - 4) / 2;
		addRenderableWidget(new FlatButton(cx0, rowY, hw, 16, "Position bearbeiten (" + keyName(BlazeTrackerClient.editKey) + ")",
				b -> this.minecraft.gui.setScreen(new HudEditScreen(this))).primary());
		addRenderableWidget(new FlatButton(cx0 + hw + 4, rowY, cw - hw - 4, 16, "Ausgeblendete wieder einblenden", b -> restoreHidden()));
		rowY += 19;
		rowToggle("HUD im Chat/Esc-Menü bearbeiten (ziehen, Mausrad)", () -> cfg().hudEditInScreens, () -> cfg().hudEditInScreens = !cfg().hudEditInScreens);
		section("ANZEIGEN – BEREICH „" + Areas.current().label.toUpperCase(Locale.ROOT) + "“");
		int bw = 76;
		for (HudBox box : BlazeTrackerClient.ALL_BOXES) {
			addRenderableWidget(new FlatToggle(cx0, rowY, cw - bw - 4, 16, box.name(), box::enabled,
					b -> Areas.toggle(Areas.current(), box.key())));
			addRenderableWidget(new FlatButton(cx0 + cw - bw, rowY, bw, 16, "Aussehen …", b -> openStyle(box)));
			rowY += 19;
		}
		info("Im Chat oder Esc-Menü kannst du Anzeigen direkt verschieben (ziehen), mit dem Mausrad skalieren und mit Rechtsklick "
				+ "hier die Einstellungen öffnen. Ein- und Ausblenden gilt für den aktuellen Bereich – andere Bereiche unter QoL › Bereiche.");
	}

	private void drawHudList(GuiGraphicsExtractor g) {
		// alles als Widgets
	}

	/** Im aktuellen Bereich ausgeblendete Anzeigen wieder einblenden (nur solche, die dort standardmäßig sichtbar wären). */
	private void restoreHidden() {
		Areas.Area area = Areas.current();
		int n = 0;
		for (HudBox b : BlazeTrackerClient.ALL_BOXES) {
			String k = b.key();
			if (!Areas.visible(area, k) && Areas.defaultVisible(area, k)) {
				Areas.set(area, k, true);
				n++;
			}
		}
		toast(n == 0 ? "Keine Anzeige ausgeblendet" : n + (n == 1 ? " Anzeige wieder eingeblendet" : " Anzeigen wieder eingeblendet"), UiDraw.GREEN);
	}

	private void initStyleBoxes() {
		section("AUSSEHEN JE ANZEIGE");
		var boxes = BlazeTrackerClient.ALL_BOXES;
		int perRow = cw >= 300 ? 2 : 1;
		int bw = (cw - (perRow - 1) * 4) / perRow;
		for (int i = 0; i < boxes.size(); i++) {
			HudBox box = boxes.get(i);
			int c = i % perRow;
			addRenderableWidget(new FlatButton(cx0 + c * (bw + 4), rowY, c == perRow - 1 ? cw - c * (bw + 4) : bw, 16,
					() -> Component.literal(box.name() + (box.hudPos().style != null ? "  ●" : "")), b -> openStyle(box)));
			if (c == perRow - 1 || i == boxes.size() - 1) rowY += 19;
		}
		info("● = eigenes Aussehen. Ohne eigenes Aussehen nutzt eine Anzeige „Allgemein“. Größe und Vorschau findest du in der Anzeige.");
	}

	private void drawStyleBoxes(GuiGraphicsExtractor g) {
		// alles als Widgets
	}

	// ================================================================== PROFILE

	private static final EnumSet<Profiles.Section> PROF_SECS = EnumSet.allOf(Profiles.Section.class);
	private static final EnumSet<Profiles.Section> IMPORT_SECS = EnumSet.allOf(Profiles.Section.class);
	private static String profName = "";
	private static boolean profFiles;
	private int profEmptyY = -1;

	private void secToggles(EnumSet<Profiles.Section> set, Set<Profiles.Section> only) {
		int tw = (cw - 4) / 2, i = 0;
		for (Profiles.Section s : Profiles.Section.values()) {
			if (only != null && !only.contains(s)) continue;
			int c = i % 2;
			addRenderableWidget(new FlatToggle(cx0 + c * (tw + 4), rowY, c == 0 ? tw : cw - tw - 4, 16, s.label, () -> set.contains(s),
					b -> { if (!set.remove(s)) set.add(s); }));
			if (c == 1) rowY += 19;
			i++;
		}
		if (i % 2 == 1) rowY += 19;
	}

	private void initProfExport() {
		section("WAS SOLL INS PROFIL?");
		secToggles(PROF_SECS, null);
		info("Nie dabei: Statistiken, Sessions, Case-Zähler, Team-/Gegnerlisten und Waypoints (die teilst du unter WAYPOINTS › Teilen).");
		section("PROFIL");
		rowLabels.add(new Object[]{"Name (optional)", cx0 + 6, rowY + 4, cw - 150 - 12});
		EditBox nb = field(cx0 + cw - 150, rowY, 150, profName, 32);
		nb.setResponder(v -> profName = v);
		rowY += 19;
		int[] t = thirds();
		addRenderableWidget(new FlatButton(t[0], rowY, t[3], 16, "Code kopieren", b -> {
			if (PROF_SECS.isEmpty()) { toast("Mindestens einen Bereich wählen", UiDraw.RED); return; }
			String code = Profiles.toCode(Profiles.capture(cfg(), PROF_SECS, profName));
			this.minecraft.keyboardHandler.setClipboard(code);
			toast("Profil-Code kopiert", UiDraw.GREEN);
		}).primary());
		addRenderableWidget(new FlatButton(t[1], rowY, t[3], 16, "Als Datei speichern", b -> {
			if (PROF_SECS.isEmpty()) { toast("Mindestens einen Bereich wählen", UiDraw.RED); return; }
			try {
				Path f = Profiles.saveNamed(cfg(), profName.isBlank() ? "Profil " + LocalDate.now() : profName, PROF_SECS);
				toast("Gespeichert: " + f.getFileName(), UiDraw.GREEN);
			} catch (IOException e) {
				toast("Speichern fehlgeschlagen", UiDraw.RED);
			}
		}));
		addRenderableWidget(new FlatButton(t[2], rowY, t[4], 16, "Ordner öffnen", b -> openDir(Profiles.profileDir())));
		rowY += 19;
		info("Der Code beginnt mit „LQCFG1:“. Dateien landen in config/lenzoqol/profiles und erscheinen unter „Eigene Profile“.");
	}

	private void loadProfile(java.util.function.Supplier<JsonObject> src) {
		profPreview = null;
		profError = null;
		try {
			profPreview = src.get();
			IMPORT_SECS.clear();
			IMPORT_SECS.addAll(Profiles.sections(profPreview));
			if (IMPORT_SECS.isEmpty()) {
				profPreview = null;
				profError = "Das Profil enthält keine bekannten Bereiche";
			}
		} catch (RuntimeException e) {
			profError = e.getCause() instanceof WaypointShare.ShareException se ? se.getMessage() : "Nicht lesbar: " + e.getMessage();
		}
		profFiles = false;
		rebuildWidgets();
	}

	private JsonObject parseProfile(String text) {
		try {
			return Profiles.parse(text, WaypointShare.MAX_CODE_CHARS);
		} catch (WaypointShare.ShareException e) {
			throw new RuntimeException(e);
		}
	}

	private JsonObject readProfile(Path f) {
		try {
			return Profiles.read(f);
		} catch (WaypointShare.ShareException e) {
			throw new RuntimeException(e);
		}
	}

	/** Vorschau eines Profils mit Übernehmen/Abbrechen (Import und eigene Profile). */
	private void profPreviewBlock() {
		if (profError != null) {
			int y0 = rowY;
			rowY += 4;
			line("✕ " + profError, 0xFFFF7777);
			addRenderableWidget(new FlatButton(cx0 + 6, rowY, 80, 16, "Schließen", b -> { profError = null; rebuildWidgets(); }));
			rowY += 22;
			card(cx0, y0, cw, rowY - y0 - 2);
		}
		JsonObject pv = profPreview;
		if (pv == null) return;
		int y0 = rowY;
		rowY += 4;
		textAt("VORSCHAU", cx0 + 6, rowY + 1, UiDraw.GOLD, cw - 12);
		rowY += 12;
		String name = Profiles.name(pv);
		EnumSet<Profiles.Section> has = Profiles.sections(pv);
		line((name.isBlank() ? "Profil ohne Namen" : "„" + name + "“") + " · enthält: " + Profiles.describe(has), UiDraw.TEXT);
		secToggles(IMPORT_SECS, has);
		EnumSet<Profiles.Section> which = EnumSet.noneOf(Profiles.Section.class);
		which.addAll(IMPORT_SECS);
		which.retainAll(has);
		line(which.isEmpty() ? "Nichts ausgewählt" : "Diese Bereiche werden überschrieben: " + Profiles.describe(which),
				which.isEmpty() ? UiDraw.TEXT_DIM : 0xFFFFAA55);
		rowY += 2;
		int bw = (cw - 12 - 4) / 2;
		FlatButton apply = new FlatButton(cx0 + 6, rowY, bw, 16, "Übernehmen", b -> {
			EnumSet<Profiles.Section> w = EnumSet.noneOf(Profiles.Section.class);
			w.addAll(IMPORT_SECS);
			w.retainAll(Profiles.sections(pv));
			if (w.isEmpty()) return;
			Path backup = BlazeConfig.backupNow("vor-profil");
			int n = Profiles.apply(cfg(), pv, w);
			cfg().save();
			profPreview = null;
			toast(n + " Werte übernommen" + (backup != null ? " · Sicherung angelegt" : ""), UiDraw.GREEN);
			rebuildWidgets();
		}).primary();
		apply.active = !which.isEmpty();
		addRenderableWidget(apply);
		addRenderableWidget(new FlatButton(cx0 + 6 + bw + 4, rowY, cw - 12 - bw - 4, 16, "Abbrechen", b -> { profPreview = null; rebuildWidgets(); }));
		rowY += 22;
		card(cx0, y0, cw, rowY - y0 - 2);
		info("Vor dem Übernehmen wird automatisch eine Sicherung angelegt (PROFILE › Backups).");
	}

	private void initProfImport() {
		section("PROFIL IMPORTIEREN");
		int hw = (cw - 4) / 2;
		addRenderableWidget(new FlatButton(cx0, rowY, hw, 16, "Aus Zwischenablage",
				b -> loadProfile(() -> parseProfile(this.minecraft.keyboardHandler.getClipboard()))));
		addRenderableWidget(new FlatButton(cx0 + hw + 4, rowY, cw - hw - 4, 16, () -> Component.literal(profFiles ? "Aus Datei ▴" : "Aus Datei …"),
				b -> { profFiles = !profFiles; rebuildWidgets(); }).selected(() -> profFiles));
		rowY += 19;
		if (profFiles) {
			List<Path> files = Profiles.named();
			if (files.isEmpty()) line("Keine Profile in config/lenzoqol/profiles", UiDraw.TEXT_DIM);
			for (int i = 0; i < Math.min(8, files.size()); i++) {
				Path f = files.get(i);
				addRenderableWidget(new FlatButton(cx0, rowY, cw, 16, fit(Profiles.displayName(f), cw - 12, false), b -> loadProfile(() -> readProfile(f))));
				rowY += 18;
			}
			if (files.size() > 8) line("… weitere unter „Eigene Profile“", 0xFF6A7480);
			rowY += 2;
		}
		profPreviewBlock();
		if (profPreview == null && profError == null)
			info("Füge einen Profil-Code („LQCFG1:…“) aus der Zwischenablage ein oder wähle eine Datei. Du siehst vorher genau, "
					+ "welche Bereiche überschrieben werden, und kannst einzelne abwählen.");
	}

	private static String ownName = "";

	private void initProfOwn() {
		profEmptyY = -1;
		section("AKTUELLE EINSTELLUNGEN SPEICHERN");
		int bw = 80;
		EditBox nb = field(cx0, rowY, cw - bw - 4, ownName, 32);
		nb.setHint(Component.literal("Name, z. B. „Mine“ oder „PvP“").withStyle(st -> st.withColor(0x6A7480)));
		nb.setResponder(v -> ownName = v);
		addRenderableWidget(new FlatButton(cx0 + cw - bw, rowY, bw, 16, "Speichern", b -> {
			String n = ownName.isBlank() ? "Profil " + LocalDate.now() : ownName;
			try {
				Profiles.saveNamed(cfg(), n, EnumSet.allOf(Profiles.Section.class));
				ownName = "";
				toast("Profil „" + n + "“ gespeichert", UiDraw.GREEN);
			} catch (IOException e) {
				toast("Speichern fehlgeschlagen", UiDraw.RED);
			}
			rebuildWidgets();
		}).primary());
		rowY += 21;
		profPreviewBlock();
		section("EIGENE PROFILE");
		List<Path> files = Profiles.named();
		if (files.isEmpty()) {
			profEmptyY = rowY;
			rowY += 40;
		}
		int lw = 52, ow = 84, xw = 18;
		for (Path f : files) {
			String name = Profiles.displayName(f);
			int y = rowY;
			card(cx0, y, cw, 18);
			textAt(name, cx0 + 6, y + 5, UiDraw.TEXT, cw - lw - ow - xw - 20);
			addRenderableWidget(new FlatButton(cx0 + cw - lw - ow - xw - 8, y + 1, lw, 16, "Laden", b -> loadProfile(() -> readProfile(f))));
			addRenderableWidget(confirmButton(cx0 + cw - ow - xw - 5, y + 1, ow, "Überschreiben", "prof:save:" + name, () -> {
				try {
					Profiles.saveNamed(cfg(), name, EnumSet.allOf(Profiles.Section.class));
					toast("„" + name + "“ überschrieben", UiDraw.GREEN);
				} catch (IOException e) {
					toast("Speichern fehlgeschlagen", UiDraw.RED);
				}
			}));
			addRenderableWidget(confirmButton(cx0 + cw - xw - 2, y + 1, xw, "✕", "prof:del:" + name, () -> {
				try {
					Files.deleteIfExists(f);
					toast("„" + name + "“ gelöscht", UiDraw.GREEN);
				} catch (IOException e) {
					toast("Löschen fehlgeschlagen", UiDraw.RED);
				}
			}));
			rowY += 20;
		}
		rowY += 2;
		addRenderableWidget(new FlatButton(cx0, rowY, 120, 16, "Ordner öffnen", b -> openDir(Profiles.profileDir())));
		rowY += 19;
		info("Ein eigenes Profil speichert HUD-Layout, Aussehen, Module AN/AUS, Item-Highlight und Block-Liste – zum schnellen Umschalten, "
				+ "z. B. zwischen Mine und PvP. „Laden“ zeigt vorher eine Vorschau.");
	}

	private void drawProfPreview(GuiGraphicsExtractor g) {
		if (page == Tab.PROF_OWN && profEmptyY >= 0) emptyState(g, profEmptyY, "Noch keine eigenen Profile");
	}

	private final List<Object[]> backupRows = new ArrayList<>();   // {Path, Datum, Grund}

	private void initProfBackups() {
		backupRows.clear();
		section("SICHERUNGEN");
		int hw = (cw - 4) / 2;
		addRenderableWidget(new FlatButton(cx0, rowY, hw, 16, "Jetzt sichern", b -> {
			Path p = BlazeConfig.backupNow("manuell");
			toast(p != null ? "Gesichert: " + p.getFileName() : "Sichern fehlgeschlagen", p != null ? UiDraw.GREEN : UiDraw.RED);
			rebuildWidgets();
		}).primary());
		addRenderableWidget(new FlatButton(cx0 + hw + 4, rowY, cw - hw - 4, 16, "Ordner öffnen", b -> openDir(BlazeConfig.backupDir())));
		rowY += 21;
		List<Path> list = BlazeConfig.backups();
		int top0 = rowY;
		int rows = listRows(top0);
		listScroll = Math.clamp(listScroll, 0, Math.max(0, list.size() - rows));
		listMax = Math.max(0, list.size() - rows);
		int ry = top0;
		int bw = 104;
		for (int i = listScroll; i < Math.min(list.size(), listScroll + rows); i++) {
			Path f = list.get(i);
			String n = f.getFileName().toString().replaceFirst("^blazetracker-", "").replaceFirst("\\.json$", "");
			n = n.replaceFirst("^\\d{4}-\\d{2}-\\d{2}_\\d{2}-\\d{2}-\\d{2}-?", "");
			String date;
			try {
				date = LocalDateTime.ofInstant(Files.getLastModifiedTime(f).toInstant(), ZoneId.systemDefault()).format(DT_FULL);
			} catch (IOException e) {
				date = "?";
			}
			card(cx0, ry, cw, 18);
			textAt(date, cx0 + 6, ry + 5, UiDraw.TEXT, 100);
			textAt(n.isEmpty() ? "Sicherung" : n, cx0 + 6 + 96, ry + 5, UiDraw.TEXT_DIM, cw - 96 - bw - 16);
			String key = "restore:" + f.getFileName();
			addRenderableWidget(confirmButton(cx0 + cw - bw - 1, ry + 1, bw, "Wiederherstellen", key, () -> {
				boolean ok = BlazeConfig.restore(f);
				toast(ok ? "Wiederhergestellt (alter Stand vorher gesichert)" : "Sicherung nicht lesbar – nichts geändert", ok ? UiDraw.GREEN : UiDraw.RED);
			}));
			backupRows.add(new Object[]{f, date, n});
			ry += 20;
		}
		if (list.isEmpty()) {
			profEmptyY = top0;
		} else {
			profEmptyY = -1;
		}
		rowY = ry;
		backupTotal = list.size();
		backupRowsVisible = rows;
	}

	private int backupTotal, backupRowsVisible;

	private void drawProfBackups(GuiGraphicsExtractor g) {
		if (backupTotal == 0) {
			emptyState(g, profEmptyY, "Noch keine Sicherungen");
			return;
		}
		scrollHint(g, backupTotal, backupRowsVisible);
		String s = "Automatisch: beim Update, vor Profil-Import und vor dem Wiederherstellen";
		g.text(this.font, fit(s, cw - 4, false), cx0 + 2, bot() - 31, 0xFF6A7480, false);
	}

	// ================================================================== WIKI › Enchants

	private static String enchantCatId = "ALL";
	/** Aufgeklappte Enchants (bleibt, solange das Menü offen ist). */
	private final Set<String> openEnchants = new HashSet<>();
	private final Map<String, Long> enchantToggledAt = new HashMap<>();
	private final Map<String, List<FormattedCharSequence>> splitCache = new HashMap<>();
	private Map<WikiData.Enchant, Integer> heldLevels = Map.of();
	private static final ItemStack BOOK = new ItemStack(Items.ENCHANTED_BOOK);

	private record ERow(WikiData.EnchantCategory cat, WikiData.Enchant e, int count, int y, int h) {}

	private final List<ERow> eRows = new ArrayList<>();
	private int enchantEmptyY = -1;

	private static String ekey(WikiData.Enchant e) {
		return (e.category == null ? "" : e.category.id) + ":" + e.id + ":" + e.name;
	}

	private boolean enchantMatches(WikiData.Enchant e, WikiData.EnchantCategory c, String q) {
		if (q.isEmpty()) return true;
		return norm(e.name).contains(q) || (e.desc != null && norm(e.desc).contains(q)) || norm(c.name).contains(q)
				|| (e.rarity != null && norm(e.rarity).contains(q)) || (e.max != null && norm(e.max).contains(q));
	}

	/** Stufen der Enchants auf dem Item in der Hand (Lore + Name). */
	private Map<WikiData.Enchant, Integer> held() {
		var p = this.minecraft.player;
		if (p == null) return Map.of();
		ItemStack st = p.getMainHandItem();
		if (st.isEmpty()) return Map.of();
		List<Component> lines = new ArrayList<>();
		lines.add(st.getHoverName());
		var lore = st.get(DataComponents.LORE);
		if (lore != null) lines.addAll(lore.lines());
		return EnchantTooltip.levels(lines);
	}

	private void initEnchants() {
		eRows.clear();
		enchantEmptyY = -1;
		var cats = WikiData.enchants();
		if (cats.isEmpty()) {
			enchantEmptyY = rowY;
			extraBottom = rowY + 40;
			return;
		}
		boolean known = enchantCatId.equals("ALL");
		for (var c : cats) known |= c.id.equals(enchantCatId);
		if (!known) enchantCatId = "ALL";
		// Kategorie-Chips (brechen um)
		int total = 0;
		for (var c : cats) total += c.enchants.size();
		List<String[]> chips = new ArrayList<>();
		chips.add(new String[]{"ALL", "Alle (" + total + ")", "FFFFFF"});
		for (var c : cats) chips.add(new String[]{c.id, c.name + " (" + c.enchants.size() + ")", Integer.toHexString(c.color & 0xFFFFFF)});
		int x = cx0, y = rowY;
		for (String[] ch : chips) {
			String id = ch[0];
			int col = Integer.parseInt(ch[2], 16);
			int w = Math.min(cw, this.font.width(ch[1]) + 12);
			if (x + w > cx0 + cw && x > cx0) {
				x = cx0;
				y += 17;
			}
			addRenderableWidget(new FlatButton(x, y, w, 15, () -> Component.literal(ch[1]).withStyle(st -> st.withColor(col)),
					b -> { enchantCatId = id; pageScroll = 0; rebuildWidgets(); }).selected(() -> enchantCatId.equals(id)));
			x += w + 3;
		}
		rowY = y + 19;
		rowToggle("Chance im Item-Tooltip", () -> cfg().enchantChanceTooltip, () -> cfg().enchantChanceTooltip = !cfg().enchantChanceTooltip);
		heldLevels = held();
		if (!heldLevels.isEmpty()) {
			line("Item in der Hand: " + heldLevels.size() + (heldLevels.size() == 1 ? " Enchant" : " Enchants") + " erkannt – deine Stufe ist cyan umrandet",
					UiDraw.CYAN);
			rowY += 2;
		}
		String q = norm(query);
		int ry = rowY + 2;
		for (var c : cats) {
			if (!enchantCatId.equals("ALL") && !c.id.equals(enchantCatId)) continue;
			List<WikiData.Enchant> list = new ArrayList<>();
			for (var e : c.enchants) if (enchantMatches(e, c, q)) list.add(e);
			if (list.isEmpty()) continue;
			eRows.add(new ERow(c, null, list.size(), ry, 14));
			ry += 16;
			for (var e : list) {
				boolean open = openEnchants.contains(ekey(e));
				int h = 22 + (open ? enchantBody(null, e, cx0 + 8, 0, cw - 16, heldLevels.getOrDefault(e, 0)) + 6 : 0);
				eRows.add(new ERow(c, e, 0, ry, h));
				ry += h + 2;
			}
		}
		if (eRows.isEmpty()) {
			enchantEmptyY = ry;
			ry += 40;
		}
		extraBottom = ry + 4;
	}

	private void toggleEnchant(WikiData.Enchant e) {
		String k = ekey(e);
		if (!openEnchants.remove(k)) openEnchants.add(k);
		enchantToggledAt.put(k, System.currentTimeMillis());
		rebuildWidgets();
	}

	private List<FormattedCharSequence> split(String text, int w) {
		String k = w + "|" + text;
		List<FormattedCharSequence> l = splitCache.get(k);
		if (l == null) {
			l = this.font.split(Component.literal(text), Math.max(20, w));
			if (splitCache.size() > 400) splitCache.clear();
			splitCache.put(k, l);
		}
		return l;
	}

	private void drawEnchants(GuiGraphicsExtractor g, int mx, int my) {
		if (WikiData.enchants().isEmpty()) {
			emptyState(g, enchantEmptyY, "Keine Wiki-Daten – oben „Wiki-Daten aktualisieren“");
			return;
		}
		if (enchantEmptyY >= 0 && eRows.isEmpty()) {
			emptyState(g, enchantEmptyY, query.isBlank() ? "Keine Enchants" : "Kein Enchant gefunden – andere Suche probieren");
			return;
		}
		long now = System.currentTimeMillis();
		for (ERow r : eRows) {
			if (r.y() + r.h() < viewTop - 2 || r.y() > viewBot + 2) continue;
			if (r.e() == null) {
				var c = r.cat();
				Component t = Component.literal(c.name.toUpperCase(Locale.ROOT)).withStyle(st -> st.withBold(true).withColor(c.color));
				g.text(this.font, t, cx0 + 2, r.y() + 3, 0xFFFFFFFF, false);
				int tx = cx0 + 2 + this.font.width(t) + 6;
				String n = r.count() + (r.count() == 1 ? " Enchant" : " Enchants");
				g.text(this.font, n, tx, r.y() + 3, UiDraw.TEXT_DIM, false);
				int lx = tx + this.font.width(n) + 6;
				if (lx < cx0 + cw) g.fill(lx, r.y() + 7, cx0 + cw, r.y() + 8, 0x26FFFFFF);
				continue;
			}
			WikiData.Enchant e = r.e();
			String k = ekey(e);
			boolean open = openEnchants.contains(k);
			int held = heldLevels.getOrDefault(e, 0);
			int x = cx0, y = r.y(), w = cw;
			boolean hov = mx >= x && mx < x + w && my >= y && my < y + 22;
			UiDraw.round2(g, x, y, w, r.h(), hov ? 0x22FFFFFF : 0x12FFFFFF);
			UiDraw.round2Outline(g, x, y, w, r.h(), held > 0 ? UiDraw.alpha(UiDraw.CYAN, 0x90)
					: open ? UiDraw.alpha(UiDraw.accent(), 0x50) : hov ? UiDraw.alpha(UiDraw.accent(), 0x40) : 0x14FFFFFF);
			g.fill(x + 1, y + 3, x + 3, y + 19, 0xFF000000 | e.rarityColor);
			g.item(BOOK, x + 5, y + 3);
			// Pfeil rechts (dreht sich beim Auf-/Zuklappen)
			float t = perf() ? 1f : Math.clamp((now - enchantToggledAt.getOrDefault(k, 0L)) / 150f, 0f, 1f);
			float ang = (float) Math.PI * (open ? t : 1f - t);
			int ax = x + w - 10, ay = y + 11;
			g.pose().pushMatrix();
			g.pose().translate(ax, ay);
			g.pose().rotate(ang);
			int ac = hov ? UiDraw.accent() : UiDraw.TEXT_DIM;
			g.fill(-3, -2, 4, -1, ac);
			g.fill(-2, -1, 3, 0, ac);
			g.fill(-1, 0, 2, 1, ac);
			g.fill(0, 1, 1, 2, ac);
			g.pose().popMatrix();
			// Seltenheit als Abzeichen
			String rl = e.rarity == null ? "" : e.rarity;
			int bw = rl.isEmpty() ? 0 : this.font.width(rl) + 6;
			int bx = ax - 9 - bw;
			if (bw > 0) {
				UiDraw.round2(g, bx, y + 5, bw, 11, UiDraw.alpha(0xFF000000 | e.rarityColor, 0x30));
				UiDraw.round2Outline(g, bx, y + 5, bw, 11, UiDraw.alpha(0xFF000000 | e.rarityColor, 0x90));
				g.text(this.font, rl, bx + 3, y + 7, 0xFF000000 | e.rarityColor, false);
			}
			int tx = x + 25, room = bx - 6 - tx;
			String nm = fit(e.name, room - (held > 0 ? this.font.width(" " + EnchantWiki.roman(held)) + 2 : 0), true);
			g.text(this.font, Component.literal(nm).withStyle(st -> st.withBold(true)), tx, y + 3, UiDraw.GOLD, false);
			if (held > 0)
				g.text(this.font, EnchantWiki.roman(held), tx + width(nm, true) + 4, y + 3, UiDraw.CYAN, false);
			// zugeklappt: erste Zeile der Beschreibung; aufgeklappt steht sie vollständig darunter → hier nur die Gruppe
			String sub = open ? (e.category == null ? "" : e.category.name) : e.firstLine();
			g.text(this.font, fit(sub, room, false), tx, y + 12, UiDraw.TEXT_DIM, false);
			if (open) enchantBody(g, e, x + 8, y + 24, w - 16, held);
			hit(x, y, w, 22, () -> toggleEnchant(e), null);
		}
	}

	/** Misst (g == null) bzw. zeichnet den aufgeklappten Teil eines Enchants. Rückgabe: Höhe. */
	private int enchantBody(GuiGraphicsExtractor g, WikiData.Enchant e, int x, int y, int w, int held) {
		int y0 = y;
		// volle Beschreibung
		if (e.desc != null && !e.desc.isBlank()) {
			List<FormattedCharSequence> lines = split(e.desc, w);
			if (g != null) for (int i = 0; i < lines.size(); i++) g.text(this.font, lines.get(i), x, y + i * 10, UiDraw.TEXT, false);
			y += lines.size() * 10 + 4;
		}
		// Max-Name, z. B. „Doppelfang X“
		if (e.max != null && !e.max.isBlank()) {
			String mx = fit(e.max, w - 12, true);
			int bw = width(mx, true) + 12;
			if (g != null) {
				UiDraw.round2(g, x, y, bw, 14, 0x26F2C94C);
				UiDraw.round2Outline(g, x, y, bw, 14, 0xA0F2C94C);
				g.text(this.font, Component.literal(mx).withStyle(st -> st.withBold(true)), x + 6, y + 3, UiDraw.GOLD, false);
			}
			y += 18;
		}
		// Werte je Stufe
		int max = e.maxLevel > 0 ? e.maxLevel : e.chances != null ? e.chances.length : 0;
		String[] vals = new String[Math.max(0, max)];
		boolean any = false;
		for (int l = 1; l <= max; l++) {
			EnchantWiki.Value v = EnchantWiki.value(e, l);
			vals[l - 1] = v == null ? null : v.text();
			any |= v != null;
		}
		if (any) {
			if (g != null) g.text(this.font, e.chances != null ? "Auslösechance je Stufe" : "Wirkung je Stufe", x, y, UiDraw.TEXT_DIM, false);
			y += 11;
			int perRow = Math.min(5, max), gap = 3, cellH = 22;
			int cellW = (w - (perRow - 1) * gap) / perRow;
			int rows = (max + perRow - 1) / perRow;
			if (g != null) {
				for (int i = 0; i < max; i++) {
					int cx = x + (i % perRow) * (cellW + gap), cy = y + (i / perRow) * (cellH + gap);
					boolean mine = held == i + 1;
					UiDraw.round2(g, cx, cy, cellW, cellH, mine ? 0x223FE0FF : 0x16FFFFFF);
					if (mine) {
						UiDraw.round2Outline(g, cx, cy, cellW, cellH, UiDraw.CYAN);
						UiDraw.round2Outline(g, cx + 1, cy + 1, cellW - 2, cellH - 2, UiDraw.alpha(UiDraw.CYAN, 0x70));
					}
					g.text(this.font, EnchantWiki.roman(i + 1), cx + 4, cy + 3, 0xFF8A94A2, false);
					boolean has = vals[i] != null;
					String v = has ? fit(vals[i], cellW - 8, true) : "–";
					g.text(this.font, Component.literal(v).withStyle(st -> st.withBold(has)), cx + 4, cy + 12,
							has ? 0xFFFFE066 : 0xFF6A7480, false);
				}
			}
			y += rows * (cellH + gap) + 1;
			if (held > 0 && held <= max) {
				StringBuilder s = new StringBuilder("Deine Stufe: ").append(EnchantWiki.roman(held));
				if (vals[held - 1] != null) s.append(" → ").append(vals[held - 1]);
				if (held < max) {
					s.append(" · nächste Stufe ").append(EnchantWiki.roman(held + 1));
					if (vals[held] != null) s.append(" → ").append(vals[held]);
					if (e.chances != null && held < e.chances.length)
						s.append(" (+").append(Fmt.pct(e.chances[held] - e.chances[held - 1])).append(")");
				} else {
					s.append(" (Max.)");
				}
				List<FormattedCharSequence> l = split(s.toString(), w);
				if (g != null) for (int i = 0; i < l.size(); i++) g.text(this.font, l.get(i), x, y + i * 10, UiDraw.CYAN, false);
				y += l.size() * 10 + 2;
			}
		}
		// Fuß: Max. Stufe · Sockel · Wirkt in
		y += 2;
		if (g != null) {
			Component foot = Component.literal("Max. Stufe ").withStyle(st -> st.withColor(0x9AA4B2))
					.append(Component.literal(String.valueOf(Math.max(1, max))).withStyle(st -> st.withBold(true).withColor(0xE9EEF3)));
			if (e.usesSocket != null)
				foot = foot.copy().append(Component.literal(e.usesSocket ? "  ·  Belegt einen Sockel" : "  ·  Belegt keinen Sockel")
						.withStyle(st -> st.withColor(0x9AA4B2)));
			g.text(this.font, foot, x, y, 0xFFFFFFFF, false);
		}
		y += 13;
		List<String> places = e.places == null || e.places.isEmpty() ? List.of("überall") : e.places;
		int lw = this.font.width("Wirkt in") + 6;
		if (g != null) g.text(this.font, "Wirkt in", x, y + 2, UiDraw.TEXT_DIM, false);
		int px = x + lw;
		for (String p : places) {
			String ps = fit(p, w - lw - 8, false);
			int pw0 = this.font.width(ps) + 8;
			if (px + pw0 > x + w && px > x + lw) {
				px = x + lw;
				y += 14;
			}
			if (g != null) {
				UiDraw.round2(g, px, y, pw0, 12, UiDraw.alpha(UiDraw.accent(), 0x1E));
				UiDraw.round2Outline(g, px, y, pw0, 12, UiDraw.alpha(UiDraw.accent(), 0x70));
				g.text(this.font, ps, px + 4, y + 2, UiDraw.TEXT, false);
			}
			px += pw0 + 3;
		}
		y += 12;
		return y - y0;
	}

	// ---------------------------------------------------------------- Aussehen

	private void initStyle() {
		BlazeConfig.Style st = cfg().style;
		int x = cx0, y = cy0;

		// Vorschau-Karte
		card(x, y, cw, 40);
		y += 46;

		// Schrift & Form
		card(x, y, cw, 40);
		heading("SCHRIFT & FORM", x + 8, y + 6);
		int fw = 88;
		addRenderableWidget(new FlatButton(x + 8, y + 17, fw, 16,
				() -> Component.literal(FontChoice.current().label + "  ›"),
				b -> { st.font = (st.font + 1) % FontChoice.values().length; cfg().save(); }));
		int tw = (cw - 16 - fw - 4 - 8) / 3;
		int tx = x + 8 + fw + 4;
		addRenderableWidget(new FlatToggle(tx, y + 17, tw, 16, "Schatten", () -> st.shadow, b -> { st.shadow = !st.shadow; cfg().save(); }));
		addRenderableWidget(new FlatToggle(tx + tw + 4, y + 17, tw, 16, "Rund", () -> st.rounded, b -> { st.rounded = !st.rounded; cfg().save(); }));
		addRenderableWidget(new FlatToggle(tx + 2 * (tw + 4), y + 17, tw, 16, "Rahmen", () -> st.border, b -> { st.border = !st.border; cfg().save(); }));
		y += 46;

		// Farben
		card(x, y, cw, 96);
		heading("FARBEN", x + 8, y + 6);
		int chipW = (cw - 16 - 4 * 3) / 5;
		int chx = x + 8;
		for (ColorTarget t : ColorTarget.values()) {
			addRenderableWidget(new FlatButton(chx, y + 17, chipW, 14, t.label, b -> { colorTarget = t; rebuildWidgets(); })
					.selected(() -> colorTarget == t));
			chx += chipW + 3;
		}
		IntSupplier cur = () -> getColor(colorTarget);
		IntConsumer set = c -> { setColor(colorTarget, c); if (hexBox != null) hexBox.setValue(UiDraw.hex(c)); cfg().save(); };
		int size = 14, sgap = (cw - 16 - 12 * size) / 11;
		int sx = x + 8;
		for (int c : PALETTE) {
			addRenderableWidget(new ColorSwatch(sx, y + 36, size, c, cur, set));
			sx += size + sgap;
		}
		hexBox = field(x + 28, y + 55, 64, UiDraw.hex(getColor(colorTarget)), 7);
		hexBox.setResponder(s -> { int c = UiDraw.parseHex(s); if (c >= 0) { setColor(colorTarget, c); cfg().save(); } });
		addRenderableWidget(new FlatButton(x + cw - 8 - 96, y + 55, 96, 16, "Stil zurücksetzen", b -> {
			cfg().style = new BlazeConfig.Style();
			cfg().save();
			rebuildWidgets();
		}));
		int slw = (cw - 16 - 4) / 2;
		addRenderableWidget(new FlatSlider(x + 8, y + 76, slw, 16, "Hintergrund", 0, 100, st.bgAlpha,
				v -> { st.bgAlpha = v; cfg().save(); }));
		addRenderableWidget(new FlatSlider(x + 8 + slw + 4, y + 76, slw, 16, "Menü", 20, 100, st.menuAlpha,
				v -> { st.menuAlpha = v; cfg().save(); }));
	}

	// ---------------------------------------------------------------- Texturen

	private int listRows(int listTop) {
		return Math.max(1, (bot() - 32 - listTop) / 20);
	}

	private void initTextures() {
		int x = cx0, y = cy0;
		card(x, y, cw, 34);
		int listTop = y + 40;
		List<BlazeConfig.TextureEntry> list = cfg().vanillaTextures;
		int rows = listRows(listTop);
		listScroll = Math.clamp(listScroll, 0, Math.max(0, list.size() - rows));
		listMax = Math.max(0, list.size() - rows);
		int ry = listTop;
		for (int i = listScroll; i < Math.min(list.size(), listScroll + rows); i++) {
			BlazeConfig.TextureEntry e = list.get(i);
			addRenderableWidget(new FlatButton(x + cw - 66, ry + 1, 62, 16, "Wieder an", b -> {
				TextureOverrides.remove(e);
				rebuildWidgets();
			}));
			ry += 20;
		}
	}

	// ---------------------------------------------------------------- Blöcke

	private void initBlocks() {
		int x = cx0, y = cy0;
		card(x, y, cw, 80);
		heading("BLOCK-HIGHLIGHT", x + 8, y + 6);
		int hw = (cw - 16 - 4) / 2;
		addRenderableWidget(new FlatToggle(x + 8, y + 17, hw, 16, "Highlight an", () -> cfg().blockHighlight,
				b -> { cfg().blockHighlight = !cfg().blockHighlight; cfg().save(); BlockHighlighter.markDirty(); }));
		addRenderableWidget(new FlatSlider(x + 8 + hw + 4, y + 17, hw, 16, "Reichweite", 4, 32, cfg().highlightRange,
				v -> { cfg().highlightRange = v; cfg().save(); }).suffix(" Blöcke"));

		// Ton beim Abbauen (gilt für alle Blöcke mit Haken ☑ in der Liste)
		addRenderableWidget(new FlatButton(x + 8, y + 37, cw - 16 - 64, 16, () -> Component.literal("Ton beim Abbauen (☑): "
				+ de.blazetracker.ItemHighlight.soundLabel(cfg().blockBreakSound) + "  ›"), b -> {
			List<String> keys = de.blazetracker.ItemHighlight.soundKeys();
			cfg().blockBreakSound = keys.get((keys.indexOf(cfg().blockBreakSound) + 1) % keys.size());
			cfg().save();
		}));
		addRenderableWidget(new FlatButton(x + cw - 8 - 60, y + 37, 60, 16, "Testen",
				b -> de.blazetracker.ItemHighlight.startSound(this.minecraft, cfg().blockBreakSound)));
		y += 20;
		EditBox idBox = field(x + 8, y + 38, cw - 16 - 50 - 70 - 8, "", 64);
		idBox.setHint(Component.literal("z. B. minecraft:lapis_ore").withStyle(s -> s.withColor(0x6A707C)));
		EditBox priceBox = field(x + cw - 8 - 70 - 4 - 50, y + 38, 50, "", 9);
		priceBox.setHint(Component.literal("Preis").withStyle(s -> s.withColor(0x6A707C)));
		addRenderableWidget(new FlatButton(x + cw - 8 - 70, y + 38, 70, 16, "Hinzufügen", b -> {
			Integer p = parse(priceBox.getValue());
			String id = idBox.getValue().trim();
			if (id.isEmpty() || p == null || BlockHighlighter.resolve(id) == null) return;
			if (!id.contains(":")) id = "minecraft:" + id;
			cfg().blockPrices.add(new BlazeConfig.BlockPrice(id, p));
			cfg().save();
			BlockHighlighter.markDirty();
			rebuildWidgets();
		}));

		int listTop = y + 66;
		List<BlazeConfig.BlockPrice> list = cfg().blockPrices;
		int rows = listRows(listTop);
		listScroll = Math.clamp(listScroll, 0, Math.max(0, list.size() - rows));
		listMax = Math.max(0, list.size() - rows);
		int ry = listTop;
		for (int i = listScroll; i < Math.min(list.size(), listScroll + rows); i++) {
			BlazeConfig.BlockPrice bp = list.get(i);
			EditBox pb = field(x + cw - 4 - 18 - 4 - 40 - 4 - 46 - 4 - 56, ry + 1, 56, String.valueOf(bp.price), 9);
			addRenderableWidget(new FlatButton(x + cw - 4 - 18 - 4 - 40 - 4 - 46, ry + 1, 46, 16,
					() -> Component.literal(bp.sound ? "§a☑ Ton" : "§7☐ Ton"),
					b -> { bp.sound = !bp.sound; cfg().save(); }));
			pb.setResponder(s -> { Integer v = parse(s); if (v != null) { bp.price = v; cfg().save(); BlockHighlighter.markDirty(); } });
			addRenderableWidget(new FlatButton(x + cw - 4 - 18 - 4 - 40, ry + 1, 40, 16,
					() -> Component.literal(bp.highlight ? "§aAn" : "§7Aus"),
					b -> { bp.highlight = !bp.highlight; cfg().save(); BlockHighlighter.markDirty(); }));
			addRenderableWidget(new FlatButton(x + cw - 4 - 18, ry + 1, 18, 16, "✕", b -> {
				list.remove(bp);
				cfg().save();
				BlockHighlighter.markDirty();
				rebuildWidgets();
			}));
			ry += 20;
		}
	}


	// ---------------------------------------------------------------- Bereiche

	private static de.blazetracker.Areas.Area editArea;

	private de.blazetracker.Areas.Area editArea() {
		if (editArea == null) editArea = de.blazetracker.Areas.current();
		return editArea;
	}

	private void initAreas() {
		var areas = de.blazetracker.Areas.Area.values();
		int x = cx0, y = cy0;
		card(x, y, cw, 54);
		heading("BEREICH ZUM EINSTELLEN", x + 8, y + 6);
		int chipW = (cw - 16 - (areas.length - 1) * 3) / areas.length;
		for (int i = 0; i < areas.length; i++) {
			var a = areas[i];
			addRenderableWidget(new FlatButton(x + 8 + i * (chipW + 3), y + 17, chipW, 15, a.label,
					b -> { editArea = a; rebuildWidgets(); }).selected(() -> editArea() == a));
		}
		addRenderableWidget(new FlatButton(x + 8, y + 35, 162, 15, () -> {
			String o = cfg().areaOverride;
			return Component.literal("Aktiver Bereich: " + ("AUTO".equals(o) ? "Automatisch" : de.blazetracker.Areas.current().label) + "  ›");
		}, b -> {
			List<String> opts = new ArrayList<>();
			opts.add("AUTO");
			for (var a : areas) opts.add(a.name());
			cfg().areaOverride = opts.get((opts.indexOf(cfg().areaOverride) + 1) % opts.size());
			cfg().save();
		}));
		y += 58;

		int rows = (de.blazetracker.Areas.FEATURES.size() + 1) / 2;
		card(x, y, cw, 17 + rows * 20 + 2 + 15 + 7);
		var ea = editArea();
		heading("SICHTBAR IN: " + ea.label.toUpperCase(), x + 8, y + 6);
		int tw = (cw - 16 - 4) / 2, i = 0;
		for (var en : de.blazetracker.Areas.FEATURES.entrySet()) {
			String key = en.getKey();
			addRenderableWidget(new FlatToggle(x + 8 + (i % 2) * (tw + 4), y + 17 + (i / 2) * 20, tw, 16, en.getValue(),
					() -> de.blazetracker.Areas.visible(ea, key), b -> de.blazetracker.Areas.toggle(ea, key)));
			i++;
		}
		int by = y + 17 + ((de.blazetracker.Areas.FEATURES.size() + 1) / 2) * 20 + 2;
		int bw = (cw - 16 - 8) / 3;
		addRenderableWidget(new FlatButton(x + 8, by, bw, 15, "Alle an", b -> {
			for (String k : de.blazetracker.Areas.FEATURES.keySet()) de.blazetracker.Areas.set(ea, k, true);
		}));
		addRenderableWidget(new FlatButton(x + 8 + bw + 4, by, bw, 15, "Alle aus", b -> {
			for (String k : de.blazetracker.Areas.FEATURES.keySet()) de.blazetracker.Areas.set(ea, k, false);
		}));
		addRenderableWidget(new FlatButton(x + 8 + 2 * (bw + 4), by, bw, 15, "Auf alle übertragen",
				b -> de.blazetracker.Areas.copyToAll(ea)));
	}

	private void drawAreas(GuiGraphicsExtractor g) {
		int x = cx0, y = cy0;
		// Punkt auf dem Bereich, in dem du gerade bist
		var areas = de.blazetracker.Areas.Area.values();
		int chipW = (cw - 16 - (areas.length - 1) * 3) / areas.length;
		int ci = de.blazetracker.Areas.current().ordinal();
		int dx = x + 8 + ci * (chipW + 3) + chipW - 5;
		UiDraw.round(g, dx - 1, y + 15, 5, 5, 0xFF000000);
		UiDraw.round(g, dx, y + 16, 3, 3, 0xFF55FF55);
		String det = this.font.plainSubstrByWidth("● Du bist hier: " + de.blazetracker.Areas.detected().label, Math.max(0, cw - 176 - 8));
		g.text(this.font, det, x + 176, y + 39, 0xFF55FF55, false);
		String bio = de.blazetracker.Areas.biomeId();
		if (!bio.isEmpty()) {
			String b = this.font.plainSubstrByWidth("Biom: " + bio, cw - 8);
			g.text(this.font, b, x + cw - 8 - this.font.width(b), y + 6, UiDraw.TEXT_DIM, false);
		}
	}


	// ---------------------------------------------------------------- Eigenes Team

	private void initMyTeam() {
		var t = cfg().myTeam;
		int x = cx0, y = cy0;
		card(x, y, cw, 38);
		heading("DEIN TEAM", x + 8, y + 6);
		EditBox nameBox = field(x + 8, y + 17, 110, t.name, 24);
		nameBox.setResponder(v -> { if (!v.isBlank()) { t.name = v.trim(); cfg().save(); } });
		int sx = x + 8 + 110 + 6, size = 12;
		for (int c : PALETTE) {
			if (c == 0x101218) continue;
			addRenderableWidget(new ColorSwatch(sx, y + 19, size, c, () -> t.color, v -> { t.color = v; cfg().save(); }));
			sx += size + 2;
		}
		y += 44;
		card(x, y, cw, bot() - 32 - y);
		EditBox add = field(x + 8, y + 17, cw - 16 - 84, "", 16);
		add.setHint(Component.literal("Spielername eingeben…").withStyle(st -> st.withColor(0x6A707C)));
		addRenderableWidget(new FlatButton(x + cw - 8 - 80, y + 17, 80, 16, "Hinzufügen", b -> {
			String v = add.getValue().trim();
			if (!v.matches("[A-Za-z0-9_]{2,16}") || de.blazetracker.Enemies.inMyTeam(v)) return;
			t.players.add(v);
			cfg().save();
			rebuildWidgets();
		}));
		addRenderableWidget(new FlatToggle(x, bot() - 26, cw, 18, "Meldungs-Chat (online/offline)",
				() -> de.blazetracker.PresenceHud.INSTANCE.enabled(),
				b -> de.blazetracker.Areas.toggle(de.blazetracker.Areas.current(), "presence")));
		int listTop = y + 38, rowH = 15;
		int rows = Math.max(1, (bot() - 34 - listTop) / rowH);
		listScroll = Math.clamp(listScroll, 0, Math.max(0, t.players.size() - rows));
		listMax = Math.max(0, t.players.size() - rows);
		int ry = listTop;
		for (int i = listScroll; i < Math.min(t.players.size(), listScroll + rows); i++) {
			String pn = t.players.get(i);
			addRenderableWidget(new FlatButton(x + cw - 8 - 16, ry, 16, 13, "✕", b -> {
				t.players.remove(pn);
				cfg().save();
				rebuildWidgets();
			}));
			ry += rowH;
		}
	}

	private void drawMyTeam(GuiGraphicsExtractor g) {
		var t = cfg().myTeam;
		int x = cx0, y = cy0 + 44;
		int on = 0, afk = 0;
		for (String p : t.players) if (de.blazetracker.Enemies.isOnline(p)) { on++; if (de.blazetracker.Enemies.isAfk(p)) afk++; }
		String sum = "🛡 " + on + "/" + t.players.size() + " online" + (afk > 0 ? " · " + afk + " AFK" : "");
		g.text(this.font, sum, x + cw - 8 - this.font.width(sum), cy0 + 6, 0xFF000000 | t.color, false);
		g.text(this.font, Component.literal("MITGLIEDER").withStyle(st -> st.withColor(UiDraw.accent() & 0xFFFFFF)), x + 8, y + 6, 0xFFFFFFFF, false);
		int listTop = y + 38, rowH = 15;
		int rows = Math.max(1, (bot() - 34 - listTop) / rowH);
		int ry = listTop;
		if (t.players.isEmpty()) {
			g.text(this.font, "Trag oben deine Team-Mitglieder ein – /team zeigt, wer online ist", x + 8, ry + 2, UiDraw.TEXT_DIM, false);
		}
		for (int i = listScroll; i < Math.min(t.players.size(), listScroll + rows); i++) {
			String pn = t.players.get(i);
			boolean online = de.blazetracker.Enemies.isOnline(pn), isAfk = online && de.blazetracker.Enemies.isAfk(pn);
			UiDraw.round(g, x + 6, ry, cw - 12, 13, 0x12FFFFFF);
			UiDraw.round(g, x + 10, ry + 4, 5, 5, isAfk ? 0xFFFFAA00 : online ? 0xFF55FF55 : 0xFF555555);
			g.text(this.font, Component.literal(pn).withStyle(st -> st.withColor(t.color)), x + 20, ry + 3, 0xFFFFFFFF, false);
			g.text(this.font, isAfk ? "AFK" : online ? "online" : "offline", x + 20 + this.font.width(pn) + 8, ry + 3,
					isAfk ? 0xFFFFAA00 : online ? 0xFF55FF55 : 0xFF6A707C, false);
			ry += rowH;
		}
	}

	// ---------------------------------------------------------------- Gegner

	private static int enemyTeam = 0;

	private BlazeConfig.EnemyTeam selectedTeam() {
		var teams = cfg().enemyTeams;
		if (teams.isEmpty()) return null;
		enemyTeam = Math.clamp(enemyTeam, 0, teams.size() - 1);
		return teams.get(enemyTeam);
	}

	private void initEnemies() {
		var teams = cfg().enemyTeams;
		int x = cx0, y = cy0;
		card(x, y, cw, 56);
		heading("TEAMS", x + 8, y + 6);
		// Team-Chips + „+ Team“
		int addW = 50, n = Math.max(1, teams.size());
		int chipW = Math.min(76, (cw - 16 - addW - 3 - (n - 1) * 3) / n);
		for (int i = 0; i < teams.size(); i++) {
			var t = teams.get(i);
			int idx = i;
			addRenderableWidget(new FlatButton(x + 8 + i * (chipW + 3), y + 17, chipW, 15,
					() -> Component.literal(this.font.plainSubstrByWidth(t.name, chipW - 6)).withStyle(st -> st.withColor(t.color)),
					b -> { enemyTeam = idx; listScroll = 0; rebuildWidgets(); }).selected(() -> enemyTeam == idx));
		}
		addRenderableWidget(new FlatButton(x + 8 + teams.size() * (chipW + 3), y + 17, addW, 15, "+ Team", b -> {
			BlazeConfig.EnemyTeam t = new BlazeConfig.EnemyTeam();
			t.name = "Team " + (cfg().enemyTeams.size() + 1);
			int[] cols = {0xFF5555, 0xFFAA00, 0xAA55FF, 0x5599FF, 0xFF77CC, 0xFFFF55};
			t.color = cols[cfg().enemyTeams.size() % cols.length];
			cfg().enemyTeams.add(t);
			enemyTeam = cfg().enemyTeams.size() - 1;
			cfg().save();
			rebuildWidgets();
		}));

		var sel = selectedTeam();
		if (sel != null) {
			EditBox nameBox = field(x + 8, y + 36, 96, sel.name, 24);
			nameBox.setResponder(v -> { if (!v.isBlank()) { sel.name = v.trim(); cfg().save(); } });
			int sx = x + 8 + 96 + 4, size = 12;
			for (int c : PALETTE) {
				if (c == 0x101218) continue;
				addRenderableWidget(new ColorSwatch(sx, y + 38, size, c, () -> sel.color, v -> { sel.color = v; cfg().save(); }));
				sx += size + 2;
			}
			addRenderableWidget(new FlatButton(x + cw - 8 - 56, y + 37, 56, 14, "Löschen", b -> {
				cfg().enemyTeams.remove(sel);
				enemyTeam = 0;
				cfg().save();
				rebuildWidgets();
			}));
		}
		y += 62;

		// Spieler im Team
		card(x, y, cw, bot() - 32 - y);
		if (sel != null) {
			EditBox add = field(x + 8, y + 17, cw - 16 - 84, "", 16);
			add.setHint(Component.literal("Spielername eingeben…").withStyle(st -> st.withColor(0x6A707C)));
			addRenderableWidget(new FlatButton(x + cw - 8 - 80, y + 17, 80, 16, "Hinzufügen", b -> {
				String v = add.getValue().trim();
				if (!v.matches("[A-Za-z0-9_]{2,16}")) return;
				for (var t : cfg().enemyTeams) t.players.removeIf(pn -> pn.equalsIgnoreCase(v)); // nur in einem Team
				sel.players.add(v);
				cfg().save();
				rebuildWidgets();
			}));
			int listTop = y + 38, rowH = 15;
			int rows = Math.max(1, (bot() - 34 - listTop) / rowH);
			listScroll = Math.clamp(listScroll, 0, Math.max(0, sel.players.size() - rows));
			listMax = Math.max(0, sel.players.size() - rows);
			int ry = listTop;
			for (int i = listScroll; i < Math.min(sel.players.size(), listScroll + rows); i++) {
				String pn = sel.players.get(i);
				addRenderableWidget(new FlatButton(x + cw - 8 - 16, ry, 16, 13, "✕", b -> {
					sel.players.remove(pn);
					cfg().save();
					rebuildWidgets();
				}));
				ry += rowH;
			}
		}

		// Schalter unten
		int tw = (cw - 4) / 2;
		addRenderableWidget(new FlatToggle(x, bot() - 26, tw, 18, "Gegner im Tab", () -> cfg().tabMarkEnemies,
				b -> { cfg().tabMarkEnemies = !cfg().tabMarkEnemies; cfg().save(); }));
		addRenderableWidget(new FlatToggle(x + tw + 4, bot() - 26, cw - tw - 4, 18, "AFK nach rechts", () -> cfg().tabAfkRight,
				b -> { cfg().tabAfkRight = !cfg().tabAfkRight; cfg().save(); }));
	}

	private void drawEnemies(GuiGraphicsExtractor g) {
		int x = cx0, y = cy0;
		int online = de.blazetracker.Enemies.onlineCount();
		String sum = "⚔ " + online + " Gegner online";
		g.text(this.font, sum, x + cw - 8 - this.font.width(sum), y + 6, online > 0 ? 0xFFFF5555 : 0xFF55FF55, false);
		var sel = selectedTeam();
		y += 62;
		if (sel == null) {
			g.textWithWordWrap(this.font, Component.literal("Noch kein Team. Klicke oben auf „+ Team“, gib dem Team einen Namen und eine Farbe "
					+ "und trage dann die Spieler ein. Mit /gegner siehst du im Chat, wer online ist."), x + 8, y + 10, cw - 16, UiDraw.TEXT_DIM, false);
			return;
		}
		g.text(this.font, Component.literal("SPIELER IN ").withStyle(st -> st.withColor(UiDraw.accent() & 0xFFFFFF))
				.append(Component.literal(sel.name.toUpperCase()).withStyle(st -> st.withColor(sel.color))), x + 8, y + 6, 0xFFFFFFFF, false);
		int listTop = y + 38, rowH = 15;
		int rows = Math.max(1, (bot() - 34 - listTop) / rowH);
		int ry = listTop;
		if (sel.players.isEmpty()) {
			g.text(this.font, "Noch keine Spieler in diesem Team", x + 8, ry + 2, UiDraw.TEXT_DIM, false);
		}
		for (int i = listScroll; i < Math.min(sel.players.size(), listScroll + rows); i++) {
			String pn = sel.players.get(i);
			boolean on = de.blazetracker.Enemies.isOnline(pn), isAfk = on && de.blazetracker.Enemies.isAfk(pn);
			UiDraw.round(g, x + 6, ry, cw - 12, 13, 0x12FFFFFF);
			UiDraw.round(g, x + 10, ry + 4, 5, 5, isAfk ? 0xFFFFAA00 : on ? 0xFF55FF55 : 0xFF555555);
			g.text(this.font, Component.literal(pn).withStyle(st -> st.withColor(sel.color)), x + 20, ry + 3, 0xFFFFFFFF, false);
			g.text(this.font, isAfk ? "AFK" : on ? "online" : "offline", x + 20 + this.font.width(pn) + 8, ry + 3,
					isAfk ? 0xFFFFAA00 : on ? 0xFF55FF55 : 0xFF6A707C, false);
			ry += rowH;
		}
		if (sel.players.size() > rows) {
			String h = (listScroll + 1) + "–" + Math.min(sel.players.size(), listScroll + rows) + " von " + sel.players.size();
			g.text(this.font, h, x + cw - 8 - this.font.width(h) - 20, y + 6, UiDraw.TEXT_DIM, false);
		}
	}


	// ================================================================== Einzelne Seiten

	private void initSession() {
		section("ZEIT");
		rowSlider("Uhr stoppt nach … ohne neue Items", 10, 600, cfg().sessionAfkSeconds, v -> cfg().sessionAfkSeconds = v, " s");
		section("SESSION");
		addRenderableWidget(new FlatButton(cx0 + cw - 130, rowY, 130, 16,
				() -> Component.literal(cfg().sessionPaused ? "▶ Fortsetzen" : "❚❚ Pausieren").withStyle(st -> st.withColor(cfg().sessionPaused ? 0x55FF55 : 0xFFFF55)),
				b -> de.blazetracker.MiningSession.togglePause()));
		rowLabels.add(new Object[]{"Session anhalten (Uhr & Gems stehen)", cx0 + 6, rowY + 4});
		rowY += 19;
		rowButton("Gems, Kisten und Zeit auf 0", "Session zurücksetzen", de.blazetracker.MiningSession::reset);
		section("GEMS/H NACH ERZ");
		{
			int tw = (cw - 8) / 3;
			addRenderableWidget(new FlatToggle(cx0, rowY, tw, 16, "Aufschlüsseln", () -> cfg().sessionBreakdown, b -> { cfg().sessionBreakdown = !cfg().sessionBreakdown; cfg().save(); }));
			addRenderableWidget(new FlatToggle(cx0 + tw + 4, rowY, tw, 16, "Prozent", () -> cfg().sessionBreakdownPercent, b -> { cfg().sessionBreakdownPercent = !cfg().sessionBreakdownPercent; cfg().save(); }));
			addRenderableWidget(new FlatToggle(cx0 + 2 * (tw + 4), rowY, tw, 16, "„Rest“-Zeile", () -> cfg().sessionBreakdownRest, b -> { cfg().sessionBreakdownRest = !cfg().sessionBreakdownRest; cfg().save(); }));
			rowY += 19;
		}
		rowSlider("Erz-Zeilen höchstens", 1, 10, cfg().sessionBreakdownLines, v -> cfg().sessionBreakdownLines = v, "");
		info("Gezählt werden Items aus deiner Preisliste, die beim Abbauen ins Inventar kommen (nicht bei offenen Kisten/Shops). "
				+ "Schatzkisten kommen aus der Chat-Nachricht „Du hast eine Schatzkiste gefunden“. Taste U setzt ebenfalls zurück.");
	}

	private void initDurability() {
		info("Zeigt Haltbarkeit und geschätzte Restzeit des Werkzeugs in deiner Hand. Gemessen wird nur, während du wirklich abbaust "
				+ "(Pausen über 10 s zählen nicht). Liegt das Werkzeug in einem gesperrten Slot, steht zusätzlich die Zeit bis zum Tool-Schutz da.");
		info("„Reparatur ausgelöst“: Blöcke, bei denen dein Werkzeug keine Haltbarkeit verloren hat (Enchant). In Klammern: Anteil an allen "
				+ "selbst abgebauten Blöcken. Zurücksetzen mit der Mining-Session (Taste U).");
	}

	private void initBoosterTimers() {
		section("TAB-LISTE");
		rowToggle("Restzeiten unter der Tab-Liste", () -> cfg().boosterInTab, () -> cfg().boosterInTab = !cfg().boosterInTab);
		StringBuilder sb = new StringBuilder();
		for (var t : de.blazetracker.BoosterTimers.active()) {
			if (sb.length() > 0) sb.append(" · ");
			sb.append(t.label).append(" ").append(de.blazetracker.BoosterTimers.mmss(de.blazetracker.BoosterTimers.remainingMs(t)));
		}
		info(sb.length() == 0 ? "Gerade läuft kein Booster." : "Aktiv: " + sb);
		info("Erkannt aus dem Chat („… hat einen Minen-Booster aktiviert! (30 Min)“) und aus dem /booster-Menü – dort werden "
				+ "die Restzeiten automatisch übernommen, auch für Booster, die vor deinem Join gestartet wurden.");
	}

	private void initChest() {
		section("DAUER");
		rowField("Dauer eines Chest-Boosters (Sekunden)", String.valueOf(cfg().boosterSeconds), 5,
				v -> { Integer i = parse(v); if (i != null && i > 0) cfg().boosterSeconds = i; });
		rowField("Ausblenden nach … Minuten (0 = nie)", String.valueOf(cfg().boosterHideMinutes), 4,
				v -> { Integer i = parse(v); if (i != null) cfg().boosterHideMinutes = i; });
	}

	private void initKit() {
		section("KIT");
		rowField("Wartezeit nach dem Abholen (Sekunden)", String.valueOf(cfg().kitSeconds), 5,
				v -> { Integer i = parse(v); if (i != null && i > 0) cfg().kitSeconds = i; });
		info("Startet bei „Du hast das Kit …“ im Chat – egal welches Kit.");
	}

	private void initPresence() {
		section("ANZEIGE");
		rowSlider("Meldung sichtbar für", 5, 300, cfg().presenceSeconds, v -> cfg().presenceSeconds = v, " s");
		rowButton("Alle Meldungen entfernen", "Leeren", de.blazetracker.PresenceFeed::clear);
		info("Erscheint nur, wenn ein Gegner oder Teammate online kommt bzw. offline geht, und verschwindet danach von selbst. "
				+ "Kurzes Flackern der Tab-Liste wird ignoriert (offline erst nach 10 s).");
	}


	private void initPlanner() {
		section("PLAN");
		info("Unter deinem Inventar Rezept suchen und hinzufügen – rechts daneben steht dann pro Zutat „vorhanden / benötigt“.");
		var t = cfg().craftTargets;
		int ry = rowY;
		for (String id : new ArrayList<>(t)) {
			addRenderableWidget(new FlatButton(cx0 + cw - 18, ry, 18, 15, "✕", b -> { t.remove(id); cfg().save(); rebuildWidgets(); }));
			ry += 18;
		}
	}

	private void drawPlannerPage(GuiGraphicsExtractor g) {
		var t = cfg().craftTargets;
		int ry = rowY;
		if (t.isEmpty()) { emptyState(g, ry, "Noch keine Rezepte im Plan"); return; }
		for (String id : t) {
			var it = de.blazetracker.WikiData.item(id);
			UiDraw.round(g, cx0, ry, cw - 22, 15, 0x14FFFFFF);
			if (it != null) {
				g.pose().pushMatrix();
				g.pose().translate(cx0 + 2, ry + 1);
				g.pose().scale(0.8f, 0.8f);
				g.item(it.stack(), 0, 0);
				g.pose().popMatrix();
				g.text(this.font, it.name, cx0 + 20, ry + 4, 0xFFFFFFFF, true);
			}
			ry += 18;
		}
	}

	private void initTabList() {
		section("TAB-LISTE");
		rowToggle("Gegner & Team einfärben + Anzahl anzeigen", () -> cfg().tabMarkEnemies, () -> cfg().tabMarkEnemies = !cfg().tabMarkEnemies);
		rowToggle("AFK-Spieler nach rechts sortieren", () -> cfg().tabAfkRight, () -> cfg().tabAfkRight = !cfg().tabAfkRight);
		rowToggle("Booster-Restzeiten anzeigen", () -> cfg().boosterInTab, () -> cfg().boosterInTab = !cfg().boosterInTab);
	}

	// ================================================================== Aussehen einer einzelnen Anzeige

	private void rowColors(String label, IntSupplier get, IntConsumer set) {
		rowLabels.add(new Object[]{label, cx0 + 6, rowY + 3, cw - PALETTE.length * 14 - 10});
		int size = 11, gap = 3;
		int sx = cx0 + cw - PALETTE.length * (size + gap) + gap;
		for (int c : PALETTE) {
			addRenderableWidget(new ColorSwatch(sx, rowY + 2, size, c, get, v -> { set.accept(v); cfg().save(); }));
			sx += size + gap;
		}
		rowY += 17;
	}

	/** Unterseite der Aussehen-Ansicht: 0 Schrift & Farben, 1 Hintergrund, 2 Größe & Vorschau. */
	private static int styleSub = 0;


	// ---------------------------------------------------------------- Buch-Filter

	private record BookRow(de.blazetracker.WikiData.EnchantCategory cat, de.blazetracker.WikiData.Enchant ench) {}

	private static String bookQuery = "";
	private static String bookCat = "";
	private int bookListTop;

	private List<BookRow> bookRows() {
		List<BookRow> l = new ArrayList<>();
		String q = bookQuery.toLowerCase(java.util.Locale.ROOT).trim();
		for (var c : de.blazetracker.WikiData.enchants()) {
			if (!bookCat.isEmpty() && !bookCat.equals(c.id)) continue;
			for (var e : c.enchants) {
				if (!q.isEmpty() && !e.name.toLowerCase(java.util.Locale.ROOT).contains(q) && !c.name.toLowerCase(java.util.Locale.ROOT).contains(q)) continue;
				l.add(new BookRow(c, e));
			}
		}
		return l;
	}

	private void initBookFilter() {
		EditBox q = field(cx0, rowY, cw - 104, bookQuery, 30);
		q.setHint(Component.literal("Buch suchen, z. B. Erfahrung").withStyle(st -> st.withColor(0x6A707C)));
		q.setResponder(v -> { bookQuery = v; listScroll = 0; });
		addRenderableWidget(new FlatButton(cx0 + cw - 100, rowY, 100, 16,
				() -> Component.literal(cfg().bookFilter.size() + " ausgewählt · leeren"), b -> { cfg().bookFilter.clear(); cfg().save(); }));
		rowY += 19;
		// Kategorie-Chips in Buchfarbe
		var cats = de.blazetracker.BookCategory.all();
		int n = cats.size() + 1, chipW = (cw - (n - 1) * 2) / n;
		for (int i = 0; i < n; i++) {
			String id = i == 0 ? "" : cats.get(i - 1).id();
			String label = i == 0 ? "Alle" : cats.get(i - 1).forWhat();
			int col = i == 0 ? 0xDDDDDD : cats.get(i - 1).color();
			addRenderableWidget(new FlatButton(cx0 + i * (chipW + 2), rowY, chipW, 14,
					() -> Component.literal(this.font.plainSubstrByWidth(label, chipW - 4)).withStyle(st -> st.withColor(col)),
					b -> { bookCat = id; listScroll = 0; rebuildWidgets(); }).selected(() -> bookCat.equals(id)));
		}
		rowY += 18;
		bookListTop = rowY;
	}

	/** Klickflächen der Buch-Zeilen (werden beim Zeichnen gesetzt). */

	private void drawBookFilter(GuiGraphicsExtractor g) {
		var rows = bookRows();
		int vis = Math.max(1, (bot() - 32 - bookListTop) / 16);
		listScroll = Math.clamp(listScroll, 0, Math.max(0, rows.size() - vis));
		listMax = Math.max(0, rows.size() - vis);
		int ry = bookListTop;
		for (int i = listScroll; i < Math.min(rows.size(), listScroll + vis); i++) {
			var r = rows.get(i);
			var cat = de.blazetracker.BookCategory.byId(r.cat().id);
			String key = de.blazetracker.BookCategory.key(r.cat(), r.ench());
			boolean on = de.blazetracker.BookFilter.selected(key);
			boolean hov = mouseXLast >= cx0 && mouseXLast < cx0 + cw && mouseYLast >= ry && mouseYLast < ry + 14;
			UiDraw.round(g, cx0, ry, cw, 14, on ? 0x3055FF55 : hov ? 0x26FFFFFF : 0x12FFFFFF);
			if (on) UiDraw.roundOutline(g, cx0, ry, cw, 14, 0x9055FF55);
			hit(cx0, ry, cw, 14, () -> de.blazetracker.BookFilter.toggle(key), null);
			int col = cat != null ? cat.color() : r.ench().color;
			// Haken, Name in Buchfarbe, Kategorie, Seltenheit in ihrer Farbe, maximale Stufe
			g.text(this.font, on ? "✔" : "·", cx0 + 4, ry + 3, on ? 0xFF55FF55 : 0xFF6A707C, false);
			g.text(this.font, Component.literal(r.ench().name).withStyle(st -> st.withColor(col).withBold(true)), cx0 + 14, ry + 3, 0xFFFFFFFF, false);
			String forWhat = cat != null ? cat.forWhat() : r.cat().name;
			g.text(this.font, forWhat, cx0 + 112, ry + 3, UiDraw.TEXT_DIM, false);
			String rar = "M".equals(r.ench().rarity) ? "Mystisch" : r.ench().rarity;
			g.text(this.font, Component.literal(rar).withStyle(st -> st.withColor(r.ench().rarityColor)), cx0 + 200, ry + 3, 0xFFFFFFFF, false);
			if (r.ench().max != null && !r.ench().max.isEmpty()) {
				String mx = "max " + r.ench().max;
				g.text(this.font, mx, cx0 + cw - 6 - this.font.width(mx), ry + 3, UiDraw.TEXT_DIM, false);
			}
			ry += 16;
		}
		if (rows.isEmpty()) emptyState(g, bookListTop, "Kein Buch gefunden");
		else if (rows.size() > vis) g.text(this.font, "Mausrad zum Scrollen · " + rows.size() + " Bücher", cx0, bot() - 21, UiDraw.TEXT_DIM, false);
		else g.text(this.font, "Nur in der Warzone · ausgewählte Bücher leuchten in Kisten hellgrün", cx0, bot() - 21, UiDraw.TEXT_DIM, false);
	}

	private int ruleListTop;

	private void initCases() {
		var rules = cfg().highlightRules;
		// Neue Regel: Item-ID oder Name eintippen
		EditBox add = field(cx0, rowY, cw - 150, "", 80);
		add.setHint(Component.literal("Item-ID oder Name, z. B. minecraft:experience_bottle").withStyle(st -> st.withColor(0x6A707C)));
		addRenderableWidget(new FlatButton(cx0 + cw - 146, rowY, 60, 16, "+ Regel", b -> {
			if (add.getValue().isBlank()) return;
			var r = de.blazetracker.ItemHighlight.ruleFrom(add.getValue());
			de.blazetracker.ItemHighlight.add(r);
			this.minecraft.gui.setScreen(new ItemRuleScreen(this, r));
		}).primary());
		addRenderableWidget(new FlatButton(cx0 + cw - 82, rowY, 82, 16, "Item in der Hand", b -> {
			if (this.minecraft.player == null || this.minecraft.player.getMainHandItem().isEmpty()) return;
			var r = de.blazetracker.ItemHighlight.ruleFrom(this.minecraft.player.getMainHandItem());
			de.blazetracker.ItemHighlight.add(r);
			this.minecraft.gui.setScreen(new ItemRuleScreen(this, r));
		}));
		rowY += 20;
		int bw = (cw - 12) / 4;
		addRenderableWidget(new FlatButton(cx0, rowY, bw, 16, "Sound-Ordner", b -> {
			de.blazetracker.UserPack.ensureFolders();
			com.mojang.blaze3d.Blaze3D.openPath(de.blazetracker.UserPack.soundDir());
		}));
		addRenderableWidget(new FlatButton(cx0 + bw + 4, rowY, bw, 16, "Sounds neu laden", b -> de.blazetracker.UserPack.rebuildAndReload(this.minecraft)));
		addRenderableWidget(new FlatButton(cx0 + 2 * (bw + 4), rowY, bw, 16, "Standard-Regeln", b -> {
			cfg().highlightRules.addAll(0, BlazeConfig.defaultRulesPublic());
			cfg().save();
			rebuildWidgets();
		}));
		addRenderableWidget(new FlatButton(cx0 + 3 * (bw + 4), rowY, bw, 16, "+ Tränke", b -> {
			BlazeConfig.addMissingPotionRules(cfg().highlightRules);
			cfg().save();
			rebuildWidgets();
		}));
		rowY += 21;
		ruleListTop = rowY;
		int rows = listRows(ruleListTop);
		listScroll = Math.clamp(listScroll, 0, Math.max(0, rules.size() - rows));
		listMax = Math.max(0, rules.size() - rows);
		int ry = ruleListTop;
		for (int i = listScroll; i < Math.min(rules.size(), listScroll + rows); i++) {
			var r = rules.get(i);
			int idx = i;
			addRenderableWidget(new FlatButton(cx0 + cw - 120, ry + 1, 36, 16, () -> Component.literal(r.enabled ? "An" : "Aus")
					.withStyle(st -> st.withColor(r.enabled ? 0x55FF55 : 0xFF5555)), b -> { r.enabled = !r.enabled; cfg().save(); }));
			addRenderableWidget(new FlatButton(cx0 + cw - 80, ry + 1, 18, 16, "↑", b -> {
				if (idx > 0) { rules.add(idx - 1, rules.remove(idx)); cfg().save(); rebuildWidgets(); }
			}));
			addRenderableWidget(new FlatButton(cx0 + cw - 58, ry + 1, 18, 16, "✎", b -> this.minecraft.gui.setScreen(new ItemRuleScreen(this, r))));
			addRenderableWidget(new FlatButton(cx0 + cw - 36, ry + 1, 36, 16, () -> Component.literal("✕").withStyle(st -> st.withColor(0xFF7777)), b -> {
				rules.remove(r);
				cfg().save();
				rebuildWidgets();
			}));
			ry += 20;
		}
	}

	private void drawCases(GuiGraphicsExtractor g) {
		var rules = cfg().highlightRules;
		if (rules.isEmpty()) { emptyState(g, ruleListTop, "Noch keine Regeln – oben ein Item eintragen"); return; }
		int rows = listRows(ruleListTop);
		int ry = ruleListTop;
		float t = (System.currentTimeMillis() % 100_000L) / 1000f;
		for (int i = listScroll; i < Math.min(rules.size(), listScroll + rows); i++) {
			var r = rules.get(i);
			UiDraw.round(g, cx0, ry, cw - 124, 18, 0x14FFFFFF);
			int col = "RGB".equals(r.colorMode) ? (java.awt.Color.HSBtoRGB(t * 0.5f + i * 0.13f, 1f, 1f) & 0xFFFFFF)
					: "RARITY".equals(r.colorMode) ? (java.awt.Color.HSBtoRGB(((System.currentTimeMillis() / 700) % 6) / 6f, 0.6f, 1f) & 0xFFFFFF) : r.color;
			g.fill(cx0 + 4, ry + 5, cx0 + 12, ry + 13, 0xFF000000 | col);
			String sound = r.sound.isEmpty() ? "" : "  ♪ " + de.blazetracker.ItemHighlight.soundLabel(r.sound);
			String line = this.font.plainSubstrByWidth(r.name + sound, cw - 124 - 20);
			g.text(this.font, line, cx0 + 16, ry + 5, r.enabled ? UiDraw.TEXT : UiDraw.TEXT_DIM, false);
			ry += 20;
		}
		scrollHint(g, rules.size(), rows);
	}

	private void initBoxStyle(de.blazetracker.HudBox box) {
		BlazeConfig.HudPos pos = box.hudPos();
		// Kopf: eigenes Aussehen an/aus + Unterseiten
		int tw = (cw - 12) / 4;
		addRenderableWidget(new FlatToggle(cx0, rowY, tw, 16, "Eigenes", () -> pos.style != null,
				b -> { pos.style = pos.style == null ? cfg().style.copy() : null; box.invalidate(); cfg().save(); rebuildWidgets(); }));
		String[] subs = {"Schrift & Farben", "Hintergrund", "Größe & Vorschau"};
		for (int i = 0; i < 3; i++) {
			int k = i;
			addRenderableWidget(new FlatButton(cx0 + (i + 1) * (tw + 4), rowY, tw, 16, subs[i], b -> { styleSub = k; rebuildWidgets(); })
					.selected(() -> styleSub == k));
		}
		rowY += 21;
		BlazeConfig.Style st = pos.style;
		if (st == null && styleSub != 2) {
			info("„" + box.name() + "“ nutzt das gemeinsame Aussehen (HUD → Aussehen). Schalte „Eigenes“ ein, um Schrift, Farben und "
					+ "Hintergrund nur für diese Anzeige zu ändern. Die Größe stellst du unter „Größe & Vorschau“ ein.");
			return;
		}
		Runnable inv = box::invalidate;
		switch (styleSub) {
			case 0 -> {
				rowButton("Schriftart", FontChoice.values()[st.font].label + "  ›", () -> { st.font = (st.font + 1) % FontChoice.values().length; inv.run(); });
				rowColors("Titel / Beschriftung", () -> st.labelColor, c -> { st.labelColor = c; inv.run(); });
				rowColors("Werte / Zahlen", () -> st.valueColor, c -> { st.valueColor = c; inv.run(); });
				rowColors("Gedimmter Text", () -> st.mutedColor, c -> { st.mutedColor = c; inv.run(); });
				rowColors("Erfolg (grün)", () -> st.successColor, c -> { st.successColor = c; inv.run(); });
				rowColors("Warnung (rot)", () -> st.warnColor, c -> { st.warnColor = c; inv.run(); });
				rowColors("Zeit (gelb)", () -> st.timeColor, c -> { st.timeColor = c; inv.run(); });
			}
			case 1 -> {
				rowColors("Hintergrundfarbe", () -> st.bgColor, c -> st.bgColor = c);
				rowSlider("Hintergrund-Deckkraft", 0, 100, st.bgAlpha, v -> st.bgAlpha = v, " %");
				rowColors("Rahmenfarbe", () -> st.borderColor, c -> st.borderColor = c);
				rowSlider("Innenabstand", 0, 12, st.padding, v -> { st.padding = v; inv.run(); }, " px");
				int t3 = (cw - 8) / 3;
				addRenderableWidget(new FlatToggle(cx0, rowY, t3, 16, "Schatten", () -> st.shadow, b -> { st.shadow = !st.shadow; cfg().save(); }));
				addRenderableWidget(new FlatToggle(cx0 + t3 + 4, rowY, t3, 16, "Runde Ecken", () -> st.rounded, b -> { st.rounded = !st.rounded; cfg().save(); }));
				addRenderableWidget(new FlatToggle(cx0 + 2 * (t3 + 4), rowY, t3, 16, "Rahmen", () -> st.border, b -> { st.border = !st.border; cfg().save(); }));
				rowY += 19;
			}
			default -> {
				rowSlider("Größe", Math.round(box.minScale() * 100), Math.round(box.maxScale() * 100), Math.round(pos.scale * 100),
						v -> { pos.scale = v / 100f; pos.clamp(); pos.scale = Math.clamp(pos.scale, box.minScale(), box.maxScale()); }, " %");
				int t3 = (cw - 8) / 3;
				addRenderableWidget(new FlatButton(cx0, rowY, t3, 16, "Verschieben (J)", b -> this.minecraft.gui.setScreen(new HudEditScreen(this))));
				addRenderableWidget(new FlatButton(cx0 + t3 + 4, rowY, t3, 16, "Auf alle übertragen", b -> {
					BlazeConfig.Style src = pos.style;
					for (de.blazetracker.HudBox other : BlazeTrackerClient.ALL_BOXES) {
						if (other == box) continue;
						other.hudPos().style = src == null ? null : src.copy();
						other.invalidate();
					}
					cfg().save();
				}));
				addRenderableWidget(new FlatButton(cx0 + 2 * (t3 + 4), rowY, t3, 16, "Zurücksetzen", b -> {
					pos.style = null;
					pos.reset();
					box.invalidate();
					cfg().save();
					rebuildWidgets();
				}));
				rowY += 21;
			}
		}
	}

	/** Große Live-Vorschau unter den Einstellungen (auf „Größe & Vorschau“ fast die ganze Fläche). */
	private void drawBoxPreview(GuiGraphicsExtractor g) {
		de.blazetracker.HudBox box = styleBox;
		if (box == null || this.minecraft.player == null) return;
		int[] size = box.unscaledSize(this.minecraft);
		int avail = bot() - 30 - rowY;
		if (avail < 18) return;
		int px = cx0, py = rowY + 2, pwid = cw, phh = avail - 2;
		g.fillGradient(px, py, px + pwid, py + phh, 0xFF3C5A78, 0xFF2D4A2A);   // „Spielwelt“ hinter der Vorschau
		g.text(this.font, "VORSCHAU", px + pwid - 4 - this.font.width("VORSCHAU"), py + 3, 0x90FFFFFF, false);
		float want = styleSub == 2 ? box.hudPos().scale : 1f;
		float sc = Math.min(want, Math.min((pwid - 8f) / size[0], (phh - 6f) / size[1]));
		box.drawAt(g, this.minecraft, px + 4, py + 4, sc, false);
	}

	private void initBlockStyle() {
		section("PREISSCHRIFT AUF DEN BLÖCKEN");
		rowToggle("Preis anzeigen", () -> cfg().blockPriceShow, () -> cfg().blockPriceShow = !cfg().blockPriceShow);
		rowColors("Preisfarbe", () -> cfg().blockPriceColor, c -> cfg().blockPriceColor = c);
		rowSlider("Schriftgröße", 50, 250, cfg().blockPriceScale, v -> cfg().blockPriceScale = v, " %");
		info("Der Regenbogen-Rahmen bleibt immer gleich. Bei sehr großer Schrift wird der Preis auf kleinen Blockseiten automatisch begrenzt.");
	}


	// ================================================================== Cases

	private void initRateTracker(de.blazetracker.ItemRateTracker tr, String infoText) {
		section("ANZEIGE");
		rowSlider("Item-Zeilen höchstens", 1, 20, cfg().rateMaxLines, v -> cfg().rateMaxLines = v, "");
		rowToggle("Zeile „Gesamt“ anzeigen", () -> cfg().rateShowTotal, () -> cfg().rateShowTotal = !cfg().rateShowTotal);
		rowButton("Angezeigt: " + (tr.allKeys().size() - tr.data().hidden.size()) + " von " + tr.allKeys().size() + " Items",
				"Items auswählen …", () -> this.minecraft.gui.setScreen(new RateItemsScreen(this, tr)));
		section("SESSION");
		addRenderableWidget(new FlatButton(cx0 + cw - 130, rowY, 130, 16,
				() -> Component.literal(tr.data().paused ? "▶ Fortsetzen" : "❚❚ Pausieren").withStyle(st -> st.withColor(tr.data().paused ? 0x55FF55 : 0xFFFF55)),
				b -> tr.togglePause()));
		rowLabels.add(new Object[]{"Gesamt: " + Fmt.num(tr.total()) + " Items in " + Fmt.duration(tr.data().ms), cx0 + 6, rowY + 4});
		rowY += 19;
		rowButton("Alle Zähler und die Zeit auf 0", "Zurücksetzen", tr::reset);
		info(infoText + " Die Uhr läuft nur im Bereich und stoppt nach 2 Minuten ohne neues Item. Standardmäßig nur dort sichtbar (änderbar unter „Bereiche“).");
	}

	private void initCaseTracker() {
		section("ZEILEN");
		var rs = de.blazetracker.CaseTracker.Rarity.values();
		int tw = (cw - 8) / 3;
		for (int i = 0; i < rs.length; i++) {
			var r = rs[i];
			addRenderableWidget(new FlatToggle(cx0 + (i % 3) * (tw + 4), rowY, tw, 16, r.label,
					() -> de.blazetracker.CaseTracker.shown(r), b -> de.blazetracker.CaseTracker.setShown(r, !de.blazetracker.CaseTracker.shown(r))));
			if (i % 3 == 2 || i == rs.length - 1) rowY += 19;
		}
		section("GEÖFFNETE KISTEN (WARZONE)");
		{
			int t3 = (cw - 8) / 3;
			addRenderableWidget(new FlatToggle(cx0, rowY, t3, 16, "Kisten", () -> cfg().caseShowChests, b -> { cfg().caseShowChests = !cfg().caseShowChests; cfg().save(); }));
			addRenderableWidget(new FlatToggle(cx0 + t3 + 4, rowY, t3, 16, "Enderkisten", () -> cfg().caseShowEnder, b -> { cfg().caseShowEnder = !cfg().caseShowEnder; cfg().save(); }));
			addRenderableWidget(new FlatToggle(cx0 + 2 * (t3 + 4), rowY, t3, 16, "Cases/Kiste", () -> cfg().caseShowPerChest, b -> { cfg().caseShowPerChest = !cfg().caseShowPerChest; cfg().save(); }));
			rowY += 19;
		}
		section("ZÄHLEN");
		rowToggle("Nur in der Warzone zählen", () -> cfg().caseCountWarzoneOnly, () -> cfg().caseCountWarzoneOnly = !cfg().caseCountWarzoneOnly);
		rowButton("Total: " + de.blazetracker.CaseTracker.total(), "Zähler auf 0", de.blazetracker.CaseTracker::reset);
		info("Neue Cases im Inventar und geöffnete Kisten (nur Warzone) zählen; „Zähler auf 0“ setzt alles zurück.");
	}

	// ================================================================== Waypoints

	private int wpListTop;
	/** Taste zum Setzen (beim Aufbau der Seite gelesen, nicht in jedem Bild). */
	private String wpKeyLabel = "G";


	private void initWaypoints() {
		section("ANZEIGE");
		int hw = (cw - 4) / 2;
		addRenderableWidget(new FlatToggle(cx0, rowY, hw, 16, "Leuchtstrahl", () -> cfg().waypointBeam,
				b -> { cfg().waypointBeam = !cfg().waypointBeam; cfg().save(); }));
		addRenderableWidget(new FlatToggle(cx0 + hw + 4, rowY, cw - hw - 4, 16, "Besuchte Spots ausblenden", () -> cfg().waypointHideEmpty,
				b -> { cfg().waypointHideEmpty = !cfg().waypointHideEmpty; cfg().save(); rebuildWidgets(); }));
		rowY += 19;
		if (cfg().waypointHideEmpty) {
			// 3.2: näher als X Blöcke → Waypoint für Y Sekunden weg; „Gilt für“ alle Spots oder nur leere, optional nur in der Warzone
			addRenderableWidget(new FlatButton(cx0, rowY, hw, 16,
					() -> Component.literal("Gilt für: " + ("EMPTY".equals(cfg().waypointHideMode) ? "Nur ohne Kiste" : "Alle Spots")),
					b -> { cfg().waypointHideMode = "EMPTY".equals(cfg().waypointHideMode) ? "ALL" : "EMPTY"; cfg().save(); }));
			addRenderableWidget(new FlatToggle(cx0 + hw + 4, rowY, cw - hw - 4, 16, "Nur in der Warzone", () -> cfg().waypointHideOnlyWarzone,
					b -> { cfg().waypointHideOnlyWarzone = !cfg().waypointHideOnlyWarzone; cfg().save(); }));
			rowY += 19;
			addRenderableWidget(new FlatSlider(cx0, rowY, hw, 16, "Näher als", 2, 32, cfg().waypointHideRadius,
					v -> { cfg().waypointHideRadius = v; cfg().save(); }).suffix(" Blöcke"));
			addRenderableWidget(new FlatSlider(cx0 + hw + 4, rowY, cw - hw - 4, 16, "Weg für", 10, 300, cfg().waypointHideSeconds,
					v -> { cfg().waypointHideSeconds = v; cfg().save(); }).suffix(" s"));
			rowY += 19;
		}
		// „Nur zeigen bis“ und „Alle löschen“ teilen sich eine Zeile, damit die Liste auch bei kleiner GUI Platz hat
		addRenderableWidget(new FlatSlider(cx0, rowY, hw, 16, "Nur zeigen bis", 0, 500, cfg().waypointRange,
				v -> { cfg().waypointRange = v; cfg().save(); }).suffix(" m").zeroText("immer"));
		var list = de.blazetracker.Waypoints.current();
		addRenderableWidget(new FlatButton(cx0 + hw + 4, rowY, cw - hw - 4, 16,
				() -> Component.literal(confirmClear ? "Wirklich löschen?" : "Alle hier löschen").withStyle(st -> st.withColor(confirmClear ? 0xFF5555 : 0xDDDDDD)),
				b -> {
					if (confirmClear) { de.blazetracker.Waypoints.clearCurrent(); confirmClear = false; }
					else confirmClear = true;
					rebuildWidgets();
				}));
		wpKeyLabel = BlazeTrackerClient.waypointKey.getTranslatedKeyMessage().getString();
		rowY += 21;
		wpListTop = rowY;
		int rows = listRows(wpListTop);
		listScroll = Math.clamp(listScroll, 0, Math.max(0, list.size() - rows));
		listMax = Math.max(0, list.size() - rows);
		int ry = wpListTop;
		for (int i = listScroll; i < Math.min(list.size(), listScroll + rows); i++) {
			BlazeConfig.Waypoint p = list.get(i);
			// Farbe: Klick wechselt durch die Palette
			addRenderableWidget(new FlatButton(cx0 + 2, ry + 2, 14, 14, () -> Component.literal("■").withStyle(st -> st.withColor(p.color)), b -> {
				int idx = 0;
				for (int j = 0; j < PALETTE.length; j++) if (PALETTE[j] == p.color) idx = j;
				p.color = PALETTE[(idx + 1) % PALETTE.length];
				if (p.color == 0x101218 || p.color == 0x555555) p.color = PALETTE[(idx + 2) % PALETTE.length];
				cfg().save();
			}));
			EditBox name = field(cx0 + 19, ry + 1, 100, p.name, 24);
			name.setResponder(v -> { p.name = v.isBlank() ? "Kiste" : v; cfg().save(); });
			addRenderableWidget(new FlatButton(cx0 + cw - 124, ry + 1, 40, 16, () -> Component.literal("Schild")
					.withStyle(st -> st.withColor(p.showLabel ? 0x55FF55 : 0x777777).withStrikethrough(!p.showLabel)), b -> { p.showLabel = !p.showLabel; cfg().save(); }));
			addRenderableWidget(new FlatButton(cx0 + cw - 82, ry + 1, 18, 16, "✎", b -> this.minecraft.gui.setScreen(new WaypointEditScreen(this, p))));
			addRenderableWidget(new FlatButton(cx0 + cw - 62, ry + 1, 38, 16, () -> Component.literal(p.visible ? "An" : "Aus")
					.withStyle(st -> st.withColor(p.visible ? 0x55FF55 : 0xFF5555)), b -> { p.visible = !p.visible; cfg().save(); }));
			addRenderableWidget(new FlatButton(cx0 + cw - 20, ry + 1, 18, 16, "✕", b -> {
				cfg().waypoints.remove(p);
				cfg().save();
				rebuildWidgets();
			}));
			ry += 20;
		}
	}


	private void initWaypointStyle() {
		section("WAYPOINTS IN DER WELT");
		int tw = (cw - 8) / 3;
		addRenderableWidget(new FlatToggle(cx0, rowY, tw, 16, "Block-Rahmen", () -> cfg().waypointBox, b -> { cfg().waypointBox = !cfg().waypointBox; cfg().save(); }));
		addRenderableWidget(new FlatToggle(cx0 + tw + 4, rowY, tw, 16, "Leuchtstrahl", () -> cfg().waypointBeam, b -> { cfg().waypointBeam = !cfg().waypointBeam; cfg().save(); }));
		addRenderableWidget(new FlatToggle(cx0 + 2 * (tw + 4), rowY, tw, 16, "Name", () -> cfg().waypointLabel, b -> { cfg().waypointLabel = !cfg().waypointLabel; cfg().save(); }));
		rowY += 19;
		addRenderableWidget(new FlatToggle(cx0, rowY, tw, 16, "Hintergrund", () -> cfg().waypointLabelBg, b -> { cfg().waypointLabelBg = !cfg().waypointLabelBg; cfg().save(); }));
		addRenderableWidget(new FlatToggle(cx0 + tw + 4, rowY, tw, 16, "Entfernung", () -> cfg().waypointShowDistance, b -> { cfg().waypointShowDistance = !cfg().waypointShowDistance; cfg().save(); }));
		addRenderableWidget(new FlatToggle(cx0 + 2 * (tw + 4), rowY, tw, 16, "Textfarbe = Kiste", () -> cfg().waypointTextColor < 0,
				b -> { cfg().waypointTextColor = cfg().waypointTextColor < 0 ? 0xFFFFFF : -1; cfg().save(); rebuildWidgets(); }));
		rowY += 19;
		rowSlider("Schriftgröße", 50, 400, cfg().waypointTextScale, v -> cfg().waypointTextScale = v, " %");
		if (cfg().waypointTextColor >= 0) rowColors("Textfarbe", () -> cfg().waypointTextColor, c -> cfg().waypointTextColor = c);
		rowColors("Farbe neuer Waypoints", () -> cfg().waypointDefaultColor, c -> cfg().waypointDefaultColor = c);
		rowButton("Alle Waypoints hier", "auf diese Farbe setzen", () -> {
			for (var p : de.blazetracker.Waypoints.current()) p.color = cfg().waypointDefaultColor;
			cfg().save();
		});
		info("Nur Strahl ohne Rahmen: „Block-Rahmen“ aus, „Leuchtstrahl“ an. Name, Namensschild und Farbe einzelner Kisten: ✎ in der Liste "
				+ "oder im Spiel schleichen + G an der Kiste. Steht dort eine Kiste/Enderkiste, leuchtet der Strahl grün.");
	}

	private void drawWaypoints(GuiGraphicsExtractor g) {
		var list = de.blazetracker.Waypoints.current();
		if (list.isEmpty()) {
			String k = BlazeTrackerClient.waypointKey.getTranslatedKeyMessage().getString();
			emptyState(g, wpListTop, "Kiste anschauen und [" + k + "] drücken");
			return;
		}
		int rows = listRows(wpListTop);
		int ry = wpListTop;
		for (int i = listScroll; i < Math.min(list.size(), listScroll + rows); i++) {
			BlazeConfig.Waypoint p = list.get(i);
			double d = de.blazetracker.Waypoints.distance(this.minecraft, p);
			String info = (d >= 0 ? Math.round(d) + "m" : "");
			// gerade ausgeblendet: Restzeit statt Entfernung, z. B. „weg 0:42“ in Orange (die Spalte ist schmal)
			int hs = de.blazetracker.Waypoints.hiddenSeconds(p);
			if (hs > 0) info = "weg " + de.blazetracker.WaypointHide.clock(hs);
			else if (de.blazetracker.Waypoints.hasChest(p)) info = "✔ " + info;
			int ri = de.blazetracker.WaypointRoute.route().indexOf(p);
			if (cfg().waypointRoute && ri >= 0) info = "#" + (ri + 1) + (p == de.blazetracker.WaypointRoute.target() ? " ▶" : "") + "  " + info;
			g.text(this.font, this.font.plainSubstrByWidth(info, cw - 124 - 125 - 2), cx0 + 125, ry + 5,
					hs > 0 ? 0xFFFFAA00 : de.blazetracker.Waypoints.hasChest(p) ? 0xFF55FF55 : UiDraw.TEXT_DIM, false);
			ry += 20;
		}
		// Fußzeile der Liste: Anzahl (bzw. sichtbarer Ausschnitt) und Taste
		int total = list.size();
		String foot = (total > rows ? (listScroll + 1) + "–" + Math.min(total, listScroll + rows) + " von " + total + " · Mausrad"
				: total + (total == 1 ? " Waypoint hier" : " Waypoints hier")) + " · Taste [" + wpKeyLabel + "]";
		g.text(this.font, this.font.plainSubstrByWidth(foot, cw), cx0, bot() - 21, UiDraw.TEXT_DIM, false);
	}

	// ================================================================== Skins

	private int skinListTop;

	private static String itemLabel(String item) {
		Identifier id = Identifier.tryParse("minecraft:" + item);
		if (id != null && BuiltInRegistries.ITEM.containsKey(id)) return new ItemStack(BuiltInRegistries.ITEM.getValue(id)).getHoverName().getString();
		return item;
	}

	private void initSkins() {
		de.blazetracker.UserPack.ensureFolders();
		int bw = (cw - 4) / 2;
		addRenderableWidget(new FlatButton(cx0, rowY, bw, 16, "Skin-Ordner öffnen", b ->
				com.mojang.blaze3d.Blaze3D.openPath(de.blazetracker.UserPack.root().resolve("skins"))));
		addRenderableWidget(new FlatButton(cx0 + bw + 4, rowY, bw, 16, "Skins neu laden", b -> {
			de.blazetracker.UserPack.rebuildAndReload(this.minecraft);
		}).primary());
		rowY += 20;
		EditBox add = field(cx0, rowY, cw - 60, "", 40);
		add.setHint(Component.literal("Item hinzufügen, z. B. diamond_axe").withStyle(st -> st.withColor(0x6A707C)));
		addRenderableWidget(new FlatButton(cx0 + cw - 56, rowY, 56, 16, "+ Item", b -> {
			String v = add.getValue().trim().toLowerCase(java.util.Locale.ROOT).replace("minecraft:", "");
			if (!v.isEmpty() && !cfg().skinItems.contains(v)) { cfg().skinItems.add(v); cfg().save(); de.blazetracker.UserPack.ensureFolders(); }
			rebuildWidgets();
		}));
		rowY += 22;
		skinListTop = rowY;
		var items = cfg().skinItems;
		int rows = listRows(skinListTop);
		listScroll = Math.clamp(listScroll, 0, Math.max(0, items.size() - rows));
		listMax = Math.max(0, items.size() - rows);
		int ry = skinListTop;
		for (int i = listScroll; i < Math.min(items.size(), listScroll + rows); i++) {
			String item = items.get(i);
			// ✦ = nur glitzern wie verzaubert (rein optisch, keine echte Verzauberung)
			addRenderableWidget(new FlatButton(cx0 + cw - 168, ry + 1, 16, 16, () -> Component.literal("✦")
					.withStyle(st -> st.withColor(de.blazetracker.UserPack.glintOn(item) ? 0xD58CFF : 0x6A707C)),
					b -> de.blazetracker.UserPack.toggleGlint(item)).selected(() -> de.blazetracker.UserPack.glintOn(item)));
			addRenderableWidget(new FlatButton(cx0 + cw - 150, ry + 1, 16, 16, "‹", b -> stepSkin(item, -1)));
			addRenderableWidget(new FlatButton(cx0 + cw - 58, ry + 1, 16, 16, "›", b -> stepSkin(item, 1)));
			addRenderableWidget(new FlatButton(cx0 + cw - 40, ry + 1, 20, 16, "📁", b -> {
				de.blazetracker.UserPack.ensureFolders();
				com.mojang.blaze3d.Blaze3D.openPath(de.blazetracker.UserPack.skinDir(item));
			}));
			addRenderableWidget(new FlatButton(cx0 + cw - 18, ry + 1, 18, 16, "✕", b -> {
				cfg().skinItems.remove(item);
				cfg().skinSelected.remove(item);
				cfg().skinGlint.remove(item);
				cfg().save();
				de.blazetracker.UserPack.invalidate();
				rebuildWidgets();
			}));
			ry += 20;
		}
	}

	private void stepSkin(String item, int dir) {
		var l = de.blazetracker.UserPack.skins(item);
		if (l.isEmpty()) return;
		String cur = cfg().skinSelected.getOrDefault(item, "");
		int idx = l.indexOf(cur);                 // -1 = aus
		int n = l.size() + 1;
		int next = Math.floorMod(idx + 1 + dir, n) - 1;
		de.blazetracker.UserPack.select(item, next < 0 ? "" : l.get(next));
	}

	private void drawSkins(GuiGraphicsExtractor g, int mx, int my) {
		var items = cfg().skinItems;
		if (items.isEmpty()) { emptyState(g, skinListTop, "Noch keine Items – oben eins hinzufügen"); return; }
		int rows = listRows(skinListTop);
		int ry = skinListTop;
		for (int i = listScroll; i < Math.min(items.size(), listScroll + rows); i++) {
			String item = items.get(i);
			int gx = cx0 + cw - 168;
			if (mx >= gx && mx < gx + 16 && my >= ry + 1 && my < ry + 17)
				g.setTooltipForNextFrame(this.font, java.util.List.of(
						Component.literal("Glitzern wie verzaubert").getVisualOrderText(),
						Component.literal(de.blazetracker.UserPack.glintOn(item) ? "An – Klick schaltet aus" : "Aus – Klick schaltet an")
								.withStyle(st -> st.withColor(0xA0A8B4)).getVisualOrderText(),
						Component.literal("Nur Optik: keine echte Verzauberung").withStyle(st -> st.withColor(0xA0A8B4)).getVisualOrderText()), mx, my);
			UiDraw.round(g, cx0, ry, cw - 170, 18, 0x14FFFFFF);
			Identifier id = Identifier.tryParse("minecraft:" + item);
			if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
				ItemStack st = new ItemStack(BuiltInRegistries.ITEM.getValue(id));
				g.item(de.blazetracker.TextureOverrides.apply(st), cx0 + 1, ry + 1);
			}
			String lbl = this.font.plainSubstrByWidth(itemLabel(item), cw - 170 - 26);
			g.text(this.font, lbl, cx0 + 21, ry + 5, UiDraw.TEXT, false);
			var l = de.blazetracker.UserPack.skins(item);
			String cur = cfg().skinSelected.getOrDefault(item, "");
			String shown = l.isEmpty() ? "keine Skins" : de.blazetracker.UserPack.skinLabel(cur);
			shown = this.font.plainSubstrByWidth(shown, 70);
			g.centeredText(this.font, Component.literal(shown), cx0 + cw - 100, ry + 5, l.isEmpty() ? UiDraw.TEXT_DIM : (cur.isEmpty() ? UiDraw.TEXT : 0xFF55FFFF));
			ry += 20;
		}
		scrollHint(g, items.size(), rows);
		String k = BlazeTrackerClient.skinKey.getTranslatedKeyMessage().getString();
		g.text(this.font, "PNG-Dateien in den Item-Ordner → „Skins neu laden“ · [" + k + "] wechselt in der Hand",
				cx0, bot() - 21 - (items.size() > rows ? 10 : 0), UiDraw.TEXT_DIM, false);
	}


	// ---------------------------------------------------------------- Item-Katalog

	private static String catalogCat = "ALL";
	private static String catalogRarity = "ALL";
	private List<de.blazetracker.WikiData.WikiItem> catalogFiltered;
	private static final int CELL = 20;

	// ---- Detailansicht
	private static String detailId;
	private static final java.util.ArrayDeque<String> HISTORY = new java.util.ArrayDeque<>();
	private int detailScroll;

	private void openDetail(String id) {
		if (id == null || de.blazetracker.WikiData.item(id) == null) return;
		if (detailId != null) HISTORY.push(detailId);
		detailId = id;
		detailScroll = 0;
		rebuildWidgets();
	}

	private void initCatalog() {
		catalogFiltered = null;
		if (detailId != null) {
			addRenderableWidget(new FlatButton(cx0, cy0, 70, 15, "‹ Zurück", b -> {
				detailId = HISTORY.isEmpty() ? null : HISTORY.pop();
				detailScroll = 0;
				rebuildWidgets();
			}));
			addRenderableWidget(new FlatButton(cx0 + 74, cy0, 70, 15, "Zur Liste", b -> {
				detailId = null;
				HISTORY.clear();
				rebuildWidgets();
			}));
			return;
		}
		int perRow = 5, chipW = (cw - 3 * (perRow - 1)) / perRow;
		int i = 0;
		for (var en : de.blazetracker.WikiData.ITEM_CATEGORIES.entrySet()) {
			String key = en.getKey();
			int bx = cx0 + (i % perRow) * (chipW + 3), by = cy0 + (i / perRow) * 17;
			addRenderableWidget(new FlatButton(bx, by, chipW, 15, en.getValue(),
					b -> { catalogCat = key; listScroll = 0; catalogFiltered = null; }).selected(() -> catalogCat.equals(key)));
			i++;
		}
		int ry = cy0 + 2 * 17 + 2;
		addRenderableWidget(new FlatButton(cx0, ry, 120, 16, () -> {
			if (catalogRarity.equals("ALL")) return Component.literal("Seltenheit: Alle ›");
			var r = de.blazetracker.WikiData.RARITIES.get(catalogRarity);
			return Component.literal("").append(r.labelComponent()).append(Component.literal("  ›").withStyle(st -> st.withColor(0xFFFFFF)));
		}, b -> {
			List<String> keys = new ArrayList<>();
			keys.add("ALL");
			keys.addAll(de.blazetracker.WikiData.RARITIES.keySet());
			catalogRarity = keys.get((keys.indexOf(catalogRarity) + 1) % keys.size());
			listScroll = 0;
			catalogFiltered = null;
		}));
		textAt(query.isBlank() ? "Suchen: Feld oben (Strg+F)" : "Suche: „" + query.strip() + "“", cx0 + 128, ry + 4, UiDraw.TEXT_DIM, cw - 132);
	}

	private List<de.blazetracker.WikiData.WikiItem> catalog() {
		if (catalogFiltered == null) {
			String qn = query.toLowerCase(java.util.Locale.ROOT).trim();
			List<de.blazetracker.WikiData.WikiItem> l = new ArrayList<>();
			for (var w : de.blazetracker.WikiData.items()) {
				if (!catalogCat.equals("ALL") && !w.cat.equals(catalogCat)) continue;
				if (!catalogRarity.equals("ALL") && !w.rarity.equals(catalogRarity)) continue;
				if (!qn.isEmpty() && !w.search.contains(qn)) continue;
				l.add(w);
			}
			catalogFiltered = l;
		}
		return catalogFiltered;
	}

	private int catalogTop() {
		return cy0 + 2 * 17 + 22;
	}

	private int catalogCols() {
		return Math.max(1, cw / CELL);
	}

	private int catalogRows() {
		return Math.max(1, (bot() - 32 - catalogTop()) / CELL);
	}

	private void drawCatalog(GuiGraphicsExtractor g, int mx, int my) {
		if (detailId != null) { drawDetail(g, mx, my); return; }
		var list = catalog();
		int cols = catalogCols(), rows = catalogRows();
		int totalRows = (list.size() + cols - 1) / cols;
		listScroll = Math.clamp(listScroll, 0, Math.max(0, totalRows - rows));
		listMax = Math.max(0, totalRows - rows);
		int gx = cx0 + (cw - cols * CELL) / 2, gy = catalogTop();
		if (list.isEmpty()) { emptyState(g, gy, "Keine Items gefunden"); return; }
		de.blazetracker.WikiData.WikiItem hovered = null;
		for (int r = 0; r < rows; r++) {
			for (int c = 0; c < cols; c++) {
				int idx = (listScroll + r) * cols + c;
				if (idx >= list.size()) break;
				var w = list.get(idx);
				int x = gx + c * CELL, y = gy + r * CELL;
				boolean hover = mx >= x && mx < x + CELL - 1 && my >= y && my < y + CELL - 1;
				var rar = de.blazetracker.WikiData.RARITIES.get(w.rarity);
				UiDraw.round(g, x, y, CELL - 2, CELL - 2, hover ? 0x40FFFFFF : 0x18FFFFFF);
				g.fill(x + 2, y + CELL - 3, x + CELL - 4, y + CELL - 2, 0xFF000000 | (rar != null ? rar.color() : 0xFFFFFF));
				g.item(w.stack(), x + 1, y + 1);
				hit(x, y, CELL - 2, CELL - 2, () -> openDetail(w.id), null);
				if (hover) hovered = w;
			}
		}
		String info = Fmt.num(list.size()) + " Items";
		if (totalRows > rows) info += " · Mausrad · Zeile " + (listScroll + 1) + "/" + (totalRows - rows + 1);
		String ws = de.blazetracker.WikiUpdater.status();
		if (!ws.isEmpty()) info = ws;
		g.text(this.font, info, cx0, bot() - 21, UiDraw.TEXT_DIM, false);
		if (hovered != null) {
			var rar = de.blazetracker.WikiData.RARITIES.get(hovered.rarity);
			List<Component> tip = new ArrayList<>();
			tip.add(hovered.name);
			if (rar != null) tip.add(rar.labelComponent());
			tip.add(Component.literal(de.blazetracker.WikiData.ITEM_CATEGORIES.getOrDefault(hovered.cat, hovered.cat))
					.withStyle(st -> st.withColor(0xAAAAAA)));
			tip.add(Component.literal(hovered.id).withStyle(st -> st.withColor(0x555555)));
			tip.add(Component.literal("Klicken für Details").withStyle(st -> st.withColor(0x55FFFF)));
			g.setComponentTooltipForNextFrame(this.font, tip, mx, my);
		}
	}

	private List<Component> tooltipFor(String id) {
		var d = de.blazetracker.WikiData.detail(id);
		var w = de.blazetracker.WikiData.item(id);
		List<Component> tip = new ArrayList<>();
		if (d != null && !d.tip.isEmpty()) tip.addAll(d.tip);
		else if (w != null) {
			tip.add(w.name);
			var r = de.blazetracker.WikiData.RARITIES.get(w.rarity);
			if (r != null) tip.add(r.labelComponent());
		}
		tip.add(Component.literal("Klicken für Details").withStyle(st -> st.withColor(0x55FFFF)));
		return tip;
	}

	/** Hintergrund wie ein Minecraft-Tooltip (dunkel mit lila Rand). */
	private static void tooltipBox(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int bg = 0xF0100010;
		g.fill(x + 1, y, x + w - 1, y + h, bg);
		g.fill(x, y + 1, x + w, y + h - 1, bg);
		g.fillGradient(x + 1, y + 1, x + 2, y + h - 1, 0x505000FF, 0x5028007F);
		g.fillGradient(x + w - 2, y + 1, x + w - 1, y + h - 1, 0x505000FF, 0x5028007F);
		g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x505000FF);
		g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, 0x5028007F);
	}

	/** Slot im Minecraft-Inventar-Stil. */
	private static void slot(GuiGraphicsExtractor g, int x, int y) {
		g.fill(x, y, x + 18, y + 18, 0xFF8B8B8B);
		g.fill(x, y, x + 17, y + 1, 0xFF373737);
		g.fill(x, y, x + 1, y + 17, 0xFF373737);
		g.fill(x + 1, y + 17, x + 18, y + 18, 0xFFFFFFFF);
		g.fill(x + 17, y + 1, x + 18, y + 18, 0xFFFFFFFF);
	}

	private void drawDetail(GuiGraphicsExtractor g, int mx, int my) {
		var w = de.blazetracker.WikiData.item(detailId);
		if (w == null) { detailId = null; return; }
		var d = de.blazetracker.WikiData.detail(detailId);
		int clipTop = cy0 + 20, clipBot = bot() - 30;
		java.util.function.IntPredicate visible = yy -> yy >= clipTop && yy < clipBot;
		boolean mouseIn = mx >= cx0 && mx < cx0 + cw && my >= clipTop && my < clipBot;
		List<Component> tip = null;

		g.enableScissor(cx0 - 2, clipTop, cx0 + cw + 2, clipBot);
		int y0 = clipTop + 2 - detailScroll, y = y0;

		// Kopf: großes Icon, Name, Seltenheit, Kategorie
		g.pose().pushMatrix();
		g.pose().translate(cx0, y);
		g.pose().scale(2f, 2f);
		g.item(w.stack(), 0, 0);
		g.pose().popMatrix();
		g.text(this.font, w.name, cx0 + 38, y + 2, 0xFFFFFFFF, true);
		var rar = de.blazetracker.WikiData.RARITIES.get(w.rarity);
		if (rar != null) g.text(this.font, rar.labelComponent(), cx0 + 38, y + 13, 0xFFFFFFFF, true);
		g.text(this.font, de.blazetracker.WikiData.ITEM_CATEGORIES.getOrDefault(w.cat, w.cat) + " · " + w.id,
				cx0 + 38, y + 24, 0xFF6A707C, false);
		y += 40;

		int lw = Math.min(172, cw / 2 - 4), rx = cx0 + lw + 10, rw = cw - lw - 10;

		// Links: Tooltip wie im Spiel
		int ly = y;
		if (d != null && !d.tip.isEmpty()) {
			List<FormattedCharSequence> lines = new ArrayList<>();
			for (Component c : d.tip) {
				if (c.getString().isEmpty()) lines.add(FormattedCharSequence.EMPTY);
				else lines.addAll(this.font.split(c, lw - 10));
			}
			int bh = lines.size() * 10 + 7;
			tooltipBox(g, cx0, ly, lw, bh);
			int ty = ly + 4;
			for (var l : lines) { g.text(this.font, l, cx0 + 5, ty, 0xFFFFFFFF, true); ty += 10; }
			ly += bh + 6;
		} else {
			g.text(this.font, "Keine Details im Wiki", cx0, ly, UiDraw.TEXT_DIM, false);
			ly += 14;
		}

		// Rechts: Fundorte + Verwendung
		int ry = y;
		g.text(this.font, "FUNDORTE", rx, ry, UiDraw.accent(), false);
		ry += 12;
		if (d == null || d.locations.isEmpty()) {
			g.text(this.font, "Aktuell nirgends zu finden.", rx, ry, UiDraw.TEXT_DIM, false);
			ry += 10;
		} else {
			for (String loc : d.locations) {
				for (var l : this.font.split(Component.literal("• " + loc), rw)) {
					g.text(this.font, l, rx, ry, UiDraw.TEXT, false);
					ry += 10;
				}
			}
		}
		if (d != null && !d.usedFor.isEmpty()) {
			ry += 8;
			g.text(this.font, "WIRD GEBRAUCHT FÜR", rx, ry, UiDraw.accent(), false);
			ry += 12;
			int ix = rx;
			for (String uid : d.usedFor) {
				var u = de.blazetracker.WikiData.item(uid);
				if (u == null) continue;
				if (ix + 18 > rx + rw) { ix = rx; ry += 19; }
				slot(g, ix, ry);
				g.item(u.stack(), ix + 1, ry + 1);
				if (visible.test(ry) && visible.test(ry + 17)) hit(ix, ry, 18, 18, () -> openDetail(uid), null);
				if (mouseIn && mx >= ix && mx < ix + 18 && my >= ry && my < ry + 18) tip = tooltipFor(uid);
				ix += 19;
			}
			ry += 20;
		}
		y = Math.max(ly, ry) + 6;

		// Rezepte: Raster wie die Spezialwerkbank + „Du brauchst insgesamt“
		if (d != null) {
			for (var r : d.recipes) {
				g.text(this.font, r.title, cx0, y, 0xFFFFFFFF, true);
				y += 13;
				int cols = 9, rows = (r.cells.length + cols - 1) / cols, cs = 18;
				if (rows > 0) UiDraw.round(g, cx0 - 3, y - 3, cols * cs + 6, rows * cs + 6, 0xFFC6C6C6);
				for (int i = 0; i < r.cells.length; i++) {
					int x = cx0 + (i % cols) * cs, yy = y + (i / cols) * cs;
					slot(g, x, yy);
					var c = r.cells[i];
					if (c == null) continue;
					g.item(c.stack(), x + 1, yy + 1);
					if (c.amount > 1) g.itemDecorations(this.font, c.stack(), x + 1, yy + 1, String.valueOf(c.amount));
					if (!c.deco && c.id != null) {
						if (visible.test(yy) && visible.test(yy + 17)) hit(x, yy, 18, 18, () -> openDetail(c.id), null);
						if (mouseIn && mx >= x && mx < x + 18 && my >= yy && my < yy + 18) tip = tooltipFor(c.id);
					}
				}
				int nx = cx0 + cols * cs + 12, ny = y;
				boolean below = nx + 90 > cx0 + cw;
				if (below) { nx = cx0; ny = y + rows * cs + 8; }
				g.text(this.font, "DU BRAUCHST INSGESAMT:", nx, ny, UiDraw.accent(), false);
				ny += 12;
				for (int k = 0; k < r.needIds.size(); k++) {
					String nid = r.needIds.get(k);
					var ni = de.blazetracker.WikiData.item(nid);
					int rowW = cx0 + cw - nx;
					boolean hov = mouseIn && mx >= nx && mx < nx + rowW && my >= ny && my < ny + 18;
					UiDraw.round(g, nx, ny, rowW, 18, hov ? 0x30FFFFFF : 0x14FFFFFF);
					if (ni != null) g.item(ni.stack(), nx + 1, ny + 1);
					Component line = Component.literal(Fmt.num(r.needQty.get(k)) + "× ").withStyle(st -> st.withColor(0xFFFFFF))
							.append(ni != null ? ni.name : Component.literal(nid));
					g.text(this.font, line, nx + 21, ny + 5, 0xFFFFFFFF, true);
					if (visible.test(ny) && visible.test(ny + 17)) hit(nx, ny, rowW, 18, () -> openDetail(nid), null);
					if (hov) tip = tooltipFor(nid);
					ny += 20;
				}
				for (String info : r.info) {
					g.text(this.font, info, nx, ny + 2, UiDraw.TEXT_DIM, false);
					ny += 11;
				}
				y = Math.max(y + rows * cs, ny) + 12;
			}
		}

		int contentH = y - y0;
		g.disableScissor();
		int view = clipBot - clipTop;
		int maxScroll = Math.max(0, contentH - view);
		if (detailScroll > maxScroll) detailScroll = maxScroll;
		detailMax = maxScroll;
		if (maxScroll > 0) {
			int barH = Math.max(12, view * view / contentH);
			int barY = clipTop + (view - barH) * detailScroll / maxScroll;
			g.fill(cx0 + cw + 3, clipTop, cx0 + cw + 5, clipBot, 0x20FFFFFF);
			g.fill(cx0 + cw + 3, barY, cx0 + cw + 5, barY + barH, UiDraw.accent());
			g.text(this.font, "Mausrad zum Scrollen", cx0, bot() - 21, UiDraw.TEXT_DIM, false);
		}
		if (tip != null) g.setComponentTooltipForNextFrame(this.font, tip, mx, my);
	}


	// ---------------------------------------------------------------- Helfer

	private int getColor(ColorTarget t) {
		BlazeConfig.Style s = cfg().style;
		return switch (t) {
			case TEXT -> s.labelColor;
			case VALUE -> s.valueColor;
			case BG -> s.bgColor;
			case BORDER -> s.borderColor;
			case MENU -> s.accentColor;
		};
	}

	private void setColor(ColorTarget t, int c) {
		BlazeConfig.Style s = cfg().style;
		switch (t) {
			case TEXT -> s.labelColor = c;
			case VALUE -> s.valueColor = c;
			case BG -> s.bgColor = c;
			case BORDER -> s.borderColor = c;
			case MENU -> s.accentColor = c;
		}
	}

	private static Integer parse(String s) {
		try {
			int v = Integer.parseInt(s.trim().replace(".", "").replace("$", ""));
			return v >= 0 ? v : null;
		} catch (NumberFormatException e) {
			return null;
		}
	}


	private void label(GuiGraphicsExtractor g, String s, int x, int y) {
		g.text(this.font, s, x, y, UiDraw.TEXT_DIM, false);
	}

	private void drawStyle(GuiGraphicsExtractor g) {
		int x = cx0, y = cy0;
		// Vorschau mit „Spielwelt“-Verlauf
		g.fillGradient(x + 1, y + 1, x + cw - 1, y + 39, 0xFF3C5A78, 0xFF2D4A2A);
		g.text(this.font, "VORSCHAU", x + cw - 8 - this.font.width("VORSCHAU"), y + 5, 0x90FFFFFF, false);
		// Beispiel-Anzeige klein in die Vorschau (nur gemeinsames Aussehen)
		de.blazetracker.HudBox ex = de.blazetracker.KitHud.INSTANCE;
		ex.drawAt(g, this.minecraft, x + 6, y + 6, 1.0f, false);
		int[] s1 = ex.unscaledSize(this.minecraft);
		InventoryValueBox.INSTANCE.drawAt(g, this.minecraft, x + 14 + s1[0], y + 6, 1.0f, false);

		int fy = y + 46 + 46;
		label(g, "Hex", x + 8, fy + 59);
		UiDraw.round(g, x + 96, fy + 56, 14, 14, 0xFFFFFFFF);
		g.fill(x + 97, fy + 57, x + 109, fy + 69, UiDraw.opaque(getColor(colorTarget)));
	}

	private void drawLockWarning(GuiGraphicsExtractor g, int x, int y) {
		String lk = BlazeTrackerClient.lockKey.getTranslatedKeyMessage().getString();
		var conflicts = de.blazetracker.ItemLock.keyConflicts(this.minecraft);
		var lockMods = de.blazetracker.ItemLock.otherLockMods();
		if (conflicts.isEmpty() && lockMods.isEmpty()) {
			String hint = "[" + lk + "] sperrt Slot";
			g.text(this.font, hint, x + cw - 8 - this.font.width(hint), y + 6, UiDraw.TEXT_DIM, false);
		} else {
			String warn = "⚠ zweite Slot-Sperre erkannt";
			int wx = x + cw - 8 - this.font.width(warn);
			g.text(this.font, warn, wx, y + 6, 0xFFFFAA00, false);
			if (mouseXLast >= wx && mouseXLast < x + cw && mouseYLast >= y + 4 && mouseYLast < y + 16) {
				List<Component> tip = new ArrayList<>();
				tip.add(Component.literal("Das Schloss oben links kommt nicht von Lenzo QOL").withStyle(st -> st.withColor(0xFFAA00)));
				for (String m : lockMods) tip.add(Component.literal("Mod mit eigener Slot-Sperre: " + m).withStyle(st -> st.withColor(0xFFFF55)));
				for (String c : conflicts) tip.add(Component.literal("[" + lk + "] auch belegt mit: " + c).withStyle(st -> st.withColor(0xFFFF55)));
				tip.add(Component.literal("Dort die Slot-Sperre ausschalten bzw. die Taste ändern.").withStyle(st -> st.withColor(0xAAAAAA)));
				g.setComponentTooltipForNextFrame(this.font, tip, mouseXLast, mouseYLast);
			}
		}
	}

	private void drawTextures(GuiGraphicsExtractor g) {
		int x = cx0, y = cy0;
		String k = BlazeTrackerClient.textureKey.getTranslatedKeyMessage().getString();
		g.textWithWordWrap(this.font, Component.literal("Im Inventar über ein Item fahren und [" + k
				+ "] drücken, um seine Server-Textur aus- oder anzuschalten. Ohne Inventar: Item in der Hand."),
				x + 8, y + 7, cw - 16, UiDraw.TEXT_DIM, false);

		List<BlazeConfig.TextureEntry> list = cfg().vanillaTextures;
		int listTop = y + 40;
		if (list.isEmpty()) {
			emptyState(g, listTop, "Noch keine Server-Texturen ausgeschaltet");
			return;
		}
		int rows = listRows(listTop);
		int ry = listTop;
		for (int i = listScroll; i < Math.min(list.size(), listScroll + rows); i++) {
			BlazeConfig.TextureEntry e = list.get(i);
			UiDraw.round(g, x, ry, cw, 18, 0x14FFFFFF);
			Identifier id = Identifier.tryParse(e.item);
			if (id != null && BuiltInRegistries.ITEM.containsKey(id)) g.item(new ItemStack(BuiltInRegistries.ITEM.getValue(id)), x + 1, ry + 1);
			g.text(this.font, e.name, x + 22, ry + 5, UiDraw.TEXT, false);
			ry += 20;
		}
		scrollHint(g, list.size(), rows);
	}

	private void drawBlocks(GuiGraphicsExtractor g) {
		int x = cx0, y = cy0;
		int listTop = y + 86;
		List<BlazeConfig.BlockPrice> list = cfg().blockPrices;
		if (list.isEmpty()) {
			emptyState(g, listTop, "Noch keine Blöcke – oben ID und Preis eintragen");
			return;
		}
		int rows = listRows(listTop);
		int ry = listTop;
		for (int i = listScroll; i < Math.min(list.size(), listScroll + rows); i++) {
			BlazeConfig.BlockPrice bp = list.get(i);
			UiDraw.round(g, x, ry, cw, 18, 0x14FFFFFF);
			Block b = BlockHighlighter.resolve(bp.block);
			if (b != null) g.item(new ItemStack(b.asItem()), x + 1, ry + 1);
			String name = bp.block.replace("minecraft:", "");
			g.text(this.font, name, x + 22, ry + 5, b == null ? 0xFFFF5555 : UiDraw.TEXT, false);
			g.text(this.font, "$", x + cw - 4 - 18 - 4 - 40 - 4 - 46 - 4 - 56 - 8, ry + 5, 0xFF55FF55, false);
			ry += 20;
		}
		scrollHint(g, list.size(), rows);
		if (cfg().blockHighlight) {
			String s = BlockHighlighter.count() + " Blöcke in der Nähe";
			g.text(this.font, s, x + cw - 8 - this.font.width(s), y + 6, 0xFF55FF55, false);
		}
	}

	private void emptyState(GuiGraphicsExtractor g, int y, String text) {
		UiDraw.round(g, cx0, y, cw, 36, 0x10FFFFFF);
		g.centeredText(this.font, Component.literal(text), cx0 + cw / 2, y + 14, UiDraw.TEXT_DIM);
	}

	private void scrollHint(GuiGraphicsExtractor g, int total, int rows) {
		if (total <= rows) return;
		String s = (listScroll + 1) + "–" + Math.min(total, listScroll + rows) + " von " + total + " · Mausrad";
		g.text(this.font, s, cx0 + (page == Tab.TEXTURES ? 96 : 0), bot() - 21, UiDraw.TEXT_DIM, false);
	}

	// ================================================================== QoL › Discord (3.3)

	/** Inhalt von „Zeile prüfen“ (nur im Speicher). */
	private static String discordCheckDraft = "";
	private static boolean webhookMasked = true;
	private de.blazetracker.ui.PasswordBox webhookBox;
	private int discordStatusY = -1, discordTestY = -1, discordCheckY = -1, discordHistoryY = -1, discordHistoryShown = -1;
	private int remindStatusY = -1;

	private de.blazetracker.discord.DiscordSettings dcfg() {
		return de.blazetracker.discord.DiscordAlerts.settings();
	}

	private void initDiscordAlert() {
		var d = dcfg();
		section("DISCORD-BOOSTER-MELDUNG");
		addRenderableWidget(new FlatToggle(cx0, rowY, cw, 16, "Booster-Meldung an", () -> dcfg().enabled, b -> {
			var s = dcfg();
			if (!s.enabled && de.blazetracker.discord.BoosterAlert.normalizeUrl(s.webhookUrl) == null) {
				toast("Erst eine gültige Webhook-URL einfügen", UiDraw.RED);
				return;
			}
			s.enabled = !s.enabled;
			de.blazetracker.discord.DiscordAlerts.save();
		}));
		rowY += 19;

		section("WEBHOOK-URL");
		if (webhookBox != null) webhookMasked = webhookBox.masked();
		var box = new de.blazetracker.ui.PasswordBox(this.font, cx0 + 5, rowY + 4, cw - 10 - 20, 10, "Webhook-URL");
		box.setBordered(false);
		box.setMaxLength(200);
		box.setTextColor(UiDraw.TEXT);
		box.setValue(d.webhookUrl);
		box.setMasked(webhookMasked);
		box.setMaskedDisplay(de.blazetracker.discord.BoosterAlert::mask);
		box.setHint(Component.literal("https://discord.com/api/webhooks/… einfügen (Strg+V)").withStyle(st -> st.withColor(0x6A707C)));
		box.setResponder(de.blazetracker.discord.DiscordAlerts::setUrl);
		fields.add(new Object[]{box, new int[]{cx0, rowY, cw - 20, 16}});
		addRenderableWidget(box);
		addRenderableWidget(new de.blazetracker.ui.EyeButton(cx0 + cw - 18, rowY, box));
		webhookBox = box;
		rowY += 19;
		discordStatusY = rowY;
		rowY += 13;
		int bw = (cw - 8) / 3;
		addRenderableWidget(new FlatButton(cx0, rowY, bw, 16, "Einfügen", b -> {
			String clip = this.minecraft.keyboardHandler.getClipboard();
			de.blazetracker.discord.DiscordAlerts.setUrl(clip == null ? "" : clip.strip());
			if (webhookBox != null) webhookBox.setValue(dcfg().webhookUrl);
			boolean ok = de.blazetracker.discord.BoosterAlert.normalizeUrl(dcfg().webhookUrl) != null;
			toast(ok ? "Webhook-URL eingefügt" : "Keine Discord-Webhook-URL in der Zwischenablage", ok ? UiDraw.GREEN : UiDraw.RED);
		}));
		addRenderableWidget(confirmButton(cx0 + bw + 4, rowY, bw, "Löschen", "discord:clear", () -> {
			de.blazetracker.discord.DiscordAlerts.setUrl("");
			if (webhookBox != null) webhookBox.setValue("");
			toast("Webhook-URL gelöscht", UiDraw.GREEN);
		}));
		addRenderableWidget(new FlatButton(cx0 + 2 * (bw + 4), rowY, cw - 2 * (bw + 4), 16, "Test senden",
				b -> de.blazetracker.discord.DiscordAlerts.sendTest()).primary());
		rowY += 19;
		discordTestY = rowY;
		rowY += 13;

		section("BOOSTER-ARTEN");
		var kinds = de.blazetracker.discord.BoosterAlert.Kind.values();
		int hw = (cw - 4) / 2;
		for (int i = 0; i < kinds.length; i++) {
			var k = kinds[i];
			int x = i % 2 == 0 ? cx0 : cx0 + hw + 4;
			int w = i % 2 == 0 ? hw : cw - hw - 4;
			addRenderableWidget(new FlatToggle(x, rowY, w, 16, k.label, () -> dcfg().kindOn(k), b -> {
				dcfg().setKind(k, !dcfg().kindOn(k));
				de.blazetracker.discord.DiscordAlerts.save();
			}));
			if (i % 2 == 1 || i == kinds.length - 1) rowY += 19;
		}

		section("NACHRICHT");
		addRenderableWidget(new FlatToggle(cx0, rowY, hw, 16, "@everyone pingen", () -> dcfg().ping,
				b -> { dcfg().ping = !dcfg().ping; de.blazetracker.discord.DiscordAlerts.save(); }));
		addRenderableWidget(new FlatToggle(cx0 + hw + 4, rowY, cw - hw - 4, 16, "Wer aktiviert hat mitsenden", () -> dcfg().sendPlayer,
				b -> { dcfg().sendPlayer = !dcfg().sendPlayer; de.blazetracker.discord.DiscordAlerts.save(); }));
		rowY += 19;
		int sw = Math.min(cw / 2, Math.max(90, cw - this.font.width("Mindestabstand je Booster-Art") - 16));
		rowLabels.add(new Object[]{"Mindestabstand je Booster-Art", cx0 + 6, rowY + 4, cw - sw - 10});
		addRenderableWidget(new FlatSlider(cx0 + cw - sw, rowY, sw, 16, "", 0, 30, d.cooldownMinutes,
				v -> { dcfg().cooldownMinutes = v; de.blazetracker.discord.DiscordAlerts.save(); }).suffix(" Min"));
		rowY += 19;

		section("ZEILE PRÜFEN");
		EditBox check = field(cx0, rowY, cw, discordCheckDraft, 300);
		check.setHint(Component.literal("Chat-Zeile einfügen, z. B. „Booster » Name hat einen Doppel-XP Booster aktiviert!“")
				.withStyle(st -> st.withColor(0x6A707C)));
		check.setResponder(v -> discordCheckDraft = v);
		rowY += 19;
		discordCheckY = rowY;
		rowY += 24;

		section("VERLAUF");
		var hist = de.blazetracker.discord.DiscordAlerts.history();
		discordHistoryShown = hist.size();
		discordHistoryY = rowY;
		rowY += Math.max(1, hist.size()) * 11 + 6;
		info("Die Meldung kommt nur, solange du mit Lenzo QOL auf RandyMC online bist. Gelesen werden nur Server-Zeilen, die mit "
				+ "„Booster »“ beginnen – Spieler-Chat löst nie etwas aus. Absender in Discord: „Lenzo“.");
		info("Die Webhook-URL ist wie ein Passwort: Wer sie hat, kann in den Kanal schreiben. Sie liegt getrennt in "
				+ "config/lenzoqol/discord.json und kommt nie in Profile, Exporte oder Waypoint-Pakete.");
	}

	private void drawDiscordAlert(GuiGraphicsExtractor g) {
		var d = dcfg();
		if (discordStatusY >= 0) {
			String url = d.webhookUrl;
			boolean valid = de.blazetracker.discord.BoosterAlert.normalizeUrl(url) != null;
			String text;
			int col;
			if (url.isBlank()) {
				text = "Noch keine Webhook-URL – Discord-Kanal › Integrationen › Webhooks › URL kopieren";
				col = UiDraw.TEXT_DIM;
			} else if (!valid) {
				text = "✖ keine Discord-Webhook-URL";
				col = UiDraw.RED;
			} else if (d.invalid) {
				text = "✖ Webhook ungültig – bitte neu einfügen";
				col = UiDraw.RED;
			} else {
				text = "✔ gültige Discord-Webhook-URL";
				col = UiDraw.GREEN;
			}
			g.text(this.font, fit(text, cw - 8, false), cx0 + 4, discordStatusY + 1, col, false);
		}
		if (discordTestY >= 0) {
			String t = de.blazetracker.discord.DiscordAlerts.testStatus();
			String last = de.blazetracker.discord.DiscordAlerts.lastSent();
			if (!t.isEmpty()) {
				g.text(this.font, fit(t, cw - 8, false), cx0 + 4, discordTestY + 1,
						de.blazetracker.discord.DiscordAlerts.testOk() ? UiDraw.GREEN : UiDraw.RED, false);
			} else {
				g.text(this.font, fit(last.isEmpty() ? "Noch nichts gesendet" : last, cw - 8, false), cx0 + 4, discordTestY + 1,
						last.isEmpty() ? UiDraw.TEXT_DIM : UiDraw.GREEN, false);
			}
		}
		if (discordCheckY >= 0) {
			String r = de.blazetracker.discord.DiscordAlerts.check(discordCheckDraft);
			if (r.isEmpty()) r = "Hier steht, ob die Zeile erkannt würde. Es wird nichts gesendet.";
			int col = r.startsWith("✔") ? UiDraw.GREEN : r.startsWith("✖") ? UiDraw.RED : UiDraw.TEXT_DIM;
			List<String> parts = wrapWords(r, cw - 8);
			for (int i = 0; i < Math.min(2, parts.size()); i++) g.text(this.font, parts.get(i), cx0 + 4, discordCheckY + 1 + i * 10, col, false);
		}
		if (discordHistoryY >= 0) {
			var hist = de.blazetracker.discord.DiscordAlerts.history();
			int y = discordHistoryY + 1;
			if (hist.isEmpty()) g.text(this.font, "Noch keine Booster-Zeile erkannt", cx0 + 4, y, UiDraw.TEXT_DIM, false);
			for (int i = 0; i < Math.min(hist.size(), discordHistoryShown); i++) {
				var e = hist.get(i);
				String res = e.result;
				int rw = Math.min(cw / 2, this.font.width(res));
				int rc = e.ok ? UiDraw.GREEN : res.startsWith("Fehler") || res.startsWith("Kein") || res.startsWith("Zeit") ? UiDraw.RED
						: res.startsWith("übersprungen") ? UiDraw.GOLD : UiDraw.TEXT_DIM;
				g.text(this.font, e.time, cx0 + 4, y, UiDraw.TEXT_DIM, false);
				g.text(this.font, fit(e.kind, cw - rw - 48, false), cx0 + 36, y, UiDraw.TEXT, false);
				g.text(this.font, fit(res, rw, false), cx0 + cw - rw - 4, y, rc, false);
				y += 11;
			}
		}
	}

	private void initDiscordRemind() {
		section("DISCORD-LINK IM EIGENEN CHAT");
		rowToggle("Erinnerung an", () -> cfg().discordRemind, () -> cfg().discordRemind = !cfg().discordRemind);
		rowSlider("Alle", 5, 120, cfg().discordRemindMinutes, v -> cfg().discordRemindMinutes = v, " Min");
		remindStatusY = rowY;
		rowY += 13;
		rowLabels.add(new Object[]{"Link", cx0 + 6, rowY + 4, 60});
		EditBox link = field(cx0 + 70, rowY, cw - 70, cfg().discordRemindLink, 200);
		link.setResponder(v -> { cfg().discordRemindLink = v; cfg().save(); });
		rowY += 19;
		rowLabels.add(new Object[]{"Text", cx0 + 6, rowY + 4, 60});
		EditBox text = field(cx0 + 70, rowY, cw - 70, cfg().discordRemindText, 80);
		text.setResponder(v -> { cfg().discordRemindText = v; cfg().save(); });
		rowY += 19;
		int hw = (cw - 4) / 2;
		addRenderableWidget(new FlatToggle(cx0, rowY, hw, 16, "Nur auf RandyMC", () -> cfg().discordRemindOnlyRandy,
				b -> { cfg().discordRemindOnlyRandy = !cfg().discordRemindOnlyRandy; cfg().save(); }));
		addRenderableWidget(new FlatToggle(cx0 + hw + 4, rowY, cw - hw - 4, 16, "Ton dazu (leises Pling)", () -> cfg().discordRemindSound,
				b -> { cfg().discordRemindSound = !cfg().discordRemindSound; cfg().save(); }));
		rowY += 19;
		rowButton("Zeile jetzt im Chat zeigen (zum Testen)", "Jetzt anzeigen", () -> {
			boolean ok = de.blazetracker.discord.DiscordReminder.show(this.minecraft);
			toast(ok ? "Steht jetzt in deinem Chat (nur für dich)" : "Nur in einer Welt möglich", ok ? UiDraw.GREEN : UiDraw.RED);
		});
		info("Die Zeile erscheint nur in deinem eigenen Chat – sie wird nicht gesendet, niemand sonst sieht sie. "
				+ "Ein Klick auf den Link öffnet die übliche Minecraft-Frage „Link öffnen?“.");
		info("Gezählt wird die Spielzeit in einer Welt (nicht im Hauptmenü). Ist gerade eine Kiste oder ein Menü offen, "
				+ "wartet die Zeile, bis es zu ist (höchstens 5 Minuten). Nur https-Links sind erlaubt.");
	}

	private void drawDiscordRemind(GuiGraphicsExtractor g) {
		if (remindStatusY < 0) return;
		String t;
		if (!cfg().discordRemind) t = "Aus";
		else if (this.minecraft.player == null) t = "Läuft, sobald du in einer Welt bist";
		else t = "Nächste Zeile in etwa " + de.blazetracker.discord.DiscordReminder.minutesLeft() + " Min Spielzeit";
		g.text(this.font, fit(t, cw - 8, false), cx0 + 6, remindStatusY + 1, UiDraw.TEXT_DIM, false);
	}

	private int bookAnimStatusY = -1;

	private void initBookAnim() {
		var cfgv = cfg();
		section("BUCH-ANIMATION");
		rowToggle("Animation an", () -> cfg().bookAnim, () -> cfg().bookAnim = !cfg().bookAnim);
		int hw = (cw - 4) / 2;
		addRenderableWidget(new FlatButton(cx0, rowY, hw, 16, "▶ Vorschau", b -> de.blazetracker.anim.BookAnimation.preview()).primary());
		addRenderableWidget(new FlatButton(cx0 + hw + 4, rowY, cw - hw - 4, 16, "Ton testen",
				b -> de.blazetracker.anim.BookAnimation.playSound(this.minecraft, cfg().bookAnimSound, cfg().bookAnimVolume)));
		rowY += 19;
		bookAnimStatusY = rowY;
		rowY += 13;

		section("WELCHE BÜCHER");
		var books = de.blazetracker.anim.BookAnimation.ISLAND_BOOKS;
		for (int i = 0; i < books.size(); i++) {
			String name = books.get(i);
			int x = i % 2 == 0 ? cx0 : cx0 + hw + 4;
			int w = i % 2 == 0 ? hw : cw - hw - 4;
			addRenderableWidget(new FlatToggle(x, rowY, w, 16, name, () -> containsIgnoreCase(cfg().bookAnimBooks, name), b -> {
				List<String> l = cfg().bookAnimBooks;
				if (!l.removeIf(s -> s.equalsIgnoreCase(name))) l.add(name);
				cfg().save();
			}));
			if (i % 2 == 1 || i == books.size() - 1) rowY += 19;
		}
		int sw = Math.min(cw / 2, Math.max(90, cw - this.font.width("Ab Stufe") - 16));
		rowLabels.add(new Object[]{"Ab Stufe", cx0 + 6, rowY + 4, cw - sw - 10});
		addRenderableWidget(new FlatSlider(cx0 + cw - sw, rowY, sw, 16, "", 1, 10, cfgv.bookAnimMinLevel,
				v -> { cfg().bookAnimMinLevel = v; cfg().save(); }).format(v -> de.blazetracker.books.Roman.toRoman(v) + (v == 1 ? " (jede Stufe)" : "")));
		rowY += 19;

		section("TON");
		rowCycle("Ton", () -> de.blazetracker.anim.BookAnimation.soundLabel(cfg().bookAnimSound) + "  ›", () -> {
			List<String> keys = de.blazetracker.anim.BookAnimation.soundKeys();
			cfg().bookAnimSound = keys.get((keys.indexOf(cfg().bookAnimSound) + 1) % keys.size());
		});
		rowSlider("Lautstärke", 0, 100, cfgv.bookAnimVolume, v -> cfg().bookAnimVolume = v, " %");

		section("AUSSEHEN");
		sw = Math.min(cw / 2, Math.max(90, cw - this.font.width("Dauer") - 16));
		rowLabels.add(new Object[]{"Dauer", cx0 + 6, rowY + 4, cw - sw - 10});
		addRenderableWidget(new FlatSlider(cx0 + cw - sw, rowY, sw, 16, "", 20, 60, cfgv.bookAnimDuration,
				v -> { cfg().bookAnimDuration = v; cfg().save(); }).format(v -> (v / 10) + "," + (v % 10) + " s"));
		rowY += 19;
		rowSlider("Größe", 50, 150, cfgv.bookAnimSize, v -> cfg().bookAnimSize = v, " %");
		rowCycle("Menge der Items", () -> switch (cfg().bookAnimAmount) {
			case "FEW" -> "Wenig (15)";
			case "MANY" -> "Viel (64)";
			default -> "Normal (40)";
		}, () -> cfg().bookAnimAmount = switch (cfg().bookAnimAmount) {
			case "FEW" -> "NORMAL";
			case "NORMAL" -> "MANY";
			default -> "FEW";
		});
		addRenderableWidget(new FlatToggle(cx0, rowY, hw, 16, "Bildschirm abdunkeln", () -> cfg().bookAnimDim,
				b -> { cfg().bookAnimDim = !cfg().bookAnimDim; cfg().save(); }));
		addRenderableWidget(new FlatToggle(cx0 + hw + 4, rowY, cw - hw - 4, 16, "Auch außerhalb der Islands", () -> cfg().bookAnimAnywhere,
				b -> { cfg().bookAnimAnywhere = !cfg().bookAnimAnywhere; cfg().save(); }));
		rowY += 19;
		info("Bekommst du auf den Islands ein gewähltes Buch (z. B. aus der Belohnungskiste), kommt ein Bass-Drop, ein Buch "
				+ "ploppt auf und blättert, Gold, Diamanten und Smaragde fliegen heraus, darüber „+ II Löwenherz“ in der Farbe des Buchs.");
		info("Es zählt nur, was neu ins Inventar kommt: nicht in den ersten 3 s nach dem Join, nicht beim Umsortieren, nicht aus "
				+ "Enderkiste, Werkbank, Shop, Handel, Verkauf, Auktion oder Rucksack, und nicht, wenn du dasselbe Buch in der "
				+ "letzten Minute abgegeben hast. Mehrere Bücher laufen nacheinander (ab 3 wartenden je 2 s).");
		info("Rein optisch: Die Animation ist kein Menü, Klicks und Esc gehen normal an die Kiste. Mit F1 ist sie aus. Im "
				+ "Leistungsmodus höchstens 15 Items und keine Lichtstrahlen. Eigener Ton: bassdrop.ogg in config/lenzoqol/sounds/.");
	}

	private static boolean containsIgnoreCase(List<String> l, String s) {
		for (String x : l) if (x != null && x.equalsIgnoreCase(s)) return true;
		return false;
	}

	private void drawBookAnim(GuiGraphicsExtractor g) {
		if (bookAnimStatusY < 0) return;
		String t;
		int col = UiDraw.TEXT_DIM;
		if (!cfg().bookAnim) {
			t = "Aus";
		} else if (cfg().bookAnimBooks.isEmpty()) {
			t = "Kein Buch gewählt – es wird nichts ausgelöst";
			col = UiDraw.GOLD;
		} else {
			int n = de.blazetracker.anim.BookAnimation.startedCount();
			t = (cfg().bookAnimAnywhere ? "Überall aktiv" : "Aktiv auf den Islands") + " · " + String.join(", ", cfg().bookAnimBooks)
					+ " ab " + de.blazetracker.books.Roman.toRoman(cfg().bookAnimMinLevel)
					+ (n > 0 ? " · " + n + "× gezeigt" : "");
		}
		g.text(this.font, fit(t, cw - 8, false), cx0 + 6, bookAnimStatusY + 1, col, false);
	}

	// ================================================================== QoL › Inventar › Buch-Stufe (3.2)

	private int bookLevelPreviewY = -1;
	private static List<ItemStack> bookPreview;

	private void initBookLevel() {
		section("RÖMISCHE ZAHL IM SLOT");
		rowToggle("Stufe auf Verzauberungsbüchern zeigen", () -> cfg().bookLevelShow, () -> cfg().bookLevelShow = !cfg().bookLevelShow);
		rowToggle("In der Hotbar", () -> cfg().bookLevelHotbar, () -> cfg().bookLevelHotbar = !cfg().bookLevelHotbar);
		rowCycle("Farbe der Zahl", () -> de.blazetracker.books.BookColor.Mode.of(cfg().bookLevelColor).label,
				() -> cfg().bookLevelColor = de.blazetracker.books.BookColor.Mode.of(cfg().bookLevelColor).next().name());
		section("VORSCHAU");
		bookLevelPreviewY = rowY;
		rowY += 26;
		info("Unten rechts im Slot steht die höchste Stufe als römische Zahl. „Wie das Buch“: in der Farbe, in der die Verzauberung "
				+ "auf dem Buch steht (z. B. Löwenherz II in Gold → „II“ in Gold). Sehr dunkle Farben bekommen eine helle Kontur statt "
				+ "des Schattens. Ohne Farbe auf dem Buch gilt die Seltenheitsfarbe aus dem Wiki, sonst weiß.");
		info("Ein kleines „+“ heißt: mehrere Verzauberungen (Farbe der höchsten Stufe). Liegen mehrere Bücher im Slot, rückt die Zahl "
				+ "nach oben links, damit die Anzahl lesbar bleibt. Lange Zahlen wie VIII werden kleiner, damit sie in den Slot passen.");
	}

	/**
	 * Beispiel-Bücher wie vom Server: „Enchanted Book“, die Verzauberung als Lore-Zeile in einer Farbe
	 * (Gold, Lila, Aqua, Dunkelblau, Grün), Namen aus den Wiki-Daten. Das letzte Buch hat zwei Verzauberungen.
	 */
	private static List<ItemStack> previewBooks() {
		if (bookPreview != null) return bookPreview;
		List<WikiData.Enchant> picks = new ArrayList<>();
		Set<String> names = new HashSet<>();
		for (WikiData.EnchantCategory c : WikiData.enchants()) {
			for (WikiData.Enchant e : c.enchants) {
				if (picks.size() < 5 && e.name != null && !e.name.isBlank() && e.name.length() <= 20 && names.add(e.name)) picks.add(e);
				if (picks.size() >= 5) break;
			}
		}
		String[] roman = {"II", "III", "V", "VIII", "I"};
		int[] colors = {0xFFAA00, 0xAA00AA, 0x55FFFF, 0x0000AA, 0x55FF55};
		List<ItemStack> out = new ArrayList<>();
		for (int i = 0; i < picks.size(); i++) {
			ItemStack st = new ItemStack(Items.ENCHANTED_BOOK, i == 3 ? 3 : 1);
			int col = colors[i];
			List<Component> lore = new ArrayList<>();
			lore.add(Component.literal(picks.get(i).name + " " + roman[i]).withStyle(x -> x.withColor(col).withItalic(false)));
			if (i == 4 && picks.size() > 1) {
				lore.add(Component.literal(picks.get(0).name + " IV").withStyle(x -> x.withColor(colors[0]).withItalic(false)));
			}
			st.set(DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(lore));
			out.add(st);
		}
		bookPreview = out;
		return out;
	}

	private void drawBookLevel(GuiGraphicsExtractor g) {
		if (bookLevelPreviewY < 0) return;
		int x = cx0 + 6, y = bookLevelPreviewY + 3;
		List<ItemStack> books = previewBooks();
		if (books.isEmpty()) {
			g.text(this.font, "Keine Wiki-Daten – Vorschau nicht möglich", x, y + 5, UiDraw.TEXT_DIM, false);
			return;
		}
		for (ItemStack st : books) {
			g.fill(x - 1, y - 1, x + 17, y + 17, 0xFF373737);
			g.fill(x, y, x + 17, y + 17, 0xFFFFFFFF);
			g.fill(x, y, x + 16, y + 16, 0xFF8B8B8B);
			g.item(st, x, y);
			g.itemDecorations(this.font, st, x, y);
			x += 24;
		}
	}
	// ================================================================== Mining › Gem-Ziel (3.5)

	/** Entwurf im Preis-Feld (übersteht den Neuaufbau der Seite); null = Feld zeigt das gespeicherte Ziel. */
	private static String gemPriceDraft;
	private static long gemPriceAt;
	private static String gemQueueName = "", gemQueuePrice = "";
	private int gemPriceStatusY = -1, gemBarY = -1, gemDiagY = -1, gemDiagRows, gemQueueStatusY = -1, gemStatusY = -1;
	private List<String> gemDiag = List.of();
	private long gemDiagAt;

	/** Ziel so ins Feld schreiben, wie man es tippen würde („121,4 Mio“), wenn das genau denselben Wert ergibt. */
	private static String gemPriceText(long price) {
		if (price <= 0) return "";
		String s = GemNumber.format(price);
		return GemNumber.parse(s) == price ? s : GemNumber.full(price);
	}

	/** Gültigen Entwurf übernehmen (kurz nach dem Tippen und beim Schließen). Unlesbares ändert nichts – das alte Ziel bleibt. */
	private void applyGemDraft() {
		if (gemPriceDraft == null) return;
		long v = GemNumber.parse(gemPriceDraft);
		if (v <= 0) return;
		gemPriceDraft = null;
		boolean first = cfg().gemGoalPrice <= 0;
		if (v != cfg().gemGoalPrice) GemGoal.setGoal(v);
		if (first && !cfg().gemGoalOn) {
			cfg().gemGoalOn = true;                  // der erste gültige Preis schaltet die Leiste an
			toast("Gem-Ziel-Leiste an – oben in der Mitte", UiDraw.GREEN);
		}
		cfg().save();
	}

	/** „Nächstes Ziel ›“: das erste Ziel aus der Liste wird das aktuelle (nie automatisch). */
	private void nextGemGoal() {
		List<BlazeConfig.GemGoalEntry> q = cfg().gemGoalQueue;
		if (q.isEmpty()) return;
		BlazeConfig.GemGoalEntry e = q.removeFirst();
		gemPriceDraft = null;
		cfg().gemGoalName = BlazeConfig.cutName(e.name);
		GemGoal.setGoal(e.price);
		if (!cfg().gemGoalOn) cfg().gemGoalOn = true;
		cfg().save();
		toast("Neues Ziel: " + (cfg().gemGoalName.isBlank() ? "" : cfg().gemGoalName + " – ") + GemNumber.format(e.price), UiDraw.GREEN);
		rebuildWidgets();
	}

	/** Platz für die Vorschau-Leiste: oben Raum für „+X“, unten optional für Banner. */
	private void gemBarRow(int below) {
		gemBarY = rowY;
		float k = gemBarScale();
		int pad = GemBar.INSTANCE.style().padding;
		rowY += 18 + Math.round((2 * pad + 10 + GemBar.BAR_HEIGHT + 22) * k) + 6 + below;
	}

	private float gemBarScale() {
		return Math.min(1f, (cw - 16) / (float) GemBar.WIDTH);
	}

	private void gemStatusRow() {
		gemStatusY = rowY;
		rowY += 13;
	}

	private void initGemGoal() {
		section("DEIN ZIEL");
		addRenderableWidget(new FlatToggle(cx0, rowY, cw, 16, "Gem-Ziel-Leiste oben in der Mitte", () -> cfg().gemGoalOn, b -> {
			if (!cfg().gemGoalOn && cfg().gemGoalPrice <= 0) {
				toast("Trag zuerst deinen Mine-Preis ein", UiDraw.GOLD);
				return;
			}
			cfg().gemGoalOn = !cfg().gemGoalOn;
			cfg().save();
		}));
		rowY += 19;
		gemStatusRow();
		int lw = Math.min(130, Math.max(96, cw / 3));
		rowLabels.add(new Object[]{"Mine-Preis (Gems)", cx0 + 6, rowY + 4, lw - 10});
		EditBox pb = field(cx0 + lw, rowY, cw - lw, gemPriceDraft != null ? gemPriceDraft : gemPriceText(cfg().gemGoalPrice), 24);
		pb.setHint(Component.literal("z. B. 121,4 Mio").withStyle(st -> st.withColor(0x6A707C)));
		pb.setResponder(v -> {
			gemPriceDraft = v;
			gemPriceAt = System.currentTimeMillis();
		});
		rowY += 19;
		gemPriceStatusY = rowY;
		rowY += 13;
		rowLabels.add(new Object[]{"Name (optional)", cx0 + 6, rowY + 4, lw - 10});
		EditBox nb = field(cx0 + lw, rowY, cw - lw, cfg().gemGoalName, BlazeConfig.GEM_NAME_MAX);
		nb.setHint(Component.literal("z. B. Mine Stufe 8").withStyle(st -> st.withColor(0x6A707C)));
		nb.setResponder(v -> {
			cfg().gemGoalName = BlazeConfig.cutName(v);
			cfg().saveLater();
		});
		rowY += 19;
		section("VORSCHAU");
		gemBarRow(0);

		section("NÄCHSTE ZIELE");
		List<BlazeConfig.GemGoalEntry> q = cfg().gemGoalQueue;
		for (int i = 0; i < q.size(); i++) {
			BlazeConfig.GemGoalEntry e = q.get(i);
			int idx = i;
			String name = e.name == null || e.name.isBlank() ? "Ziel " + (i + 1) : e.name;
			rowLabels.add(new Object[]{(i + 1) + ".  " + name + "  –  " + GemNumber.format(e.price), cx0 + 6, rowY + 4, cw - 60});
			if (i > 0) addRenderableWidget(new FlatButton(cx0 + cw - 40, rowY, 18, 16, "▲", b -> {
				q.add(idx - 1, q.remove(idx));
				cfg().save();
				rebuildWidgets();
			}));
			addRenderableWidget(new FlatButton(cx0 + cw - 18, rowY, 18, 16, "✕", b -> {
				q.remove(idx);
				cfg().save();
				rebuildWidgets();
			}));
			rowY += 19;
		}
		if (q.isEmpty()) line("Noch keine weiteren Ziele – z. B. die nächste Mine-Stufe eintragen", UiDraw.TEXT_DIM);
		int bw = Math.min(96, this.font.width("+ Hinzufügen") + 14), pw = Math.min(100, cw / 4);
		EditBox an = field(cx0, rowY, cw - pw - bw - 8, gemQueueName, BlazeConfig.GEM_NAME_MAX);
		an.setHint(Component.literal("Name, z. B. Mine Stufe 9").withStyle(st -> st.withColor(0x6A707C)));
		an.setResponder(v -> gemQueueName = v);
		EditBox ap = field(cx0 + cw - pw - bw - 4, rowY, pw, gemQueuePrice, 24);
		ap.setHint(Component.literal("Preis").withStyle(st -> st.withColor(0x6A707C)));
		ap.setResponder(v -> gemQueuePrice = v);
		addRenderableWidget(new FlatButton(cx0 + cw - bw, rowY, bw, 16, "+ Hinzufügen", b -> {
			long v = GemNumber.parse(gemQueuePrice);
			if (v <= 0) {
				toast("Preis nicht lesbar – z. B. 250 Mio", UiDraw.RED);
				return;
			}
			if (q.size() >= 10) {
				toast("Höchstens 10 Ziele in der Liste", UiDraw.RED);
				return;
			}
			q.add(new BlazeConfig.GemGoalEntry(BlazeConfig.cutName(gemQueueName), v));
			gemQueueName = "";
			gemQueuePrice = "";
			cfg().save();
			rebuildWidgets();
		}));
		rowY += 19;
		gemQueueStatusY = rowY;
		rowY += 13;
		if (!q.isEmpty()) {
			BlazeConfig.GemGoalEntry first = q.getFirst();
			String n = first.name == null || first.name.isBlank() ? GemNumber.format(first.price) : first.name + " (" + GemNumber.format(first.price) + ")";
			addRenderableWidget(new FlatButton(cx0, rowY, cw, 16, "Nächstes Ziel: " + n + "  ›", b -> nextGemGoal()).primary());
			rowY += 21;
		}

		section("SCOREBOARD");
		gemDiag = GemGoal.diagnosis(this.minecraft);
		gemDiagAt = System.currentTimeMillis();
		gemDiagY = rowY;
		gemDiagRows = Math.max(1, gemDiag.size());
		rowY += gemDiagRows * 10 + 4;
		addRenderableWidget(new FlatButton(cx0, rowY, Math.min(120, cw), 16, "Neu lesen", b -> rebuildWidgets()));
		rowY += 21;
		info("Die Leiste liest nur die Zeile mit „Gems“ aus dem Scoreboard rechts – das, was du sowieso siehst. Sie ist rein "
				+ "optisch: keine Klicks, keine Chat-Nachrichten, nichts geht an den Server.");
		info("Eingabe: 121,4 Mio · 121,4mio · 121.4M · 121.400.000 · 121400000 · 121 400 000 – alles dasselbe. Auch 1,2 Mrd, "
				+ "1.2B und 500k / 500 Tsd gehen. Unlesbares ändert nichts, das alte Ziel bleibt.");
		info("Ist das Ziel erreicht, steht „Ziel erreicht!“ in der Leiste. Das nächste Ziel aus der Liste kommt erst, wenn du "
				+ "„Nächstes Ziel“ drückst – nie von selbst.");
	}

	private void initGemLook() {
		section("LEISTE");
		gemBarRow(0);
		int hw = (cw - 4) / 2;
		addRenderableWidget(new FlatToggle(cx0, rowY, hw, 16, "Zahl im Balken", () -> cfg().gemShowNumber,
				b -> { cfg().gemShowNumber = !cfg().gemShowNumber; cfg().save(); }));
		addRenderableWidget(new FlatToggle(cx0 + hw + 4, rowY, cw - hw - 4, 16, "Prozent", () -> cfg().gemShowPercent,
				b -> { cfg().gemShowPercent = !cfg().gemShowPercent; cfg().save(); }));
		rowY += 19;
		addRenderableWidget(new FlatToggle(cx0, rowY, hw, 16, "„noch …“ bis zum Ziel", () -> cfg().gemShowRest,
				b -> { cfg().gemShowRest = !cfg().gemShowRest; cfg().save(); }));
		addRenderableWidget(new FlatToggle(cx0 + hw + 4, rowY, cw - hw - 4, 16, "Überschrift (Name)", () -> cfg().gemShowHeader,
				b -> { cfg().gemShowHeader = !cfg().gemShowHeader; cfg().save(); }));
		rowY += 19;
		rowToggle("Unter Bossleisten ausweichen (nur oben mittig)", () -> cfg().gemAvoidBossbars, () -> cfg().gemAvoidBossbars = !cfg().gemAvoidBossbars);

		section("GRÖSSE & POSITION");
		BlazeConfig.HudPos pos = cfg().gemGoalHud;
		rowSlider("Größe", 50, 250, Math.round(pos.scale * 100), v -> {
			BlazeConfig.HudPos p = cfg().gemGoalHud;
			p.scale = Math.clamp(v / 100f, GemBar.MIN, GemBar.MAX);
		}, " %");
		int t3 = (cw - 8) / 3;
		addRenderableWidget(new FlatButton(cx0, rowY, t3, 16, "Verschieben (J)", b -> this.minecraft.gui.setScreen(new HudEditScreen(this))));
		addRenderableWidget(new FlatButton(cx0 + t3 + 4, rowY, t3, 16, "Oben mittig", b -> {
			BlazeConfig.HudPos p = cfg().gemGoalHud;
			p.x = 0.5f;
			p.y = 0f;
			cfg().save();
			toast("Wieder oben in der Mitte", UiDraw.GREEN);
		}));
		addRenderableWidget(new FlatButton(cx0 + 2 * (t3 + 4), rowY, cw - 2 * (t3 + 4), 16, "Position zurücksetzen", b -> {
			GemBar.INSTANCE.resetPos();
			cfg().save();
			rebuildWidgets();
		}));
		rowY += 19;
		addRenderableWidget(areaToggle(cx0, rowY, cw, "Im aktuellen Bereich sichtbar", "gemgoal"));
		rowY += 19;

		section("FARBE");
		rowCycle("Farbschema", () -> GemBar.Scheme.of(cfg().gemScheme).label + "  ›", () -> {
			cfg().gemScheme = GemBar.Scheme.of(cfg().gemScheme).next().name();
			pendingRebuild = true;
		});
		if (GemBar.Scheme.of(cfg().gemScheme) == GemBar.Scheme.CUSTOM) {
			rowColors("Eigene Farbe", () -> cfg().gemColor, c -> cfg().gemColor = c & 0xFFFFFF);
		}
		info("Mausrad über der Leiste (im Chat oder mit J) ändert die Größe. Oben mittig rutscht sie weich unter Bossleisten, "
				+ "woanders bleibt sie, wo du sie hinlegst. Schrift, Hintergrund und Rahmen: „Aussehen …“ oben rechts. Mit F1 ist sie weg.");
	}

	private void initGemAnim() {
		int t2 = (cw - 4) / 2;
		// Vorschau oben: Knöpfe drücken und sofort sehen, ohne zu scrollen (Platz für Banner unter der Leiste)
		section("VORSCHAU");
		gemBarRow(44);
		addRenderableWidget(new FlatButton(cx0, rowY, t2, 16, "▶ +1 % testen", b -> GemGoal.preview(this.minecraft, GemGoal.Preview.PLUS1)).primary());
		addRenderableWidget(new FlatButton(cx0 + t2 + 4, rowY, cw - t2 - 4, 16, "▶ +10 % testen", b -> GemGoal.preview(this.minecraft, GemGoal.Preview.PLUS10)).primary());
		rowY += 19;
		addRenderableWidget(new FlatButton(cx0, rowY, t2, 16, "▶ Meilenstein testen", b -> GemGoal.preview(this.minecraft, GemGoal.Preview.MILESTONE)).primary());
		addRenderableWidget(new FlatButton(cx0 + t2 + 4, rowY, cw - t2 - 4, 16, "▶ Ziel erreicht testen", b -> GemGoal.preview(this.minecraft, GemGoal.Preview.GOAL)).primary());
		rowY += 21;
		info("Die Vorschau ändert nie deinen echten Stand – danach geht die Leiste ruhig auf den echten Wert zurück. Ohne "
				+ "eingetragenes Ziel zeigt sie ein Beispiel (45 Mio von 121,4 Mio).");
		section("WENN DIE GEMS STEIGEN");
		int hw = (cw - 4) / 2;
		addRenderableWidget(new FlatToggle(cx0, rowY, hw, 16, "Hochzählen & Aufploppen", () -> cfg().gemAnim,
				b -> { cfg().gemAnim = !cfg().gemAnim; cfg().save(); }));
		addRenderableWidget(new FlatToggle(cx0 + hw + 4, rowY, cw - hw - 4, 16, "Gold-Regen", () -> cfg().gemRain,
				b -> { cfg().gemRain = !cfg().gemRain; cfg().save(); }));
		rowY += 19;
		addRenderableWidget(new FlatToggle(cx0, rowY, hw, 16, "Ton", () -> cfg().gemSoundOn,
				b -> { cfg().gemSoundOn = !cfg().gemSoundOn; cfg().save(); }));
		addRenderableWidget(new FlatToggle(cx0 + hw + 4, rowY, cw - hw - 4, 16, "Meilensteine feiern", () -> cfg().gemMilestonesOn,
				b -> { cfg().gemMilestonesOn = !cfg().gemMilestonesOn; cfg().save(); }));
		rowY += 19;
		addRenderableWidget(new FlatToggle(cx0, rowY, hw, 16, "Regen auch über Menüs", () -> cfg().gemRainMenus,
				b -> { cfg().gemRainMenus = !cfg().gemRainMenus; cfg().save(); }));
		addRenderableWidget(new FlatToggle(cx0 + hw + 4, rowY, cw - hw - 4, 16, "„−X“ bei Abnahme", () -> cfg().gemShowLoss,
				b -> { cfg().gemShowLoss = !cfg().gemShowLoss; cfg().save(); }));
		rowY += 19;
		rowCycle("Menge", () -> switch (cfg().gemAmount) {
			case "FEW" -> "Wenig";
			case "MANY" -> "Viel";
			default -> "Normal";
		} + "  ›", () -> cfg().gemAmount = switch (cfg().gemAmount) {
			case "FEW" -> "NORMAL";
			case "NORMAL" -> "MANY";
			default -> "FEW";
		});
		rowCycle("Fallhöhe", () -> switch (cfg().gemFall) {
			case "HALF" -> "Halb";
			case "FULL" -> "Ganzer Bildschirm";
			default -> "Kurz";
		} + "  ›", () -> cfg().gemFall = switch (cfg().gemFall) {
			case "SHORT" -> "HALF";
			case "HALF" -> "FULL";
			default -> "SHORT";
		});

		section("TON");
		rowCycle("Ton", () -> GemGoal.soundLabel(cfg().gemSound) + "  ›", () -> {
			List<String> keys = GemGoal.soundKeys();
			cfg().gemSound = keys.get((keys.indexOf(cfg().gemSound) + 1) % keys.size());
		});
		rowSlider("Lautstärke", 0, 100, cfg().gemVolume, v -> cfg().gemVolume = v, " %");
		addRenderableWidget(new FlatButton(cx0, rowY, t2, 16, "Ton testen",
				b -> GemGoal.playGain(this.minecraft, cfg().gemSound, cfg().gemVolume, 0.01, false)));
		addRenderableWidget(new FlatButton(cx0 + t2 + 4, rowY, cw - t2 - 4, 16, "„Ziel erreicht“-Ton testen",
				b -> GemGoal.playGoal(this.minecraft, cfg().gemVolume)));
		rowY += 19;

		info("Steigen deine Gems, zählt die Zahl hoch, die Leiste ploppt kurz auf, „+2,4 Mio“ steigt in Gold auf und Goldbarren, "
				+ "Smaragde und Diamanten (selten Blöcke) regnen aus der Leiste – je mehr Gewinn, desto mehr. Mehrere Anstiege in "
				+ "1 s werden zusammengefasst. Sinkt der Wert, geht die Leiste ruhig zurück, ohne Regen.");
		info("Meilensteine (25, 50, 75, 90 %) feiern je Ziel einmal mit Banner und doppeltem Regen, 100 % mit großem Regen über "
				+ "die ganze Breite. Die Bildschirmmitte bleibt frei. Bei offenem Menü halb so viel Regen, mit F1 keiner. Im "
				+ "Leistungsmodus höchstens 20 Items, ohne Glanz und Strahlen. Eigene Töne: gems.ogg und goal.ogg in config/lenzoqol/sounds/.");
	}

	/** Teile der Gem-Seiten, die keine Widgets sind: Status, Eingabe-Rückmeldung, Vorschau-Leiste, Diagnose. */
	private void drawGem(GuiGraphicsExtractor g) {
		BlazeConfig c = cfg();
		if (page == Tab.GEM_GOAL && gemStatusY >= 0) {
			String t;
			int col = UiDraw.TEXT_DIM;
			if (c.gemGoalPrice <= 0) {
				t = "Trag zuerst deinen Mine-Preis ein";
				col = UiDraw.GOLD;
			} else if (!c.gemGoalOn) {
				t = "Aus";
			} else {
				long v = GemGoal.value();
				t = "Ziel " + GemNumber.format(c.gemGoalPrice) + (v >= 0 ? " · " + GemNumber.percent(v, c.gemGoalPrice)
						+ " · " + GemNumber.format(v) + " Gems" : " · Gems noch nicht gelesen");
				col = UiDraw.GREEN;
			}
			g.text(this.font, fit(t, cw - 8, false), cx0 + 6, gemStatusY + 1, col, false);
		}
		if (page == Tab.GEM_GOAL && gemPriceStatusY >= 0) {
			String t;
			int col;
			String d = gemPriceDraft;
			if (d == null || d.isBlank()) {
				if (c.gemGoalPrice > 0 && d == null) {
					t = "= " + GemNumber.full(c.gemGoalPrice) + " Gems (" + GemNumber.format(c.gemGoalPrice) + ")";
					col = UiDraw.GREEN;
				} else {
					t = "z. B. 121,4 Mio · 121.400.000 · 1,2 Mrd · 500k";
					col = UiDraw.TEXT_DIM;
				}
			} else {
				long v = GemNumber.parse(d);
				if (v > 0) {
					t = "= " + GemNumber.full(v) + " Gems (" + GemNumber.format(v) + ")";
					col = UiDraw.GREEN;
				} else {
					t = "Nicht lesbar – z. B. 121,4 Mio" + (c.gemGoalPrice > 0 ? " · Ziel bleibt " + GemNumber.format(c.gemGoalPrice) : "");
					col = UiDraw.RED;
				}
			}
			g.text(this.font, fit(t, cw - 8, false), cx0 + 6, gemPriceStatusY + 1, col, false);
		}
		if (page == Tab.GEM_GOAL && gemQueueStatusY >= 0 && !gemQueuePrice.isBlank()) {
			long v = GemNumber.parse(gemQueuePrice);
			String t = v > 0 ? "= " + GemNumber.full(v) + " Gems (" + GemNumber.format(v) + ")" : "Nicht lesbar – z. B. 250 Mio";
			g.text(this.font, fit(t, cw - 8, false), cx0 + 6, gemQueueStatusY + 1, v > 0 ? UiDraw.GREEN : UiDraw.RED, false);
		}
		if (gemBarY >= 0) {
			if (c.gemGoalPrice <= 0 && !GemGoal.previewing()) {
				int h = 26;
				UiDraw.round2(g, cx0 + 4, gemBarY + 10, cw - 8, h, 0x14FFFFFF);
				String t = page == Tab.GEM_ANIM ? "Kein Ziel – die Test-Knöpfe zeigen ein Beispiel" : "Trag zuerst deinen Mine-Preis ein";
				g.text(this.font, t, cx0 + (cw - this.font.width(t)) / 2, gemBarY + 10 + (h - 8) / 2, UiDraw.GOLD, false);
			} else {
				float k = gemBarScale();
				int w = Math.round(GemBar.WIDTH * k);
				GemBar.INSTANCE.drawAt(g, this.minecraft, cx0 + (cw - w) / 2, gemBarY + 18, k, false);
			}
		}
		if (page == Tab.GEM_GOAL && gemDiagY >= 0) {
			if (System.currentTimeMillis() - gemDiagAt > 1000) {
				gemDiag = GemGoal.diagnosis(this.minecraft);
				gemDiagAt = System.currentTimeMillis();
			}
			int n = Math.min(gemDiag.size(), gemDiagRows);
			for (int i = 0; i < n; i++) {
				String t = gemDiag.get(i);
				if (i == n - 1 && gemDiag.size() > n) t = t + "  … (+" + (gemDiag.size() - n) + ", „Neu lesen“)";
				int col = i == 0 ? (t.startsWith("Scoreboard:") ? UiDraw.GREEN : UiDraw.GOLD) : UiDraw.TEXT_DIM;
				g.text(this.font, fit(t, cw - 8, false), cx0 + 6, gemDiagY + 1 + i * 10, col, false);
			}
		}
	}
}
