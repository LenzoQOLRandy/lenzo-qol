package de.blazetracker;

import de.blazetracker.books.HitSummary;
import de.blazetracker.gem.GemBar;
import de.blazetracker.gem.GemGoal;
import de.blazetracker.gem.GemNumber;
import de.blazetracker.gem.GemRain;
import de.blazetracker.screen.SettingsScreen;
import de.blazetracker.ui.FlatButton;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicLong;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Client-Test im echten Spiel (nur {@code ./gradlew runClientTest}, nicht Teil des Mod-Jars).
 * Baut eine Testwelt, prüft die 3.2- und 3.3-Funktionen und macht Screenshots in {@code run-test/screenshots}.
 * Ergebnisse stehen im Log mit „[CLIENTTEST]“.
 */
public final class LenzoClientTest implements ClientModInitializer {
	static int step;
	static int wait;
	static int ticks;
	static final BlockPos WP_CHEST = new BlockPos(0, -60, 20);
	static final BlockPos BOOK_CHEST = new BlockPos(2, -60, 8);
	static final BlockPos ANIM_CHEST = new BlockPos(-2, -60, 8);
	static BlazeConfig.Waypoint wp;
	static final List<String> FAILED = new ArrayList<>();
	static int checks;
	/** Menü-Durchlauf: Seiten × GUI-Größen × Fenstergrößen */
	static final String[][] PAGES = {
			{"MODS", "INVENTORY", "SEARCH", "", "inventar-suche"},
			{"MODS", "INVENTORY", "BOOKLEVEL", "", "buch-stufe"},
			{"MODS", "SPOTS", "WAYPOINTS", "", "waypoints"},
			{"MODS", "CHESTFILTER", "BOOKFILTER", "", "buchfilter"},
			{"MODS", "DISCORD", "DISCORD_ALERT", "", "discord-meldung"},
			{"MODS", "DISCORD", "DISCORD_REMIND", "", "discord-erinnerung"},
			{"MODS", "BOOKANIM", "BOOKANIM", "", "buch-animation"},
			{"MODS", "GEMGOAL", "GEM_GOAL", "", "gem-ziel"},
			{"MODS", "GEMGOAL", "GEM_LOOK", "", "gem-anzeige"},
			{"MODS", "GEMGOAL", "GEM_ANIM", "", "gem-animation"},
			{"MODS", null, null, "Gem-Ziel", "suche-gem-ziel"},
			{"MODS", "SPOTS", "WPSTYLE", "", "kisten-spots-aussehen"},
			{"MODS", "TEAM", "PRESENCE", "", "meldungen"},
			{"MODS", "AREAS", "AREAS", "", "bereiche"},
	};
	static final int[] SCALES = {2, 3, 4, 0};
	static final int[][] SIZES = {{1920, 1080}, {1280, 720}};
	static int menuIdx;
	static int overlapTotal;

	@Override
	public void onInitializeClient() {
		if (!Boolean.getBoolean("lenzoqol.clienttest")) return;
		ClientTickEvents.END_CLIENT_TICK.register(LenzoClientTest::tick);
	}

	static void log(String s) {
		System.out.println("[CLIENTTEST] " + s);
	}

	static void check(boolean ok, String what) {
		checks++;
		log((ok ? "ok   " : "FEHLER: ") + what);
		if (!ok) FAILED.add(what);
	}

	static void cmd(Minecraft mc, String c) {
		IntegratedServer srv = mc.getSingleplayerServer();
		srv.execute(() -> srv.getCommands().performPrefixedCommand(srv.createCommandSourceStack(), c));
	}

	static void shot(Minecraft mc, String name) {
		Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> { });
		log("Screenshot " + name + " (" + mc.getWindow().getWidth() + "×" + mc.getWindow().getHeight() + ", GUI " + mc.getWindow().getGuiScale() + ")");
	}

	static void scale(Minecraft mc, int s) {
		mc.options.guiScale().set(s);
		mc.resizeGui();
	}

	static void tick(Minecraft mc) {
		ticks++;
		if (ticks > 20 * 1500) {
			log("ZEITÜBERSCHREITUNG in Schritt " + step);
			finish(mc);
			return;
		}
		if (wait > 0) {
			wait--;
			return;
		}
		try {
			run(mc);
		} catch (Throwable t) {
			log("FEHLER in Schritt " + step + ": " + t);
			t.printStackTrace(System.out);
			FAILED.add("Ausnahme in Schritt " + step + ": " + t);
			finish(mc);
		}
	}

	static void finish(Minecraft mc) {
		log(checks + " Prüfungen, " + FAILED.size() + " Fehler");
		log(FAILED.isEmpty() ? "ALLE CLIENT-TESTS OK" : "FEHLGESCHLAGEN: " + FAILED);
		step = 9999;
		mc.stop();
	}

	// ------------------------------------------------------------------ Bücher

	/** Buch wie auf RandyMC: „Enchanted Book“, der Enchant steht in der Lore in Kategorie-Farbe. */
	static ItemStack serverBook(String text, int color) {
		ItemStack st = new ItemStack(Items.ENCHANTED_BOOK);
		st.set(DataComponents.LORE, new ItemLore(List.of(Component.literal(text).withStyle(s -> s.withColor(color).withItalic(false)))));
		return st;
	}

	static void fillBookChest(Minecraft mc) {
		IntegratedServer srv = mc.getSingleplayerServer();
		srv.execute(() -> {
			if (!(srv.overworld().getBlockEntity(BOOK_CHEST) instanceof Container c)) {
				log("Bücherkiste fehlt");
				return;
			}
			int s = 0;
			for (int i = 0; i < 5; i++) c.setItem(s++, serverBook("Tank I", 6736998));
			for (int i = 0; i < 5; i++) c.setItem(s++, serverBook("Tank II", 6736998));
			for (int i = 0; i < 2; i++) c.setItem(s++, serverBook("Reflexion III", 6736998));
			c.setItem(s++, serverBook("Laser V", 15245882));
			c.setItem(s++, serverBook("Lebensraub VIII", 15230052));
			c.setItem(s++, serverBook("Doppelfang X", 15124554));
			c.setItem(s++, serverBook("Erfahrung IV", 15245882));
			c.setItem(s++, new ItemStack(Items.COBBLESTONE, 64));
			c.setItem(s++, new ItemStack(Items.COBBLESTONE, 64));
			c.setItem(s, new ItemStack(Items.COBBLESTONE, 12));
			c.setChanged();
		});
	}

	static void openChest(Minecraft mc, BlockPos pos) {
		IntegratedServer srv = mc.getSingleplayerServer();
		srv.execute(() -> {
			var sp = srv.getPlayerList().getPlayers().getFirst();
			if (srv.overworld().getBlockEntity(pos) instanceof MenuProvider mp) sp.openMenu(mp);
		});
	}

	static EditBox searchBox(Screen s) {
		for (AbstractWidget w : Screens.getWidgets(s)) if (w instanceof EditBox e && e.getMessage().getString().equals("Suche")) return e;
		return null;
	}

	/** Dasselbe wie die Suche im Menü, zum Vergleich mit dem Screenshot. */
	static HitSummary.Result expected(AbstractContainerScreen<?> acs, String q) {
		var m = InventorySearch.enchantMatcher(q);
		List<HitSummary.Hit> hits = new ArrayList<>();
		for (Slot sl : acs.getMenu().slots) {
			ItemStack st = sl.getItem();
			if (st.isEmpty()) continue;
			var en = BookLevels.of(st).forSummary();
			boolean match = en.stream().anyMatch(e -> m.test(e.name())) || InventorySearch.normalize(st.getHoverName().getString()).contains(InventorySearch.normalize(q));
			if (match) hits.add(new HitSummary.Hit(InventorySearch.inContainer(acs, sl), st.getCount(), st.getMaxStackSize(), en));
		}
		return HitSummary.summarize(hits, m);
	}

	// ------------------------------------------------------------------ Menü

	static Object en(String inner, String name) throws Exception {
		@SuppressWarnings({"unchecked", "rawtypes"})
		Class<Enum> c = (Class<Enum>) Class.forName(SettingsScreen.class.getName() + "$" + inner);
		@SuppressWarnings("unchecked")
		Object v = Enum.valueOf(c, name);
		return v;
	}

	static void setStatic(String field, Object v) throws Exception {
		Field f = SettingsScreen.class.getDeclaredField(field);
		f.setAccessible(true);
		f.set(null, v);
	}

	static void menu(Minecraft mc, String top, String card, String tab, String q) throws Exception {
		setStatic("loaded", true);
		setStatic("topTab", en("Top", top));
		Object c = card == null ? null : en("Card", card);
		setStatic("card", c);
		if (c != null) {
			Field cf = c.getClass().getDeclaredField("cat");
			cf.setAccessible(true);
			Object cat = cf.get(c);
			if (cat != null) setStatic("cat", cat);
		}
		setStatic("page", tab == null ? null : en("Tab", tab));
		setStatic("query", q == null ? "" : q);
		setStatic("pageScroll", 0);
		setStatic("styleBox", null);
		mc.gui.setScreen(new SettingsScreen(null));
	}

	/** Überlappende Knöpfe/Felder und Knöpfe außerhalb des Fensters zählen. */
	static int overlaps(Screen s, String what) {
		List<AbstractWidget> ws = new ArrayList<>();
		List<?> content = List.of();
		int top = Integer.MIN_VALUE, bot = Integer.MAX_VALUE;
		try {
			content = (List<?>) field(s, "contentW");
			top = (int) field(s, "viewTop");
			bot = (int) field(s, "viewBot");
		} catch (ReflectiveOperationException ignored) {
		}
		for (var c : s.children()) {
			if (!(c instanceof AbstractWidget w) || !w.visible || w.getWidth() <= 0 || w.getHeight() <= 0) continue;
			// Inhalt, der gerade weggescrollt ist, wird nicht gezeichnet
			if (content.contains(w) && (w.getY() + w.getHeight() <= top || w.getY() >= bot)) continue;
			ws.add(w);
		}
		int n = 0;
		StringBuilder ex = new StringBuilder();
		for (int i = 0; i < ws.size(); i++) {
			AbstractWidget a = ws.get(i);
			if (a.getX() < 0 || a.getX() + a.getWidth() > s.width) {
				n++;
				ex.append("außerhalb: ").append(desc(a)).append("; ");
			}
			for (int j = i + 1; j < ws.size(); j++) {
				AbstractWidget b = ws.get(j);
				if (a.getX() < b.getX() + b.getWidth() && b.getX() < a.getX() + a.getWidth()
						&& a.getY() < b.getY() + b.getHeight() && b.getY() < a.getY() + a.getHeight()) {
					n++;
					if (ex.length() < 400) ex.append(desc(a)).append(" × ").append(desc(b)).append("; ");
				}
			}
		}
		if (n > 0) log("  Überlappung " + what + ": " + ex);
		return n;
	}

	static Object field(Object o, String name) throws ReflectiveOperationException {
		Field f = SettingsScreen.class.getDeclaredField(name);
		f.setAccessible(true);
		return f.get(o);
	}

	static String desc(AbstractWidget w) {
		return "„" + w.getMessage().getString() + "“ " + w.getX() + "," + w.getY() + " " + w.getWidth() + "×" + w.getHeight();
	}

	// ------------------------------------------------------------------ Ablauf

	private static void run(Minecraft mc) throws Exception {
		BlazeConfig cfg = BlazeConfig.get();
		switch (step) {
			case 0 -> {
				if (!(mc.gui.screen() instanceof TitleScreen)) return;
				LevelSettings ls = new LevelSettings("ClientTest", GameType.SURVIVAL, LevelSettings.DifficultySettings.DEFAULT, true,
						WorldDataConfiguration.DEFAULT);
				mc.createWorldOpenFlows().createFreshLevel("ClientTest", ls, new WorldOptions(42L, false, false),
						reg -> reg.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
						new TitleScreen());
				log("Welt wird erstellt");
				step = 1;
			}
			case 1 -> {
				if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null) return;
				log("In der Welt");
				step = 2;
				wait = 60;
			}
			case 2 -> {
				cmd(mc, "gamerule send_command_feedback false");
				cmd(mc, "gamerule spawn_monsters false");
				cmd(mc, "difficulty peaceful");   // im Flachland spawnen sonst Schleime
				cmd(mc, "time set noon");
				cmd(mc, "gamerule advance_time false");
				cmd(mc, "weather clear");
				cmd(mc, "tp @p 0.5 -60 0.5 0 0");
				cmd(mc, "setblock " + WP_CHEST.getX() + " " + WP_CHEST.getY() + " " + WP_CHEST.getZ() + " minecraft:chest");
				cmd(mc, "setblock " + BOOK_CHEST.getX() + " " + BOOK_CHEST.getY() + " " + BOOK_CHEST.getZ() + " minecraft:chest[facing=west]");
				cmd(mc, "clear @p");
				cmd(mc, "give @p minecraft:enchanted_book[minecraft:stored_enchantments={\"minecraft:protection\":4}]");
				cmd(mc, "give @p minecraft:enchanted_book[minecraft:stored_enchantments={\"minecraft:sharpness\":5,\"minecraft:unbreaking\":3}]");
				cmd(mc, "give @p minecraft:enchanted_book[minecraft:stored_enchantments={\"minecraft:efficiency\":8}]");
				cmd(mc, "give @p minecraft:enchanted_book[minecraft:max_stack_size=16,minecraft:stored_enchantments={\"minecraft:thorns\":3}] 3");
				cmd(mc, "give @p minecraft:enchanted_book[minecraft:stored_enchantments={\"minecraft:mending\":1}]");
				cmd(mc, "give @p minecraft:diamond_sword");
				cmd(mc, "give @p minecraft:enchanted_book[minecraft:stored_enchantments={\"minecraft:fortune\":12}]");
				cmd(mc, "give @p minecraft:enchanted_book[minecraft:stored_enchantments={\"minecraft:feather_falling\":4,\"minecraft:protection\":2}]");
				// Warzone simulieren (Bereich fest), Waypoint auf die Kiste setzen
				cfg.areaOverride = "WARZONE";
				cfg.waypointsShow = true;
				cfg.waypointHideEmpty = true;
				cfg.waypointHideMode = "ALL";
				cfg.waypointHideOnlyWarzone = true;
				cfg.waypointHideRadius = 10;
				cfg.waypointHideSeconds = 60;
				cfg.waypoints.removeIf(p -> p.name.startsWith("Test"));
				wp = new BlazeConfig.Waypoint();
				wp.name = "Test-Kiste";
				wp.world = Waypoints.worldKey();
				wp.x = WP_CHEST.getX();
				wp.y = WP_CHEST.getY();
				wp.z = WP_CHEST.getZ();
				wp.color = 0xFFAA00;
				cfg.waypoints.add(wp);
				cfg.save();
				mc.options.setCameraType(CameraType.FIRST_PERSON);
				scale(mc, 2);
				// zum schnellen Nachtesten: -Dlenzoqol.clienttest.ab=300 startet beim Gem-Ziel, =450 bei der 3.7-Prüfung „In der Nähe ist weg“ (3.7.1: auch Kisten-Leuchten und Invis-Raketen) (danach Menü-Durchlauf), =500 nur Handbuch-Bilder
				step = Integer.getInteger("lenzoqol.clienttest.ab", 3);
				if (step != 3) log("Teil-Lauf ab Schritt " + step);
				wait = 20;
			}
			// ---- §1 Waypoint bei 12 und 8 Blöcken
			case 3 -> {
				fillBookChest(mc);
				cmd(mc, "tp @p 0.5 -60 8.5 0 5");
				step = 4;
				wait = 40;
			}
			case 4 -> {
				double d = Waypoints.distance(mc, wp);
				check(d > 11.9 && d < 12.1 && !Waypoints.hiddenNow(wp) && Waypoints.hasChest(wp),
						String.format("12 Blöcke (%.1f) mit Kiste: Waypoint bleibt sichtbar", d));
				shot(mc, "wp-1-zwoelf-bloecke.png");
				cmd(mc, "tp @p 0.5 -60 12.5 0 5");
				step = 5;
				wait = 20;
			}
			case 5 -> {
				double d = Waypoints.distance(mc, wp);
				int left = Waypoints.hiddenSeconds(wp);
				check(d > 7.9 && d < 8.1 && Waypoints.hiddenNow(wp) && left > 55 && left <= 60,
						String.format("8 Blöcke (%.1f) mit Kiste in der Warzone: Waypoint weg für %d s", d, left));
				shot(mc, "wp-2-acht-bloecke.png");
				cmd(mc, "tp @p 0.5 -60 8.5 0 5");
				step = 6;
				wait = 20;
			}
			case 6 -> {
				check(Waypoints.hiddenNow(wp), "Wieder bei 12 Blöcken: bleibt bis zum Ablauf weg");
				menu(mc, "MODS", "SPOTS", "WAYPOINTS", "");
				step = 7;
				wait = 15;
			}
			case 7 -> {
				shot(mc, "wp-3-liste-weg.png");
				mc.gui.setScreen(null);
				// Außerhalb der Warzone: nichts wird ausgeblendet
				cfg.areaOverride = "MINE";
				cmd(mc, "tp @p 0.5 -60 30.5 180 5");
				step = 8;
				wait = 20;
			}
			case 8 -> {
				// neuer Spot nach Verlassen: zurück in den Umkreis, aber in der Mine
				Waypoints.tick(mc); // nichts Besonderes, nur sicherstellen
				cmd(mc, "tp @p 0.5 -60 25.5 180 5");
				step = 9;
				wait = 20;
			}
			case 9 -> {
				// der alte Timer läuft noch – Prüfung über die Einstellungen
				check(!Waypoints.hideSettings(cfg).areaOk(), "In der Mine (nicht Warzone): „Nur in der Warzone“ verhindert das Ausblenden");
				cfg.areaOverride = "WARZONE";
				cmd(mc, "tp @p 0.5 -60 8.5 0 5");
				step = 10;
				wait = 10;
			}
			// ---- §2 / §3 Trefferzahl und Buch-Stufe in der Kiste
			case 10 -> {
				openChest(mc, BOOK_CHEST);
				step = 11;
				wait = 15;
			}
			case 11 -> {
				if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> acs) || mc.gui.screen() instanceof InventoryScreen) {
					throw new IllegalStateException("Kiste nicht offen: " + mc.gui.screen());
				}
				shot(mc, "buch-1-kiste-scale2.png");
				EditBox box = searchBox(acs);
				check(box != null, "Suchfeld über der Kiste");
				box.setValue("Tank");
				HitSummary.Result r = expected(acs, "Tank");
				check(r.countText().equals("10 Treffer") && r.groupTexts().equals(List.of("Tank: 5× I · 5× II")),
						"Suche „Tank“: " + r.countText() + " / " + r.groupTexts());
				step = 12;
				wait = 12;
			}
			case 12 -> {
				shot(mc, "treffer-1-tank.png");
				EditBox box = searchBox(mc.gui.screen());
				box.setValue("thorns");
				var acs = (AbstractContainerScreen<?>) mc.gui.screen();
				HitSummary.Result r = expected(acs, "thorns");
				log("Suche „thorns“ (Vanilla-Buch im Inventar, 3er-Stapel): " + r.countText() + " / " + r.groupTexts());
				step = 13;
				wait = 12;
			}
			case 13 -> {
				shot(mc, "treffer-2-stapel.png");
				EditBox box = searchBox(mc.gui.screen());
				box.setValue("cobblestone");
				step = 14;
				wait = 12;
			}
			case 14 -> {
				shot(mc, "treffer-3-stueck.png");
				var acs = (AbstractContainerScreen<?>) mc.gui.screen();
				EditBox box = searchBox(acs);
				box.setValue("");
				// Buch-Filter: Tank auswählen
				String key = null;
				for (Slot sl : acs.getMenu().slots) {
					String k = BookCategory.keyOf(sl.getItem());
					if (k != null && k.endsWith("tank")) key = k;
				}
				check(key != null, "Buch-Filter erkennt Tank-Bücher (Schlüssel " + key + ")");
				cfg.bookFilterEnabled = true;
				cfg.bookFilter.clear();
				if (key != null) cfg.bookFilter.add(key);
				step = 15;
				wait = 15;
			}
			case 15 -> {
				shot(mc, "buchfilter-1-tank.png");
				cfg.bookFilter.clear();
				scale(mc, 4);
				step = 16;
				wait = 12;
			}
			case 16 -> {
				shot(mc, "buch-2-kiste-scale4.png");
				mc.player.closeContainer();
				scale(mc, 2);
				step = 17;
				wait = 10;
			}
			case 17 -> {
				mc.gui.setScreen(new InventoryScreen(mc.player));
				step = 18;
				wait = 10;
			}
			case 18 -> {
				shot(mc, "buch-3-inventar-scale2.png");
				scale(mc, 4);
				step = 19;
				wait = 10;
			}
			case 19 -> {
				shot(mc, "buch-4-inventar-scale4.png");
				mc.gui.setScreen(null);
				scale(mc, 2);
				step = 50;
				wait = 10;
			}
			case 20 -> {
				menuIdx = 0;
				step = 30;
			}
			// ---- Menü-Durchlauf: alle Seiten × GUI 2/3/4/Auto × 1920×1080 und 1280×720
			case 30 -> {
				int total = PAGES.length * SCALES.length * SIZES.length;
				if (menuIdx >= total) {
					mc.gui.setScreen(null);
					check(overlapTotal == 0, "Menü: keine überlappenden Knöpfe/Felder (" + total + " Ansichten)");
					step = 40;
					return;
				}
				int sz = menuIdx / (PAGES.length * SCALES.length);
				int rest = menuIdx % (PAGES.length * SCALES.length);
				int sc = rest / PAGES.length;
				String[] p = PAGES[rest % PAGES.length];
				int[] size = SIZES[sz];
				if (mc.getWindow().getWidth() != size[0] || mc.getWindow().getHeight() != size[1]) {
					mc.gui.setScreen(null);
					mc.getWindow().setWindowed(size[0], size[1]);
					wait = 10;
					step = 31;
					return;
				}
				if (mc.options.guiScale().get() != SCALES[sc]) scale(mc, SCALES[sc]);
				menu(mc, p[0], p[1], p[2], p[3]);
				step = 32;
				wait = 15;   // Menü-Animation abwarten (Software-Rendering ist langsam)
			}
			case 31 -> {
				int sz = menuIdx / (PAGES.length * SCALES.length);
				int[] size = SIZES[sz];
				if (mc.getWindow().getWidth() != size[0] || mc.getWindow().getHeight() != size[1]) {
					log("Fenstergröße lässt sich hier nicht ändern (" + mc.getWindow().getWidth() + "×" + mc.getWindow().getHeight()
							+ ") – " + size[0] + "×" + size[1] + " übersprungen");
					menuIdx = (sz + 1) * PAGES.length * SCALES.length;
				}
				step = 30;
			}
			case 32 -> {
				int rest = menuIdx % (PAGES.length * SCALES.length);
				int sc = rest / PAGES.length;
				String[] p = PAGES[rest % PAGES.length];
				String name = "menue-" + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight() + "-gui" + (SCALES[sc] == 0 ? "auto" : SCALES[sc]) + "-" + p[4];
				int n = overlaps(mc.gui.screen(), name);
				overlapTotal += n;
				if (p[3] != null && !p[3].isEmpty()) {
					// Suche: findet die Seite?
					boolean found = mc.gui.screen() != null && resultsContain(mc.gui.screen(), p[3]);
					if (sc == 0) check(found, "Menü-Suche „" + p[3] + "“ findet einen Treffer");
				}
				shot(mc, name + ".png");
				menuIdx++;
				step = 30;
				wait = 2;
			}
			case 40 -> {
				// -Dlenzoqol.clienttest.handbuch=true: nach allen Tests noch die Handbuch-Bilder aufnehmen (mit den Testdaten)
				if (Boolean.getBoolean("lenzoqol.clienttest.handbuch") && !hbDone) {
					hbDone = true;
					step = 500;
					return;
				}
				mc.getWindow().setWindowed(1920, 1080);
				int pk = de.blazetracker.clienttest.PacketCounter.CHAT_PACKETS.get();
				check(pk == 0, "Keine Chat-Nachricht und kein Befehl vom Client an den Server (" + pk + ")");
				finish(mc);
			}
			default -> {
				if (step >= 50 && step < 100) run33(mc, cfg);
				else if (step >= 100 && step < 200) run33b(mc, cfg);
				else if (step >= 200 && step < 300) run34(mc, cfg);
				else if (step >= 300 && step < 400) run35(mc, cfg);
				else if (step >= 450 && step < 500) run37(mc, cfg);
				else if (step >= 500 && step < 600) runHandbuch(mc, cfg);
			}
		}
	}

	// ================================================================== 3.3

	static final String HOOK_URL = "https://discord.com/api/webhooks/111222333444/ClientTestGeheim_xyz";
	static com.sun.net.httpserver.HttpServer hookServer;
	static final List<String> HOOK_BODIES = java.util.Collections.synchronizedList(new ArrayList<>());
	static final AtomicLong FAKE_CLOCK = new AtomicLong();
	static int shownBefore, counter, animShot, startedBefore, maxItems, normalMaxItems, perfMaxItems;
	static double queueStartT;
	static long queueStartNs;
	static String animPrefix = "";
	static final double[] SHOT_AT = {0.2, 0.8, 1.5, 3.0};
	static boolean clickedDuringAnim;
	/** Farbprüfung: Datei, Slot-Rechtecke (Pixel) und erwartete Farben. */
	record ColorShot(String file, int[][] rects, int[] colors, String[] names, boolean white) {}
	static final List<ColorShot> COLOR_SHOTS = new ArrayList<>();
	static final int[] BOOK_COLORS = {0xFFAA00, 0xAA00AA, 0x55FFFF, 0x0000AA};
	static final String[] BOOK_NAMES = {"Gold", "Lila", "Aqua", "Dunkelblau"};
	static final String[] BOOK_TEXTS = {"Laser V", "Lebensraub VIII", "Heilkraut IV", "Bollwerk V"};

	static void setPkg(String cls, String field, Object v) throws Exception {
		Field f = Class.forName(cls).getDeclaredField(field);
		f.setAccessible(true);
		f.set(null, v);
	}

	static Object getPkg(String cls, String field) throws Exception {
		Field f = Class.forName(cls).getDeclaredField(field);
		f.setAccessible(true);
		return f.get(null);
	}

	/** Item direkt ins Inventar (wie Aufheben/Belohnung vom Server). */
	static void giveSlot(Minecraft mc, int slot, ItemStack st) {
		IntegratedServer srv = mc.getSingleplayerServer();
		srv.execute(() -> {
			var sp = srv.getPlayerList().getPlayers().getFirst();
			sp.getInventory().setItem(slot, st);
			sp.containerMenu.broadcastChanges();
			sp.inventoryMenu.broadcastChanges();
		});
	}

	/** Slot-Rechteck in Fenster-Pixeln. */
	static int[] slotRect(AbstractContainerScreen<?> acs, Slot sl, int scale) {
		var acc = (de.blazetracker.mixin.AbstractContainerScreenAccessor) acs;
		int x = acc.blazetracker$getLeftPos() + sl.x, y = acc.blazetracker$getTopPos() + sl.y;
		return new int[]{(x - 1) * scale, (y - 1) * scale, (x + 18) * scale, (y + 18) * scale};
	}

	static void colorShot(Minecraft mc, String name, boolean white) {
		var acs = (AbstractContainerScreen<?>) mc.gui.screen();
		int sc = mc.getWindow().getGuiScale();
		int[][] rects = new int[4][];
		for (int i = 0; i < 4; i++) rects[i] = slotRect(acs, acs.getMenu().slots.get(9 + i), sc);
		shot(mc, name);
		COLOR_SHOTS.add(new ColorShot(name, rects, BOOK_COLORS, BOOK_NAMES, white));
	}

	static int countColor(java.awt.image.BufferedImage img, int[] r, int rgb) {
		int n = 0;
		for (int y = Math.max(0, r[1]); y < Math.min(img.getHeight(), r[3]); y++) {
			for (int x = Math.max(0, r[0]); x < Math.min(img.getWidth(), r[2]); x++) {
				int p = img.getRGB(x, y);
				if (Math.abs((p >> 16 & 255) - (rgb >> 16 & 255)) <= 8 && Math.abs((p >> 8 & 255) - (rgb >> 8 & 255)) <= 8
						&& Math.abs((p & 255) - (rgb & 255)) <= 8) n++;
			}
		}
		return n;
	}

	static void checkColors(Minecraft mc) throws Exception {
		java.nio.file.Path dir = mc.gameDirectory.toPath().resolve("screenshots");
		int[][] bookCounts = new int[5][];
		for (ColorShot cs : COLOR_SHOTS) {
			java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(dir.resolve(cs.file()).toFile());
			int[] c = new int[4];
			StringBuilder sb = new StringBuilder();
			for (int i = 0; i < 4; i++) {
				c[i] = countColor(img, cs.rects()[i], cs.colors()[i]);
				sb.append(cs.names()[i]).append(' ').append(c[i]).append(" px  ");
			}
			log("  " + cs.file() + ": " + sb);
			if (!cs.white()) {
				int sc = cs.rects()[0][2] - cs.rects()[0][0] > 60 ? 4 : 2;
				boolean ok = true;
				for (int i = 0; i < 4; i++) ok &= c[i] >= 3 * sc;
				check(ok, "Römische Zahl in Buchfarbe sichtbar (" + cs.file() + "): " + sb.toString().strip());
				bookCounts[sc] = c;
			} else {
				int[] ref = bookCounts[4];
				boolean ok = ref != null;
				for (int i = 0; ok && i < 4; i++) ok = c[i] * 3 < ref[i] + 3;
				check(ok, "„Weiß“: Farbpixel verschwinden (" + sb.toString().strip() + ")");
			}
		}
	}

	/** Neueste Chat-Zeile (liest die Liste per Reflection). */
	static Component lastChat(Minecraft mc) {
		try {
			Field f = mc.gui.hud.getChat().getClass().getDeclaredField("allMessages");
			f.setAccessible(true);
			List<?> l = (List<?>) f.get(mc.gui.hud.getChat());
			if (l.isEmpty()) return null;
			return ((net.minecraft.client.multiplayer.chat.GuiMessage) l.getFirst()).content();
		} catch (ReflectiveOperationException e) {
			log("  Chat nicht lesbar: " + e);
			return null;
		}
	}

	static String clickUrl(Component c) {
		String[] out = {null};
		c.visit((st, txt) -> {
			if (st.getClickEvent() instanceof net.minecraft.network.chat.ClickEvent.OpenUrl o) out[0] = o.uri().toString();
			return java.util.Optional.empty();
		}, net.minecraft.network.chat.Style.EMPTY);
		return out[0];
	}

	static void startHookServer() throws java.io.IOException {
		hookServer = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress(java.net.InetAddress.getLoopbackAddress(), 0), 0);
		hookServer.createContext("/", ex -> {
			HOOK_BODIES.add(new String(ex.getRequestBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
			ex.sendResponseHeaders(204, -1);
			ex.close();
		});
		hookServer.start();
	}

	/** Linksklick auf einen Slot (wie die Maus: Aufnehmen/Ablegen, geht als Klick an die offene Kiste). */
	static void clickSlot(Minecraft mc, AbstractContainerScreen<?> acs, Slot sl) {
		mc.gameMode.handleContainerInput(acs.getMenu().containerId, acs.getMenu().slots.indexOf(sl), 0,
				net.minecraft.world.inventory.ContainerInput.PICKUP, mc.player);
	}

	static int firstEmptyInvSlot(AbstractContainerScreen<?> acs) {
		for (Slot sl : acs.getMenu().slots) {
			if (sl.container instanceof net.minecraft.world.entity.player.Inventory && sl.getContainerSlot() >= 9 && sl.getContainerSlot() < 36 && !sl.hasItem()) {
				return acs.getMenu().slots.indexOf(sl);
			}
		}
		return -1;
	}

	static void fillAnimChest(Minecraft mc) {
		IntegratedServer srv = mc.getSingleplayerServer();
		srv.execute(() -> {
			if (!(srv.overworld().getBlockEntity(ANIM_CHEST) instanceof Container c)) {
				log("Animations-Kiste fehlt");
				return;
			}
			c.setItem(0, serverBook("Löwenherz II", 0xFFAA00));
			c.setItem(1, serverBook("Seelenschild I", 0x55FFFF));
			c.setItem(2, serverBook("Heilkraut III", 0xAA00AA));
			c.setItem(3, new ItemStack(Items.COBBLESTONE, 32));
			c.setChanged();
		});
	}

	/** Animations-Screenshots bei 0,2 / 0,8 / 1,5 / 3 s; true, wenn alle vier gemacht sind. */
	static boolean animShots(Minecraft mc) {
		double t = de.blazetracker.anim.BookAnimation.elapsed();
		maxItems = Math.max(maxItems, de.blazetracker.anim.BookAnimation.itemsInFlight());
		if (animShot < SHOT_AT.length && t >= SHOT_AT[animShot]) {
			shot(mc, animPrefix + "-" + String.valueOf(SHOT_AT[animShot]).replace('.', ',') + "s.png");
			if (animShot == 2) log("  FPS während der Animation: " + mc.getFps() + " (Bildzeit " + (mc.getFrameTimeNs() / 100_000) / 10.0 + " ms)");
			animShot++;
		}
		return animShot >= SHOT_AT.length;
	}

	private static void run33(Minecraft mc, BlazeConfig cfg) throws Exception {
		switch (step) {
			// ---- Buch-Stufe in Buchfarbe: Gold, Lila, Aqua, Dunkelblau
			case 50 -> {
				cfg.bookLevelColor = "BOOK";
				cfg.save();
				for (int i = 0; i < 4; i++) giveSlot(mc, 9 + i, serverBook(BOOK_TEXTS[i], BOOK_COLORS[i]));
				step = 51;
				wait = 10;
			}
			case 51 -> {
				boolean ok = true;
				StringBuilder sb = new StringBuilder();
				for (int i = 0; i < 4; i++) {
					var d = BookLevels.of(mc.player.getInventory().getItem(9 + i));
					ok &= d.textColor() == BOOK_COLORS[i];
					sb.append(BOOK_TEXTS[i]).append(String.format(" → %06X  ", d.textColor()));
				}
				check(ok, "Schriftfarbe aus der Lore: " + sb.toString().strip());
				mc.gui.setScreen(new InventoryScreen(mc.player));
				scale(mc, 2);
				step = 52;
				wait = 15;
			}
			case 52 -> {
				colorShot(mc, "farbe-1-inventar-gui2.png", false);
				scale(mc, 4);
				step = 53;
				wait = 15;
			}
			case 53 -> {
				colorShot(mc, "farbe-2-inventar-gui4.png", false);
				cfg.bookLevelColor = "WHITE";
				step = 54;
				wait = 15;
			}
			case 54 -> {
				colorShot(mc, "farbe-3-weiss-gui4.png", true);
				cfg.bookLevelColor = "BOOK";
				mc.gui.setScreen(null);
				scale(mc, 2);
				step = 55;
				wait = 40;   // Screenshots werden im Hintergrund gespeichert
			}
			case 55 -> {
				checkColors(mc);
				step = 60;
			}
			// ---- Gruppe ist weg
			case 60 -> {
				boolean gone;
				try {
					Class.forName("de.blazetracker.group.GroupManager");
					gone = false;
				} catch (ClassNotFoundException e) {
					gone = true;
				}
				check(gone, "Gruppen-Klassen sind nicht mehr im Mod");
				boolean free;
				try (var a = new java.net.ServerSocket(25598); var b = new java.net.ServerSocket(25599); var c = new java.net.DatagramSocket(25597)) {
					free = a.isBound() && b.isBound() && c.isBound();
				} catch (java.io.IOException e) {
					free = false;
					log("  Port belegt: " + e);
				}
				check(free, "Ports 25597 (UDP), 25598 und 25599 (TCP) sind frei – die Mod lauscht nicht");
				menu(mc, "MODS", null, null, "Gruppe");
				step = 61;
				wait = 15;
			}
			case 61 -> {
				List<?> l = (List<?>) field(mc.gui.screen(), "slots");
				boolean none = true;
				for (Object o : l) none &= !String.valueOf(o).contains("Gruppe (") && !String.valueOf(o).contains("GROUP");
				log("  Suche „Gruppe“: " + l.size() + " Treffer " + l);
				check(none, "Menü-Suche „Gruppe“ findet keine Gruppen-Seite mehr");
				shot(mc, "gruppe-weg-suche.png");
				mc.gui.setScreen(null);
				step = 70;
				wait = 5;
			}
			// ---- Discord-Booster-Meldung an einen lokalen Test-Webhook
			case 70 -> {
				startHookServer();
				setPkg("de.blazetracker.discord.WebhookSender", "testTarget",
						java.net.URI.create("http://127.0.0.1:" + hookServer.getAddress().getPort() + "/hook"));
				setPkg("de.blazetracker.discord.DiscordAlerts", "anyServer", true);
				de.blazetracker.discord.DiscordAlerts.setUrl(HOOK_URL);
				de.blazetracker.discord.DiscordAlerts.settings().enabled = true;
				de.blazetracker.discord.DiscordAlerts.save();
				cmd(mc, "tellraw @p \"Booster » Lenzo_Test hat einen Doppel-XP Booster aktiviert! (30 Min)\"");
				step = 71;
				wait = 40;
			}
			case 71 -> {
				check(HOOK_BODIES.size() == 1 && HOOK_BODIES.getFirst().contains("@everyone **Doppel-XP-Booster** ist jetzt aktiv!")
						&& HOOK_BODIES.getFirst().contains("\"username\":\"Lenzo\""), "Systemzeile „Booster » …“ → genau 1 Webhook-Anfrage mit @everyone (" + HOOK_BODIES.size() + ")");
				IntegratedServer srv = mc.getSingleplayerServer();
				srv.execute(() -> {
					var sp = srv.getPlayerList().getPlayers().getFirst();
					// Spieler-Chat (/say eines Spielers) mit demselben Text
					srv.getCommands().performPrefixedCommand(sp.createCommandSourceStack(), "say Booster » Lenzo_Test hat einen Doppel-Mining Booster aktiviert!");
				});
				cmd(mc, "tellraw @p \"[Spieler] Troll » Booster » Fake hat einen Doppel-Angel Booster aktiviert!\"");
				step = 72;
				wait = 40;
			}
			case 72 -> {
				check(HOOK_BODIES.size() == 1, "Dieselbe Zeile als Spieler-Chat und als Fake „[Spieler] Troll » Booster » …“ → keine Anfrage (" + HOOK_BODIES.size() + ")");
				var h = de.blazetracker.discord.DiscordAlerts.history();
				log("  Verlauf: " + h.stream().map(e -> e.time + " " + e.kind + " → " + e.result).toList());
				check(!h.isEmpty() && h.getFirst().ok, "Verlauf zeigt „gesendet ✔“");
				String logText = java.nio.file.Files.exists(mc.gameDirectory.toPath().resolve("logs/latest.log"))
						? java.nio.file.Files.readString(mc.gameDirectory.toPath().resolve("logs/latest.log")) : "";
				check(!logText.contains("ClientTestGeheim"), "Webhook-URL steht nicht im Log (latest.log)");
				menu(mc, "MODS", "DISCORD", "DISCORD_ALERT", "");
				step = 73;
				wait = 20;
			}
			case 73 -> {
				shot(mc, "discord-1-meldung.png");
				mc.gui.setScreen(null);
				de.blazetracker.discord.DiscordAlerts.settings().enabled = false;
				de.blazetracker.discord.DiscordAlerts.save();
				setPkg("de.blazetracker.discord.WebhookSender", "testTarget", null);
				hookServer.stop(0);
				step = 80;
				wait = 5;
			}
			// ---- Discord-Erinnerung: Uhr vorspulen (5 s je Tick), Intervall 5 Min
			case 80 -> {
				FAKE_CLOCK.set(System.currentTimeMillis());
				setPkg("de.blazetracker.discord.DiscordReminder", "clock", (java.util.function.LongSupplier) FAKE_CLOCK::get);
				cfg.discordRemind = true;
				cfg.discordRemindMinutes = 5;
				cfg.discordRemindOnlyRandy = true;     // anyServer = true zählt im Test als RandyMC
				shownBefore = (int) getPkg("de.blazetracker.discord.DiscordReminder", "shown");
				mc.gui.setScreen(new InventoryScreen(mc.player));   // Menü offen → Zeile muss warten
				counter = 0;
				step = 81;
			}
			case 81 -> {
				FAKE_CLOCK.addAndGet(5_000);
				if (++counter < 80) return;      // 400 s Spielzeit: fällig nach 300 s, wartet wegen Inventar
				int shown = (int) getPkg("de.blazetracker.discord.DiscordReminder", "shown");
				check(shown == shownBefore, "5 Min gespielt, Inventar offen → Zeile wartet");
				mc.gui.setScreen(null);
				counter = 0;
				step = 82;
			}
			case 82 -> {
				FAKE_CLOCK.addAndGet(50);
				if (++counter < 3) return;
				int shown = (int) getPkg("de.blazetracker.discord.DiscordReminder", "shown");
				check(shown == shownBefore + 1, "Inventar zu → genau eine Zeile");
				Component c = lastChat(mc);
				String url = c == null ? null : clickUrl(c);
				log("  Chat: " + (c == null ? "–" : c.getString()) + " | Link: " + url);
				check(c != null && c.getString().contains("Komm auf unseren Discord:") && "https://discord.gg/RandyMC".equals(url),
						"Zeile „[Lenzo] » Komm auf unseren Discord: discord.gg/RandyMC“ mit klickbarem Link (nur im eigenen Chat)");
				shot(mc, "erinnerung-1-chat.png");
				counter = 0;
				step = 83;
			}
			case 83 -> {
				FAKE_CLOCK.addAndGet(5_000);
				if (++counter < 30) return;       // 150 s weiter → noch keine zweite Zeile
				int shown = (int) getPkg("de.blazetracker.discord.DiscordReminder", "shown");
				check(shown == shownBefore + 1, "Nach 2,5 weiteren Minuten keine zweite Zeile");
				setPkg("de.blazetracker.discord.DiscordReminder", "clock", (java.util.function.LongSupplier) System::currentTimeMillis);
				setPkg("de.blazetracker.discord.DiscordAlerts", "anyServer", false);
				cfg.discordRemindMinutes = 30;
				step = 90;
				wait = 5;
			}
			// ---- Buch-Animation
			case 90 -> {
				cfg.areaOverride = "ISLAND";
				cfg.bookAnim = true;
				cfg.bookAnimDim = true;
				cfg.bookAnimAmount = "NORMAL";
				cfg.bookAnimDuration = 35;
				cfg.bookAnimSize = 100;
				cfg.performanceMode = false;
				cfg.save();
				cmd(mc, "setblock " + ANIM_CHEST.getX() + " " + ANIM_CHEST.getY() + " " + ANIM_CHEST.getZ() + " minecraft:chest[facing=east]");
				cmd(mc, "tp @p -0.5 -60 8.5 -90 10");
				step = 91;
				wait = 10;
			}
			case 91 -> {
				fillAnimChest(mc);
				openChest(mc, ANIM_CHEST);
				scale(mc, 2);
				step = 92;
				wait = 30;
			}
			case 92 -> {
				if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> acs) || mc.gui.screen() instanceof InventoryScreen) {
					throw new IllegalStateException("Animations-Kiste nicht offen: " + mc.gui.screen());
				}
				log("  FPS ohne Animation (Kiste offen): " + mc.getFps() + " (Bildzeit " + (mc.getFrameTimeNs() / 100_000) / 10.0 + " ms)");
				startedBefore = de.blazetracker.anim.BookAnimation.startedCount();
				// Heilkraut (nicht gewählt) nehmen → nichts
				mc.gameMode.handleContainerInput(acs.getMenu().containerId, 2, 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, mc.player);
				step = 93;
				wait = 15;
			}
			case 93 -> {
				check(de.blazetracker.anim.BookAnimation.startedCount() == startedBefore && !de.blazetracker.anim.BookAnimation.active(),
						"Heilkraut III aus der Kiste (nicht gewählt) → keine Animation");
				var acs = (AbstractContainerScreen<?>) mc.gui.screen();
				clickSlot(mc, acs, acs.getMenu().slots.get(0));     // Löwenherz II mit der Maus nehmen
				animShot = 0;
				maxItems = 0;
				clickedDuringAnim = false;
				animPrefix = "anim-kiste-gui2";
				counter = 0;
				step = 94;
			}
			case 94 -> {
				if (de.blazetracker.anim.BookAnimation.elapsed() < 0) {
					if (++counter > 60) {
						var acs = (AbstractContainerScreen<?>) mc.gui.screen();
						log("  Cursor: " + acs.getMenu().getCarried() + " / Slot 0: " + acs.getMenu().slots.get(0).getItem()
								+ " / Bereich " + Areas.current() + " / Titel „" + acs.getTitle().getString() + "“");
						for (int i = 0; i < 36; i++) {
							var st = mc.player.getInventory().getItem(i);
							if (st.is(Items.ENCHANTED_BOOK)) log("    Inventar " + i + ": " + BookLevels.of(st).enchants());
						}
						log("    Cursor-Buch: " + BookLevels.of(acs.getMenu().getCarried()).enchants());
						throw new IllegalStateException("Animation startet nicht");
					}
					return;
				}
				counter = 0;
				check(de.blazetracker.anim.BookAnimation.lastTitle().equals("+ II Löwenherz"), "Löwenherz II aus der Kiste → Animation „" + de.blazetracker.anim.BookAnimation.lastTitle() + "“");
				step = 95;
			}
			case 95 -> {
				boolean done = animShots(mc);
				var acs = (AbstractContainerScreen<?>) mc.gui.screen();
				if (!clickedDuringAnim && de.blazetracker.anim.BookAnimation.elapsed() > 1.0) {
					// Buch am Cursor während der Animation in einen freien Inventar-Slot legen
					int idx = firstEmptyInvSlot(acs);
					clickSlot(mc, acs, acs.getMenu().slots.get(idx));
					clickedDuringAnim = true;
					counter = idx;
				}
				if (!done) return;
				var acs2 = (AbstractContainerScreen<?>) mc.gui.screen();
				check(mc.gui.screen() == acs && acs2.getMenu().getCarried().isEmpty() && acs2.getMenu().slots.get(counter).getItem().is(Items.ENCHANTED_BOOK),
						"Kiste bleibt während der Animation bedienbar (Klick hat das Buch in den Inventar-Slot gelegt)");
				normalMaxItems = maxItems;
				counter = 0;
				step = 96;
			}
			case 96 -> {
				if (de.blazetracker.anim.BookAnimation.active()) return;
				check(de.blazetracker.anim.BookAnimation.startedCount() == startedBefore + 1, "Umlegen im Inventar → keine zweite Animation");
				scale(mc, 4);
				var acs = (AbstractContainerScreen<?>) mc.gui.screen();
				startedBefore = de.blazetracker.anim.BookAnimation.startedCount();
				mc.gameMode.handleContainerInput(acs.getMenu().containerId, 1, 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, mc.player);
				animShot = 0;
				animPrefix = "anim-kiste-gui4";
				step = 97;
			}
			case 97 -> {
				if (de.blazetracker.anim.BookAnimation.elapsed() < 0 && animShot == 0) return;
				if (!animShots(mc)) return;
				check(de.blazetracker.anim.BookAnimation.lastTitle().equals("+ I Seelenschild"), "Seelenschild I → „" + de.blazetracker.anim.BookAnimation.lastTitle() + "“");
				step = 98;
			}
			case 98 -> {
				if (de.blazetracker.anim.BookAnimation.active()) return;
				mc.player.closeContainer();
				scale(mc, 2);
				giveSlot(mc, 20, serverBook("Löwenherz III", 0xFFAA00));     // im Spiel (ohne Menü) bekommen
				animShot = 0;
				animPrefix = "anim-spiel-gui2";
				step = 99;
				wait = 2;
			}
			case 99 -> {
				if (de.blazetracker.anim.BookAnimation.elapsed() < 0 && animShot == 0) return;
				if (!animShots(mc)) return;
				check(mc.gui.screen() == null, "Im Spiel: kein Menü geöffnet (Animation ist kein Screen)");
				step = 100;
			}
			default -> {
			}
		}
	}

	private static void run33b(Minecraft mc, BlazeConfig cfg) throws Exception {
		switch (step) {
			case 100 -> {
				if (de.blazetracker.anim.BookAnimation.active()) return;
				scale(mc, 4);
				giveSlot(mc, 21, serverBook("Seelenschild IV", 0x55FFFF));
				animShot = 0;
				animPrefix = "anim-spiel-gui4";
				step = 101;
				wait = 2;
			}
			case 101 -> {
				if (de.blazetracker.anim.BookAnimation.elapsed() < 0 && animShot == 0) return;
				if (!animShots(mc)) return;
				step = 102;
			}
			case 102 -> {
				if (de.blazetracker.anim.BookAnimation.active()) return;
				scale(mc, 2);
				// Leistungsmodus: höchstens 15 Items
				cfg.performanceMode = true;
				cfg.bookAnimAmount = "MANY";
				de.blazetracker.anim.BookAnimation.preview();
				maxItems = 0;
				animShot = 0;
				animPrefix = "anim-leistung";
				step = 103;
			}
			case 103 -> {
				if (de.blazetracker.anim.BookAnimation.elapsed() < 0 && animShot == 0) return;
				if (!animShots(mc)) return;
				perfMaxItems = maxItems;
				log("  Items gleichzeitig: Normal " + normalMaxItems + ", Leistungsmodus (Menge Viel) " + perfMaxItems);
				check(perfMaxItems > 0 && perfMaxItems <= 15 && normalMaxItems > perfMaxItems && normalMaxItems <= 40,
						"Leistungsmodus: weniger Items (" + perfMaxItems + " statt " + normalMaxItems + ")");
				step = 104;
			}
			case 104 -> {
				if (de.blazetracker.anim.BookAnimation.active()) return;
				cfg.performanceMode = false;
				cfg.bookAnimAmount = "NORMAL";
				// Drei Bücher auf einmal → Warteschlange, je 2 s
				startedBefore = de.blazetracker.anim.BookAnimation.startedCount();
				giveSlot(mc, 22, serverBook("Löwenherz IV", 0xFFAA00));
				giveSlot(mc, 23, serverBook("Löwenherz V", 0xFFAA00));
				giveSlot(mc, 24, serverBook("Seelenschild II", 0x55FFFF));
				queueStartNs = System.nanoTime();
				step = 105;
				wait = 2;
			}
			case 105 -> {
				if (de.blazetracker.anim.BookAnimation.active() || de.blazetracker.anim.BookAnimation.startedCount() < startedBefore + 3) {
					if ((System.nanoTime() - queueStartNs) / 1e9 > 20) throw new IllegalStateException("Warteschlange hängt");
					return;
				}
				double secs = (System.nanoTime() - queueStartNs) / 1e9;
				check(de.blazetracker.anim.BookAnimation.startedCount() == startedBefore + 3 && secs < 3 * 3.5,
						String.format("Drei Bücher auf einmal → drei Animationen nacheinander, gekürzt (%.1f s statt 10,5 s)", secs));
				// F1: nichts zeichnen
				Field hidden = mc.gui.hud.getClass().getDeclaredField("isHidden");
				hidden.setAccessible(true);
				hidden.setBoolean(mc.gui.hud, true);
				de.blazetracker.anim.BookAnimation.preview();
				step = 106;
				wait = 20;
			}
			case 106 -> {
				shot(mc, "anim-f1-nichts.png");
				Field hidden = mc.gui.hud.getClass().getDeclaredField("isHidden");
				hidden.setAccessible(true);
				hidden.setBoolean(mc.gui.hud, false);
				step = 107;
				wait = 5;
			}
			case 107 -> {
				// Vorschau im Menü
				menu(mc, "MODS", "BOOKANIM", "BOOKANIM", "");
				step = 108;
				wait = 10;
			}
			case 108 -> {
				de.blazetracker.anim.BookAnimation.cancel();
				de.blazetracker.anim.BookAnimation.preview();
				animShot = 1;          // nur 0,8 s und später
				animPrefix = "anim-vorschau-menue";
				step = 109;
			}
			case 109 -> {
				if (de.blazetracker.anim.BookAnimation.elapsed() < 0 && animShot == 1) return;
				if (animShot < 3 && !animShots(mc)) {
					if (animShot < 3) return;
				}
				de.blazetracker.anim.BookAnimation.cancel();
				mc.gui.setScreen(null);
				cfg.areaOverride = "WARZONE";
				step = 200;                      // 3.4: Tränke
			}
			default -> {
			}
		}
	}

	// ------------------------------------------------------------------ 3.4: Tränke mit Minuten

	static final BlockPos POTION_CHEST = new BlockPos(-2, -60, 12);
	/** Inhalt der Trank-Kiste und was im Slot stehen soll ("" = nicht markiert). */
	static final String[][] POTIONS = {
			{"minecraft:potion[potion_contents={custom_effects:[{id:\"minecraft:speed\",duration:1200}]}]", "1m"},
			{"minecraft:potion[potion_contents={custom_effects:[{id:\"minecraft:strength\",duration:3600}]}]", "3m"},
			{"minecraft:potion[potion_contents={custom_effects:[{id:\"minecraft:fire_resistance\",duration:6000}]}]", "5m"},
			{"minecraft:potion[potion_contents={custom_effects:[{id:\"minecraft:speed\",duration:9600}]}]", "8m"},
			{"minecraft:potion[potion_contents={custom_effects:[{id:\"minecraft:strength\",duration:12000}]}]", "10m"},
			{"minecraft:potion[potion_contents={custom_effects:[{id:\"minecraft:fire_resistance\",duration:14400}]}]", "12m"},
			{"minecraft:potion[potion_contents={custom_effects:[{id:\"minecraft:speed\",duration:18000}]}]", "15m"},
			{"minecraft:potion[potion_contents={custom_effects:[{id:\"minecraft:strength\",duration:19200}]}]", "16m"},
			{"minecraft:potion[potion_contents={potion:\"minecraft:long_swiftness\"}]", "8m"},
			{"minecraft:splash_potion[potion_contents={custom_effects:[{id:\"minecraft:strength\",duration:3600,amplifier:1}]}]", "3m"},
			{"minecraft:potion[potion_contents={potion:\"minecraft:regeneration\"}]", ""},
			{"minecraft:paper[custom_name=\"Trank der Stärke\",lore=[{text:\"Stärke (12:00)\",color:\"blue\",italic:false}]]", "12m"},
			{"minecraft:paper[custom_name=\"Stärke III\"]", ""},
			{"minecraft:potion[potion_contents={potion:\"minecraft:weakness\"}]", ""}};

	private static void run34(Minecraft mc, BlazeConfig cfg) throws Exception {
		switch (step) {
			case 200 -> {
				cfg.caseHighlight = true;
				check(cfg.highlightRules.stream().filter(r -> r.match.startsWith("effect:")).count() == 3,
						"Trank-Regeln sind in der Liste (Stärke, Speed, Feuerresistenz)");
				cmd(mc, "setblock " + POTION_CHEST.getX() + " " + POTION_CHEST.getY() + " " + POTION_CHEST.getZ() + " minecraft:chest[facing=east]");
				step = 201;
				wait = 10;
			}
			case 201 -> {
				for (int i = 0; i < POTIONS.length; i++) {
					cmd(mc, "item replace block " + POTION_CHEST.getX() + " " + POTION_CHEST.getY() + " " + POTION_CHEST.getZ()
							+ " container." + i + " with " + POTIONS[i][0]);
				}
				// Gleicher Trank im eigenen Inventar: „nur in Kisten“ → dort nicht markiert
				cmd(mc, "item replace entity @p container.20 with " + POTIONS[7][0]);
				step = 202;
				wait = 10;
			}
			case 202 -> {
				openChest(mc, POTION_CHEST);
				scale(mc, 2);
				step = 203;
				wait = 30;
			}
			case 203 -> {
				if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> acs) || mc.gui.screen() instanceof InventoryScreen) {
					throw new IllegalStateException("Trank-Kiste nicht offen: " + mc.gui.screen());
				}
				var slots = acs.getMenu().slots;
				StringBuilder got = new StringBuilder();
				boolean ok = true;
				for (int i = 0; i < POTIONS.length; i++) {
					ItemStack st = slots.get(i).getItem();
					int r = ItemHighlight.ruleFor(st, true);
					String lab = r < 0 ? "" : ItemHighlight.durationLabel(cfg.highlightRules.get(r), st);
					got.append(lab.isEmpty() ? "–" : lab).append(' ');
					ok &= lab.equals(POTIONS[i][1]) && (r >= 0) == !POTIONS[i][1].isEmpty();
				}
				log("  Slots: " + got.toString().trim());
				check(ok, "Tränke markiert, Minuten richtig (1, 3, 5, 8, 10, 12, 15, 16 Min · Splash · Server-Text „Stärke (12:00)“), "
						+ "Regeneration/Schwäche/„Stärke III“ ohne Zeit nicht");
				ItemStack own = mc.player.getInventory().getItem(20);
				check(!own.isEmpty() && ItemHighlight.ruleFor(own, false) < 0, "Gleicher Trank im eigenen Inventar: nicht markiert (nur Kisten)");
				shot(mc, "traenke-kiste-gui2.png");
				scale(mc, 4);
				step = 204;
				wait = 10;
			}
			case 204 -> {
				shot(mc, "traenke-kiste-gui4.png");
				scale(mc, 2);
				mc.gui.setScreen(null);
				step = 300;                      // 3.5: Gem-Ziel
				wait = 5;
			}
			default -> {
			}
		}
	}

	// ------------------------------------------------------------------ 3.5: Gem-Ziel

	static final String GEM_OBJ = "gemtest";
	static final BlockPos GEM_CHEST = new BlockPos(2, -60, 4);
	/** Fenster × GUI-Größe (0 = Auto) für die Leisten-Screenshots */
	static final int[][] GEM_VIEWS = {{1920, 1080, 2}, {1920, 1080, 3}, {1920, 1080, 4}, {1920, 1080, 0},
			{1280, 720, 2}, {1280, 720, 3}, {1280, 720, 4}, {1280, 720, 0}};
	static final float[] GEM_SIZES = {0.5f, 1.0f, 2.0f};
	static final double[] GEM_SHOT_AT = {0.1, 0.5, 1.0, 2.0};
	static final String[] GEM_SEARCH = {"Gem-Ziel", "Gems", "Mine", "Preis", "Ziel", "Leiste", "Fortschritt", "Prozent", "Regen", "Animation"};
	/** Suchbegriffe aus 3.3/3.4 (früher eigene Seiten im Durchlauf) – sie müssen weiter etwas finden. */
	static final String[] OLD_SEARCH = {"Treffer", "Buch-Stufe", "Besuchte Spots", "Discord", "Webhook", "Erinnerung", "Löwenherz", "Buchfarbe"};
	static int gemIdx, gemShot, gemWait, gemMaxAlive, gemFpsMin, gemCenterHits, gemFrameCnt;
	static int gemFirst0, gemGain0, gemLoss0, gemMs0, gemGoal0, gemSounds0, gemRainF0, gemBarF0;
	static long gemT0, gemValue0, gemLast0, gemRainNs0, gemBarNs0, gemFrameMax, gemFrameSum;

	/** Gems-Zeile wie auf dem Server: „Gems: 45.000.000“ (Zahl grün, rechts keine Punkte). */
	static void gemLine(Minecraft mc, String value) {
		sbLine(mc, "l2", 5, "{text:\"Gems: \",color:\"gray\",extra:[{text:\"" + value + "\",color:\"green\"}]}");
	}

	static void sbLine(Minecraft mc, String holder, int score, String text) {
		cmd(mc, "scoreboard players set " + holder + " " + GEM_OBJ + " " + score);
		cmd(mc, "scoreboard players display name " + holder + " " + GEM_OBJ + " " + text);
	}

	/** Text, den die Leiste zuletzt gezeichnet hat (Zahl in der Leiste, Prozent, „noch …“). */
	static String barText(String field) throws ReflectiveOperationException {
		Field f = GemBar.class.getDeclaredField(field);
		f.setAccessible(true);
		return (String) f.get(GemBar.INSTANCE);
	}

	static GemRain gemRain() throws Exception {
		return (GemRain) getPkg("de.blazetracker.gem.GemGoal", "RAIN");
	}

	/** Knopf im Menü über seine Beschriftung finden (Seiteninhalt steht nur in children(), nicht in den Renderables). */
	static FlatButton button(Screen s, String text) {
		if (s == null) return null;
		for (var c : s.children()) {
			if (c instanceof FlatButton b && b.getMessage().getString().contains(text)) return b;
		}
		return null;
	}

	/** Feld „Mine-Preis“: das erste Eingabefeld der Seite (das Suchfeld oben heißt „Suchen“). */
	static EditBox gemPriceBox(Screen s) {
		if (s == null) return null;
		for (var c : s.children()) if (c instanceof EditBox e && e.getMessage().getString().isEmpty()) return e;
		return null;
	}

	static void setHudHidden(Minecraft mc, boolean hidden) throws ReflectiveOperationException {
		Field f = mc.gui.hud.getClass().getDeclaredField("isHidden");
		f.setAccessible(true);
		f.setBoolean(mc.gui.hud, hidden);
	}

	/** Bedingung abwarten (höchstens {@code maxTicks}); bei Zeitüberschreitung als Fehler zählen und weitermachen. */
	static boolean until(boolean cond, String what, int maxTicks) {
		if (cond) {
			gemWait = 0;
			return true;
		}
		if (++gemWait > maxTicks) {
			check(false, "Zeitüberschreitung: " + what);
			gemWait = 0;
			return true;
		}
		return false;
	}

	static double since(long t0) {
		return (System.nanoTime() - t0) / 1e9;
	}

	/** Messung für Regen und Leiste neu beginnen. */
	static void gemStatsStart() {
		gemMaxAlive = 0;
		gemFpsMin = Integer.MAX_VALUE;
		gemFrameMax = gemFrameSum = 0;
		gemFrameCnt = 0;
		gemCenterHits = 0;
		gemRainNs0 = GemGoal.rainDrawNs;
		gemRainF0 = GemGoal.rainDrawFrames;
		gemBarNs0 = GemGoal.barDrawNs;
		gemBarF0 = GemGoal.barDrawFrames;
	}

	/** Pro Tick: Items in der Luft, FPS, Bildzeit – und kein Item mitten auf dem Fadenkreuz (±40 px). */
	static void gemStats(Minecraft mc) throws Exception {
		gemMaxAlive = Math.max(gemMaxAlive, GemGoal.rainAlive());
		gemFpsMin = Math.min(gemFpsMin, mc.getFps());
		long ft = mc.getFrameTimeNs();
		gemFrameMax = Math.max(gemFrameMax, ft);
		gemFrameSum += ft;
		gemFrameCnt++;
		if (mc.gui.screen() == null) {
			GemRain r = gemRain();
			float cx = mc.getWindow().getGuiScaledWidth() / 2f, cy = mc.getWindow().getGuiScaledHeight() / 2f;
			for (int i = 0; i < GemRain.MAX; i++) {
				if (r.alive[i] && Math.abs(r.x[i] - cx) < GemRain.CROSSHAIR && Math.abs(r.y[i] - cy) < GemRain.CROSSHAIR) gemCenterHits++;
			}
		}
	}

	static String gemStatsText(Minecraft mc) {
		int rf = GemGoal.rainDrawFrames - gemRainF0, bf = GemGoal.barDrawFrames - gemBarF0;
		double rain = rf == 0 ? 0 : (GemGoal.rainDrawNs - gemRainNs0) / 1e6 / rf;
		double bar = bf == 0 ? 0 : (GemGoal.barDrawNs - gemBarNs0) / 1e6 / bf;
		double avg = gemFrameCnt == 0 ? 0 : gemFrameSum / 1e6 / gemFrameCnt;
		return String.format(java.util.Locale.ROOT, "höchstens %d Items gleichzeitig · FPS %d (tiefste %d) · Bildzeit Ø %.1f ms, längste %.1f ms"
						+ " · Zeichnen pro Bild: Regen %.3f ms (%d Bilder), Leiste %.3f ms",
				gemMaxAlive, mc.getFps(), gemFpsMin == Integer.MAX_VALUE ? mc.getFps() : gemFpsMin, avg, gemFrameMax / 1e6, rain, rf, bar);
	}

	/** Steht die Karte in den Suchergebnissen des Menüs? */
	static boolean resultsHaveCard(Screen s, String card) throws Exception {
		Field f = SettingsScreen.class.getDeclaredField("slots");
		f.setAccessible(true);
		Object want = en("Card", card);
		for (Object slot : (List<?>) f.get(s)) {
			var m = slot.getClass().getDeclaredMethod("card");
			m.setAccessible(true);
			if (m.invoke(slot) == want) return true;
		}
		return false;
	}

	static String plan(GemRain.Plan p) {
		return p == null ? "kein Regen" : p.items() + " Items, davon " + p.blocks() + " Blöcke" + (p.wide() ? ", ganze Breite" : "");
	}

	private static void run35(Minecraft mc, BlazeConfig cfg) throws Exception {
		long now = System.nanoTime();
		GemBar bar = GemBar.INSTANCE;
		var d = GemGoal.display();
		int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
		switch (step) {
			// ---- Ohne Ziel: keine Leiste, Hinweis im Menü, Schalter verweigert
			case 300 -> {
				mc.gui.setScreen(null);
				scale(mc, 2);
				cfg.areaOverride = "MINE";
				cfg.gemGoalOn = false;
				cfg.gemGoalPrice = 0;
				cfg.gemGoalName = "";
				cfg.gemLastValue = -1;
				cfg.gemMilestones = 0;
				cfg.gemGoalQueue.clear();
				bar.resetPos();
				GemGoal.init();
				cfg.save();
				check(!bar.visible(), "Ohne Mine-Preis: keine Leiste oben");
				menu(mc, "MODS", "GEMGOAL", "GEM_GOAL", "");
				step = 301;
				wait = 15;
			}
			case 301 -> {
				FlatButton tg = button(mc.gui.screen(), "Gem-Ziel-Leiste oben in der Mitte");
				check(tg != null, "Menü „Mining › Gem-Ziel“ offen, Schalter da");
				if (tg != null) tg.onPress(null);
				check(!cfg.gemGoalOn, "Ohne Mine-Preis lässt sich die Leiste nicht anschalten (Hinweis „Trag zuerst deinen Mine-Preis ein“)");
				step = 302;
				wait = 5;
			}
			case 302 -> {
				shot(mc, "gem-01-ohne-ziel-menue.png");
				EditBox pb = gemPriceBox(mc.gui.screen());
				check(pb != null, "Feld „Mine-Preis“ da");
				if (pb != null) pb.setValue("abc");
				step = 303;
				wait = 20;                       // > 0,7 s: dann wird übernommen, was lesbar ist
			}
			case 303 -> {
				check(cfg.gemGoalPrice == 0 && !cfg.gemGoalOn, "Unlesbare Eingabe „abc“: nichts übernommen (rot „Nicht lesbar – z. B. 121,4 Mio“)");
				shot(mc, "gem-02-eingabe-unlesbar.png");
				gemPriceBox(mc.gui.screen()).setValue("121,4mio");
				step = 304;
				wait = 20;
			}
			case 304 -> {
				check(cfg.gemGoalPrice == 121_400_000L && cfg.gemGoalOn,
						"Eingabe „121,4mio“ → Ziel 121.400.000, die Leiste geht von selbst an (" + cfg.gemGoalPrice + ")");
				shot(mc, "gem-03-ziel-eingetragen.png");
				gemPriceBox(mc.gui.screen()).setValue("12x,4 Mio");
				step = 305;
				wait = 20;
			}
			case 305 -> {
				check(cfg.gemGoalPrice == 121_400_000L, "Danach Unsinn „12x,4 Mio“: altes Ziel bleibt (" + GemNumber.format(cfg.gemGoalPrice) + ")");
				shot(mc, "gem-04-unsinn-ziel-bleibt.png");
				gemPriceBox(mc.gui.screen()).setValue("121.400.000");
				step = 306;
				wait = 20;
			}
			case 306 -> {
				check(cfg.gemGoalPrice == 121_400_000L, "„121.400.000“ ist dasselbe Ziel");
				mc.gui.setScreen(null);
				step = 307;
				wait = 10;
			}
			// ---- Scoreboard wie auf dem Server; erste Lesung ohne Animation
			case 307 -> {
				check(bar.visible() && !GemGoal.knownForView(), "Leiste oben, Scoreboard noch ohne Gems: „Gems nicht im Scoreboard“");
				shot(mc, "gem-05-nicht-im-scoreboard.png");
				cmd(mc, "scoreboard objectives add " + GEM_OBJ + " dummy {text:\"RANDYMC.DE\",color:\"gold\",bold:true}");
				cmd(mc, "scoreboard objectives setdisplay sidebar " + GEM_OBJ);
				cmd(mc, "scoreboard objectives modify " + GEM_OBJ + " numberformat blank");
				sbLine(mc, "l1", 7, "{text:\"Rang: \",color:\"gray\",extra:[{text:\"Bergmann\",color:\"aqua\"}]}");
				sbLine(mc, "l3", 4, "{text:\"Mine: \",color:\"gray\",extra:[{text:\"Stufe 7\",color:\"yellow\"}]}");
				sbLine(mc, "l4", 3, "{text:\"Online: \",color:\"gray\",extra:[{text:\"42\",color:\"white\"}]}");
				sbLine(mc, "l5", 1, "{text:\"randymc.de\",color:\"gold\"}");
				gemFirst0 = GemGoal.firstEvents;
				gemGain0 = GemGoal.gainEvents;
				gemSounds0 = GemGoal.soundsPlayed;
				gemLine(mc, "45.000.000");
				step = 308;
			}
			case 308 -> {
				if (!until(GemGoal.firstEvents > gemFirst0, "erste Lesung 45.000.000", 200)) return;
				check(GemGoal.value() == 45_000_000L, "Erste Lesung übernommen (" + GemGoal.value() + ")");
				check(GemGoal.gainEvents == gemGain0 && !GemGoal.rainActive() && GemGoal.soundsPlayed == gemSounds0,
						"Erste Lesung: keine Animation, kein Regen, kein Ton");
				step = 309;
				wait = 8;
			}
			case 309 -> {
				check(barText("barS").equals("45,0 Mio / 121,4 Mio"), "In der Leiste: „" + barText("barS") + "“");
				check(barText("pctS").equals("37,1 %") && barText("restS").equals("noch 76,4 Mio"),
						"Darunter: „" + barText("pctS") + "“ und „" + barText("restS") + "“");
				List<String> diag = GemGoal.diagnosis(mc);
				check(!diag.isEmpty() && diag.getFirst().equals("Scoreboard: ‚Gems: 45.000.000‘ → 45,0 Mio"), "Diagnose: " + diag);
				shot(mc, "gem-06-erste-lesung.png");
				gemIdx = 0;
				step = 310;
			}
			// ---- Leiste bei GUI 2/3/4/Auto in 1920×1080 und 1280×720
			case 310 -> {
				if (gemIdx >= GEM_VIEWS.length) {
					mc.getWindow().setWindowed(1920, 1080);
					gemIdx = 0;
					step = 313;
					wait = 10;
					return;
				}
				int[] v = GEM_VIEWS[gemIdx];
				if (mc.getWindow().getWidth() != v[0] || mc.getWindow().getHeight() != v[1]) {
					mc.getWindow().setWindowed(v[0], v[1]);
					step = 311;
					wait = 10;
					return;
				}
				scale(mc, v[2]);
				step = 312;
				wait = 5;
			}
			case 311 -> {
				int[] v = GEM_VIEWS[gemIdx];
				if (mc.getWindow().getWidth() != v[0] || mc.getWindow().getHeight() != v[1]) {
					log("Fenstergröße " + v[0] + "×" + v[1] + " geht hier nicht – übersprungen");
					while (gemIdx < GEM_VIEWS.length && GEM_VIEWS[gemIdx][0] == v[0] && GEM_VIEWS[gemIdx][1] == v[1]) gemIdx++;
				}
				step = 310;
			}
			case 312 -> {
				int[] v = GEM_VIEWS[gemIdx];
				int[] b = bar.bounds(mc, sw, sh);
				String gui = v[2] == 0 ? "Auto" : String.valueOf(v[2]);
				check(Math.abs(b[0] + b[2] / 2.0 - sw / 2.0) <= 1 && b[1] <= 3 && b[2] == GemBar.WIDTH && b[1] + b[3] < sh / 3,
						"Leiste oben mittig, 200 px breit – " + v[0] + "×" + v[1] + " GUI " + gui + ": x " + b[0] + ", y " + b[1] + ", "
								+ b[2] + "×" + b[3] + " von " + sw + "×" + sh);
				shot(mc, "gem-10-leiste-" + v[0] + "x" + v[1] + "-gui" + gui.toLowerCase(java.util.Locale.ROOT) + ".png");
				gemIdx++;
				step = 310;
			}
			// ---- Größe 50 / 100 / 200 %
			case 313 -> {
				if (mc.options.guiScale().get() != 2) scale(mc, 2);
				if (gemIdx >= GEM_SIZES.length) {
					cfg.gemGoalHud.scale = 1f;
					step = 316;
					return;
				}
				cfg.gemGoalHud.scale = GEM_SIZES[gemIdx];
				step = 314;
				wait = 5;
			}
			case 314 -> {
				int[] b = bar.bounds(mc, sw, sh);
				int want = Math.round(GemBar.WIDTH * GEM_SIZES[gemIdx]);
				int pct = Math.round(GEM_SIZES[gemIdx] * 100);
				check(Math.abs(b[2] - want) <= 1 && Math.abs(b[0] + b[2] / 2.0 - sw / 2.0) <= 1,
						"Größe " + pct + " %: " + b[2] + " px breit (soll " + want + "), mittig");
				shot(mc, "gem-11-groesse-" + pct + ".png");
				gemIdx++;
				step = 313;
			}
			// ---- Bossleisten: Leiste rutscht weich darunter (nur auf der Standard-Position)
			case 316 -> {
				cmd(mc, "bossbar add lenzo:welle {text:\"Welle 3 – Boss\",color:\"red\"}");
				cmd(mc, "bossbar set lenzo:welle color red");
				cmd(mc, "bossbar set lenzo:welle players @a");
				step = 317;
				wait = 30;
			}
			case 317 -> {
				int[] b = bar.bounds(mc, sw, sh);
				check(GemGoal.bossBars(mc, sh) == 1 && Math.abs(GemGoal.bossOffset() - 18) < 0.1f && b[1] >= 19,
						"Eine Bossleiste: Leiste rutscht darunter (y = " + b[1] + ", Bossleiste endet bei 17)");
				shot(mc, "gem-12-bossleiste.png");
				cmd(mc, "bossbar add lenzo:event {text:\"Event: doppelte Gems\",color:\"yellow\"}");
				cmd(mc, "bossbar set lenzo:event color yellow");
				cmd(mc, "bossbar set lenzo:event players @a");
				step = 318;
				wait = 30;
			}
			case 318 -> {
				int[] b = bar.bounds(mc, sw, sh);
				check(GemGoal.bossBars(mc, sh) == 2 && Math.abs(GemGoal.bossOffset() - 37) < 0.1f && b[1] >= 38,
						"Zwei Bossleisten: Leiste darunter (y = " + b[1] + ", zweite endet bei 36)");
				shot(mc, "gem-13-zwei-bossleisten.png");
				cfg.gemGoalHud.y = 0.3f;         // selbst verschoben: bleibt, wo sie ist
				int[] m = bar.bounds(mc, sw, sh);
				check(!bar.autoPos() && m[1] == Math.round(0.3f * sh), "Selbst verschobene Leiste weicht nicht aus (y = " + m[1] + ")");
				cfg.gemGoalHud.y = 0f;
				cmd(mc, "bossbar remove lenzo:welle");
				cmd(mc, "bossbar remove lenzo:event");
				step = 319;
				wait = 30;
			}
			case 319 -> {
				int[] b = bar.bounds(mc, sw, sh);
				check(GemGoal.bossBars(mc, sh) == 0 && GemGoal.bossOffset() == 0 && b[1] == 2, "Bossleisten weg: Leiste wieder ganz oben (y = " + b[1] + ")");
				Areas.set(Areas.Area.MINE, "gemgoal", false);
				boolean hidden = !bar.visible();
				Areas.set(Areas.Area.MINE, "gemgoal", true);
				check(hidden && bar.visible(), "Bereich: in der Mine ausgeblendet → keine Leiste; wieder an → Leiste da");
				gemStatsStart();
				gemT0 = now;
				step = 320;
			}
			// ---- Anstieg 45 → 47,4 Mio: Hochzählen, Pop, „+2,4 Mio“, Regen, Ton
			case 320 -> {                        // 1 s Grundlast ohne Regen
				gemStats(mc);
				if (since(gemT0) < 1.0) return;
				log(String.format(java.util.Locale.ROOT, "  Ohne Regen: FPS %d, Bildzeit Ø %.1f ms, Leiste zeichnen %.3f ms pro Bild", mc.getFps(),
						gemFrameCnt == 0 ? 0 : gemFrameSum / 1e6 / gemFrameCnt, (GemGoal.barDrawNs - gemBarNs0) / 1e6 / Math.max(1, GemGoal.barDrawFrames - gemBarF0)));
				gemGain0 = GemGoal.gainEvents;
				gemSounds0 = GemGoal.soundsPlayed;
				gemLine(mc, "47.400.000");
				step = 321;
			}
			case 321 -> {
				if (!until(GemGoal.gainEvents > gemGain0, "Anstieg auf 47,4 Mio erkannt", 200)) return;
				gemT0 = System.nanoTime();
				gemShot = 0;
				gemStatsStart();
				GemRain.Plan p = GemGoal.lastPlan;
				check(p != null && p.items() >= 15 && p.items() <= 35 && p.blocks() >= 1 && p.blocks() <= 3 && !p.wide(),
						"+2,4 Mio (2 % vom Ziel): " + plan(p));
				check(GemGoal.soundsPlayed == gemSounds0 + 1, "Genau ein Ton beim Anstieg");
				check(d.counting(now) && d.plusAmount() == 2_400_000L, "Zählt hoch, „+2,4 Mio“ steigt auf");
				step = 322;
			}
			case 322 -> {
				gemStats(mc);
				double t = since(gemT0);
				if (gemShot < GEM_SHOT_AT.length && t >= GEM_SHOT_AT[gemShot]) {
					shot(mc, "gem-20-anstieg-" + String.valueOf(GEM_SHOT_AT[gemShot]).replace('.', ',') + "s.png");
					log(String.format(java.util.Locale.ROOT, "  %.2f s: Anzeige %s, %d Items in der Luft (%d gestartet), Pop %.3f", t,
							GemNumber.format(Math.round(d.value(now))), GemGoal.rainAlive(), gemRain().spawnedTotal(), d.pop(now)));
					if (gemShot == 0) check(GemGoal.rainActive(), "Bei 0,1 s: Regen läuft");
					if (gemShot == 1) check(d.value(now) > 45_000_000 && d.value(now) < 47_400_000, "Bei 0,5 s: mitten im Hochzählen");
					gemShot++;
				}
				if (gemShot < GEM_SHOT_AT.length) return;
				check(Math.round(d.value(now)) == 47_400_000L && !d.counting(now), "Nach 2 s: 47,4 Mio erreicht");
				step = 323;
				wait = 2;
			}
			case 323 -> {
				check(barText("barS").equals("47,4 Mio / 121,4 Mio") && barText("pctS").equals("39,0 %"),
						"Endstand: „" + barText("barS") + "“ · „" + barText("pctS") + "“");
				log("  Leistung beim Anstieg: " + gemStatsText(mc));
				check(gemCenterHits == 0, "Anstieg: Fadenkreuz bleibt frei (±40 px)");
				// Meilenstein 50 % (61 Mio); Name und ein weiteres Ziel in der Liste
				cfg.gemGoalName = "Mine Stufe 8";
				cfg.gemGoalQueue.add(new BlazeConfig.GemGoalEntry("Mine Stufe 9", 250_000_000L));
				gemMs0 = GemGoal.milestoneEvents;
				gemSounds0 = GemGoal.soundsPlayed;
				gemLine(mc, "61.000.000");
				step = 324;
			}
			case 324 -> {
				if (!until(GemGoal.milestoneEvents > gemMs0, "Meilenstein 50 % erkannt", 200)) return;
				gemT0 = System.nanoTime();
				gemStatsStart();
				GemRain.Plan p = GemGoal.lastPlan;
				check(d.bannerPct() == 50 && !d.goalBanner() && d.rays(now) > 0, "Meilenstein 50 %: Banner „50 % erreicht!“ mit Strahlen");
				check(p != null && p.items() >= 24 && p.blocks() >= 2, "Meilenstein: doppelter Regen (" + plan(p) + ")");
				check(GemGoal.soundsPlayed == gemSounds0 + 1, "Ein Ton beim Meilenstein");
				step = 325;
			}
			case 325 -> {
				gemStats(mc);
				if (since(gemT0) < 0.7) return;
				shot(mc, "gem-30-meilenstein-50.png");
				step = 326;
			}
			case 326 -> {
				gemStats(mc);
				if (since(gemT0) < 1.6) return;
				shot(mc, "gem-31-meilenstein-50-1,6s.png");
				step = 327;
			}
			case 327 -> {
				gemStats(mc);
				if (!until(!GemGoal.rainActive() && !d.busy(now), "Meilenstein-Effekte vorbei", 300)) return;
				log("  Leistung beim Meilenstein: " + gemStatsText(mc));
				check(gemCenterHits == 0, "Meilenstein: Fadenkreuz bleibt frei");
				gemGoal0 = GemGoal.goalEvents;
				gemSounds0 = GemGoal.soundsPlayed;
				gemLine(mc, "125.000.000");
				step = 328;
			}
			// ---- Ziel erreicht (125 Mio): großes Banner mit Namen, großer Regen, festlicher Ton
			case 328 -> {
				if (!until(GemGoal.goalEvents > gemGoal0, "„Ziel erreicht“ erkannt", 200)) return;
				gemT0 = System.nanoTime();
				gemStatsStart();
				GemRain.Plan p = GemGoal.lastPlan;
				check(d.goalBanner() && GemGoal.goalReachedLine().equals("Mine Stufe 8 ist bezahlbar!"),
						"„ZIEL ERREICHT!“ mit „" + GemGoal.goalReachedLine() + "“");
				check(p != null && p.wide() && p.items() >= 72, "Großer Regen über die ganze Breite (" + plan(p) + ")");
				check(GemGoal.soundsPlayed == gemSounds0 + 1, "Ein festlicher Ton");
				step = 329;
			}
			case 329 -> {
				gemStats(mc);
				if (since(gemT0) < 0.8) return;
				shot(mc, "gem-40-ziel-erreicht-0,8s.png");
				step = 330;
			}
			case 330 -> {
				gemStats(mc);
				if (since(gemT0) < 2.0) return;
				shot(mc, "gem-41-ziel-erreicht-2s.png");
				step = 331;
			}
			case 331 -> {
				gemStats(mc);
				if (!until(!GemGoal.rainActive() && !d.busy(now), "„Ziel erreicht“-Effekte vorbei", 300)) return;
				log("  Leistung bei „Ziel erreicht“: " + gemStatsText(mc));
				check(gemMaxAlive >= 30 && gemMaxAlive <= GemRain.MAX, "Großer Regen, höchstens 80 gleichzeitig (" + gemMaxAlive + ")");
				check(gemCenterHits == 0, "„Ziel erreicht“: Fadenkreuz bleibt frei");
				check(d.fill(now) <= 1.0 && GemGoal.reachedForView(now), "Leiste voll, nie über 100 %");
				step = 332;
				wait = 3;
			}
			case 332 -> {
				check(barText("restS").equals("+3,6 Mio über dem Ziel"), "Unter der Leiste „✔ Ziel erreicht!“ und „" + barText("restS") + "“");
				check(cfg.gemGoalPrice == 121_400_000L && cfg.gemGoalQueue.size() == 1, "Das nächste Ziel kommt nicht von selbst");
				shot(mc, "gem-42-ziel-erreicht-ruhig.png");
				// Abnahme 125 → 20 Mio: ruhig, kein Regen; „−X“ hier einmal an (Standard aus)
				cfg.gemShowLoss = true;
				gemLoss0 = GemGoal.lossEvents;
				gemSounds0 = GemGoal.soundsPlayed;
				gemLine(mc, "20.000.000");
				step = 333;
			}
			case 333 -> {
				if (!until(GemGoal.lossEvents > gemLoss0, "Abnahme auf 20 Mio erkannt", 200)) return;
				gemT0 = System.nanoTime();
				gemShot = 0;
				gemMaxAlive = 0;
				step = 334;
			}
			case 334 -> {
				gemMaxAlive = Math.max(gemMaxAlive, GemGoal.rainAlive());
				if (gemShot == 0 && since(gemT0) >= 0.3) {
					shot(mc, "gem-50-abnahme-0,3s.png");
					check(d.minusAlpha(now) > 0 && d.minusAmount() == 105_000_000L, "„−105,0 Mio“ klein in Rot (nur wenn eingeschaltet)");
					gemShot = 1;
				}
				if (since(gemT0) < 1.3) return;
				check(gemMaxAlive == 0 && !GemGoal.rainActive() && GemGoal.soundsPlayed == gemSounds0, "Abnahme: ruhig, kein Regen, kein Ton");
				check(Math.round(d.value(now)) == 20_000_000L && !GemGoal.reachedForView(now), "Nach 0,6 s: 20,0 Mio, „Ziel erreicht“ wieder weg");
				step = 335;
				wait = 2;
			}
			case 335 -> {
				check(barText("pctS").equals("16,5 %") && barText("restS").equals("noch 101,4 Mio"),
						"Nach der Abnahme: „" + barText("pctS") + "“ · „" + barText("restS") + "“");
				shot(mc, "gem-51-abnahme-fertig.png");
				cfg.gemShowLoss = false;
				// Leistungsmodus: höchstens 20 Items
				cfg.performanceMode = true;
				gemGain0 = GemGoal.gainEvents;
				gemLine(mc, "29.000.000");
				step = 336;
			}
			case 336 -> {
				if (!until(GemGoal.gainEvents > gemGain0, "Anstieg im Leistungsmodus erkannt", 200)) return;
				gemT0 = System.nanoTime();
				gemShot = 0;
				gemStatsStart();
				GemRain.Plan p = GemGoal.lastPlan;
				check(p != null && p.items() > 0 && p.items() <= GemRain.MAX_LOW, "Leistungsmodus: höchstens 20 Items geplant (" + plan(p) + ")");
				step = 337;
			}
			case 337 -> {
				gemStats(mc);
				if (gemShot == 0 && since(gemT0) >= 0.4) {
					shot(mc, "gem-60-leistungsmodus.png");
					gemShot = 1;
				}
				if (!until(gemShot == 1 && !GemGoal.rainActive(), "Regen im Leistungsmodus vorbei", 200)) return;
				check(gemMaxAlive > 0 && gemMaxAlive <= GemRain.MAX_LOW, "Leistungsmodus: höchstens 20 gleichzeitig (" + gemMaxAlive + ")");
				log("  Leistung im Leistungsmodus: " + gemStatsText(mc));
				cfg.performanceMode = false;
				// F1: nichts zeigen, Wert trotzdem übernehmen
				setHudHidden(mc, true);
				gemGain0 = GemGoal.gainEvents;
				gemSounds0 = GemGoal.soundsPlayed;
				gemLine(mc, "31.000.000");
				step = 338;
			}
			case 338 -> {
				if (!until(GemGoal.gainEvents > gemGain0, "Anstieg mit F1 erkannt", 200)) return;
				check(!GemGoal.rainActive() && GemGoal.soundsPlayed == gemSounds0 && !d.counting(now) && d.target() == 31_000_000L,
						"F1: keine Animation, kein Regen, kein Ton – der Wert wird trotzdem übernommen (31 Mio)");
				step = 339;
				wait = 5;
			}
			case 339 -> {
				shot(mc, "gem-70-f1-nichts.png");
				setHudHidden(mc, false);
				step = 340;
				wait = 5;
			}
			case 340 -> {
				check(Math.round(d.value(now)) == 31_000_000L && !d.busy(now), "Nach F1: Leiste zeigt gleich 31,0 Mio, nichts wird nachgeholt");
				shot(mc, "gem-71-nach-f1.png");
				cmd(mc, "setblock " + GEM_CHEST.getX() + " " + GEM_CHEST.getY() + " " + GEM_CHEST.getZ() + " minecraft:chest[facing=north]");
				cmd(mc, "item replace block " + GEM_CHEST.getX() + " " + GEM_CHEST.getY() + " " + GEM_CHEST.getZ() + " container.0 with minecraft:gold_ingot 5");
				step = 341;
				wait = 10;
			}
			// ---- Offene Kiste: halber Regen über dem Menü; „Regen auch über Menüs“ aus → keiner
			case 341 -> {
				openChest(mc, GEM_CHEST);
				step = 342;
				wait = 15;
			}
			case 342 -> {
				if (!(mc.gui.screen() instanceof AbstractContainerScreen<?>) || mc.gui.screen() instanceof InventoryScreen) {
					throw new IllegalStateException("Kiste nicht offen: " + mc.gui.screen());
				}
				gemGain0 = GemGoal.gainEvents;
				gemLine(mc, "34.000.000");
				step = 343;
			}
			case 343 -> {
				if (!until(GemGoal.gainEvents > gemGain0, "Anstieg bei offener Kiste erkannt", 200)) return;
				gemT0 = System.nanoTime();
				gemStatsStart();
				GemRain.Plan p = GemGoal.lastPlan;
				int full = GemRain.plan(3_000_000 / 121_400_000.0, GemRain.Kind.GAIN, cfg.gemAmount, false, false).items();
				check(p != null && p.items() > 0 && p.items() <= (full + 1) / 2, "Menü offen: halber Regen (" + plan(p) + " statt " + full + ")");
				step = 344;
			}
			case 344 -> {
				gemStats(mc);
				if (since(gemT0) < 0.35) return;
				shot(mc, "gem-80-kiste-regen.png");
				// während des Regens: Goldbarren aus der Kiste nehmen …
				var acs = (AbstractContainerScreen<?>) mc.gui.screen();
				clickSlot(mc, acs, acs.getMenu().slots.get(0));
				gemShot = -1;
				step = 345;
			}
			case 345 -> {
				gemStats(mc);
				var acs = (AbstractContainerScreen<?>) mc.gui.screen();
				if (gemShot == -1 && !acs.getMenu().getCarried().isEmpty()) {
					// … und in einen freien Inventar-Slot legen
					gemShot = firstEmptyInvSlot(acs);
					check(GemGoal.rainActive(), "Klick in der Kiste, während es regnet");
					clickSlot(mc, acs, acs.getMenu().slots.get(gemShot));
				}
				if (!until(gemShot >= 0 && !GemGoal.rainActive(), "Regen über der Kiste vorbei", 200)) return;
				check(gemMaxAlive > 0 && GemGoal.rainDrawFrames > gemRainF0, "Regen über der offenen Kiste gezeichnet (" + gemMaxAlive + " Items)");
				check(mc.gui.screen() == acs && gemShot >= 0 && acs.getMenu().getCarried().isEmpty()
								&& acs.getMenu().slots.get(gemShot).getItem().is(Items.GOLD_INGOT),
						"Kiste bleibt während des Regens bedienbar (Goldbarren ins Inventar gelegt)");
				cfg.gemRainMenus = false;
				gemGain0 = GemGoal.gainEvents;
				gemLine(mc, "35.000.000");
				step = 346;
			}
			case 346 -> {
				if (!until(GemGoal.gainEvents > gemGain0, "Anstieg bei offener Kiste (Regen über Menüs aus)", 200)) return;
				check(!GemGoal.rainActive(), "„Regen auch über Menüs“ aus: kein Regen bei offener Kiste");
				cfg.gemRainMenus = true;
				mc.player.closeContainer();
				step = 347;
				wait = 30;
			}
			// ---- Gems-Zeile weg: grau „zuletzt“; Server-Wechsel und Lobby: ohne Animation
			case 347 -> {
				cmd(mc, "scoreboard players reset l2 " + GEM_OBJ);
				step = 348;
			}
			case 348 -> {
				if (!until(GemGoal.staleForView(), "Gems-Zeile weg → „zuletzt“", 200)) return;
				step = 349;
				wait = 4;
			}
			case 349 -> {
				check(barText("restS").endsWith("zuletzt"), "Gems-Zeile weg: letzter Wert grau mit „zuletzt“ („" + barText("restS") + "“)");
				shot(mc, "gem-90-zuletzt.png");
				GemGoal.onDisconnect();              // wie beim Trennen / Server-Wechsel
				gemFirst0 = GemGoal.firstEvents;
				gemGain0 = GemGoal.gainEvents;
				gemLine(mc, "38.000.000");
				step = 350;
			}
			case 350 -> {
				if (!until(GemGoal.firstEvents > gemFirst0 || GemGoal.gainEvents > gemGain0, "Lesung nach dem Server-Wechsel", 200)) return;
				check(GemGoal.firstEvents > gemFirst0 && GemGoal.gainEvents == gemGain0 && !GemGoal.rainActive(),
						"Nach Server-Wechsel: 38 Mio direkt übernommen, ohne Animation");
				cmd(mc, "scoreboard players reset l2 " + GEM_OBJ);
				gemT0 = now;
				step = 351;
			}
			case 351 -> {                        // Lobby: über 5 s keine Gems-Zeile
				if (since(gemT0) < 6.5) return;
				gemFirst0 = GemGoal.firstEvents;
				gemGain0 = GemGoal.gainEvents;
				gemLine(mc, "44.000.000");
				step = 352;
			}
			case 352 -> {
				if (!until(GemGoal.firstEvents > gemFirst0 || GemGoal.gainEvents > gemGain0, "Lesung nach der Lobby", 200)) return;
				check(GemGoal.firstEvents > gemFirst0 && GemGoal.gainEvents == gemGain0 && !GemGoal.rainActive(),
						"Zurück aus der Lobby (44 statt 38 Mio): ohne Animation übernommen");
				menu(mc, "MODS", "GEMGOAL", "GEM_GOAL", "");
				step = 353;
				wait = 15;
			}
			// ---- Menü: „Nächstes Ziel“ (nie von selbst), Leiste gleitet in 0,4 s
			case 353 -> {
				shot(mc, "gem-a0-menue-ziel.png");
				FlatButton nb = button(mc.gui.screen(), "Nächstes Ziel:");
				check(nb != null, "Knopf „Nächstes Ziel: Mine Stufe 9 (250,0 Mio) ›“ da");
				gemGain0 = GemGoal.gainEvents;
				gemSounds0 = GemGoal.soundsPlayed;
				gemValue0 = GemGoal.value();
				if (nb != null) nb.onPress(null);
				gemT0 = System.nanoTime();
				check(cfg.gemGoalPrice == 250_000_000L && cfg.gemGoalName.equals("Mine Stufe 9") && cfg.gemGoalQueue.isEmpty() && cfg.gemMilestones == 0,
						"„Nächstes Ziel“: 250 Mio und Name übernommen, Meilensteine neu");
				check(!GemGoal.rainActive() && GemGoal.soundsPlayed == gemSounds0 && GemGoal.value() == gemValue0 && GemGoal.gainEvents == gemGain0,
						"Ziel-Wechsel: keine Geld-Animation, kein Regen, kein Ton, Wert bleibt");
				step = 354;
			}
			case 354 -> {
				double t = since(gemT0);
				if (t < 0.12) return;
				double g = d.goalShown(now);
				if (t < 0.38) check(g > 121_400_000 && g < 250_000_000,
						String.format(java.util.Locale.ROOT, "Bei %.2f s gleitet die Leiste zum neuen Ziel (%s)", t, GemNumber.format(Math.round(g))));
				else log("  Gleiten nicht messbar (erst bei " + t + " s)");
				step = 355;
				wait = 12;
			}
			case 355 -> {
				check(Math.round(d.goalShown(now)) == 250_000_000L, "Nach 0,4 s: Ziel 250,0 Mio");
				shot(mc, "gem-a1-naechstes-ziel.png");
				menu(mc, "MODS", "GEMGOAL", "GEM_ANIM", "");
				step = 356;
				wait = 15;
			}
			// ---- Test-Knöpfe: wie echt, aber der echte Wert bleibt
			case 356 -> {
				shot(mc, "gem-b0-menue-animation.png");
				gemValue0 = GemGoal.value();
				gemLast0 = cfg.gemLastValue;
				gemSounds0 = GemGoal.soundsPlayed;
				FlatButton b = button(mc.gui.screen(), "▶ +10 % testen");
				check(b != null, "Knopf „▶ +10 % testen“ da");
				if (b != null) b.onPress(null);
				gemT0 = System.nanoTime();
				check(GemGoal.previewing() && GemGoal.soundsPlayed == gemSounds0 + 1, "Vorschau läuft, mit Ton");
				step = 357;
			}
			case 357 -> {
				if (since(gemT0) < 0.5) return;
				shot(mc, "gem-b1-vorschau-plus10.png");
				check(GemGoal.rainAlive() > 0, "Vorschau-Regen im Menü (" + GemGoal.rainAlive() + " Items)");
				step = 358;
			}
			case 358 -> {
				if (!until(!GemGoal.previewing(), "+10 %-Vorschau zu Ende", 200)) return;
				FlatButton b = button(mc.gui.screen(), "▶ Meilenstein testen");
				check(b != null, "Knopf „▶ Meilenstein testen“ da");
				if (b != null) b.onPress(null);
				gemT0 = System.nanoTime();
				step = 359;
			}
			case 359 -> {
				if (since(gemT0) < 0.7) return;
				check(d.bannerPct() == 50 && d.bannerTime(now) >= 0, "Meilenstein-Vorschau: Banner „50 % erreicht!“");
				shot(mc, "gem-b2-vorschau-meilenstein.png");
				step = 360;
			}
			case 360 -> {
				if (!until(!GemGoal.previewing(), "Meilenstein-Vorschau zu Ende", 200)) return;
				FlatButton b = button(mc.gui.screen(), "▶ Ziel erreicht testen");
				check(b != null, "Knopf „▶ Ziel erreicht testen“ da");
				if (b != null) b.onPress(null);
				gemT0 = System.nanoTime();
				step = 361;
			}
			case 361 -> {
				if (since(gemT0) < 0.9) return;
				check(d.goalBanner() && d.bannerTime(now) >= 0, "„Ziel erreicht“-Vorschau: großes Banner");
				shot(mc, "gem-b3-vorschau-ziel.png");
				step = 362;
			}
			case 362 -> {
				if (!until(!GemGoal.previewing() && !d.busy(now), "„Ziel erreicht“-Vorschau zu Ende", 300)) return;
				check(GemGoal.value() == gemValue0 && cfg.gemLastValue == gemLast0 && d.target() == gemValue0 && cfg.gemMilestones == 0,
						"Nach den Test-Knöpfen: echter Wert (" + GemNumber.format(gemValue0) + ") und Meilensteine unverändert, Anzeige wieder echt");
				menu(mc, "MODS", "GEMGOAL", "GEM_LOOK", "");
				step = 363;
				wait = 15;
			}
			case 363 -> {
				shot(mc, "gem-c0-menue-anzeige.png");
				mc.gui.setScreen(null);
				scale(mc, 4);
				gemIdx = 0;
				step = 364;
				wait = 5;
			}
			// ---- Farbschemata (GUI 4, für die Übersicht)
			case 364 -> {
				GemBar.Scheme[] schemes = GemBar.Scheme.values();
				if (gemIdx > 0) shot(mc, "gem-d" + gemIdx + "-farbe-" + schemes[gemIdx - 1].name().toLowerCase(java.util.Locale.ROOT) + ".png");
				if (gemIdx >= schemes.length) {
					cfg.gemScheme = "GOLD";
					cfg.gemColor = 0xFFAA00;
					scale(mc, 2);
					step = 365;
					wait = 3;
					return;
				}
				cfg.gemScheme = schemes[gemIdx].name();
				if (schemes[gemIdx] == GemBar.Scheme.CUSTOM) cfg.gemColor = 0xB04CFF;
				gemIdx++;
				wait = 4;
			}
			case 365 -> {
				mc.gui.setScreen(new de.blazetracker.screen.HudEditScreen(null));
				step = 366;
				wait = 10;
			}
			case 366 -> {
				shot(mc, "gem-e0-verschieben.png");
				mc.gui.setScreen(null);
				gemIdx = 0;
				step = 367;
				wait = 3;
			}
			// ---- Suche im Menü
			case 367 -> {
				if (gemIdx >= GEM_SEARCH.length + OLD_SEARCH.length) {
					mc.gui.setScreen(null);
					mc.getWindow().setWindowed(1920, 1080);
					scale(mc, 2);
					step = 450;                      // 3.7/3.7.1: entfernte Module, danach Menü-Durchlauf
					wait = 5;
					return;
				}
				String q = gemIdx < GEM_SEARCH.length ? GEM_SEARCH[gemIdx] : OLD_SEARCH[gemIdx - GEM_SEARCH.length];
				menu(mc, "MODS", null, null, q);
				step = 368;
				wait = 4;
			}
			case 368 -> {
				boolean gem = gemIdx < GEM_SEARCH.length;
				String q = gem ? GEM_SEARCH[gemIdx] : OLD_SEARCH[gemIdx - GEM_SEARCH.length];
				if (gem) check(resultsHaveCard(mc.gui.screen(), "GEMGOAL"), "Menü-Suche „" + q + "“ findet „Gem-Ziel“");
				else check(resultsContain(mc.gui.screen(), q), "Menü-Suche „" + q + "“ findet weiter etwas");
				if (gemIdx == 0) shot(mc, "gem-f0-suche-gem-ziel.png");
				gemIdx++;
				step = 367;
			}
			default -> {
			}
		}
	}

	// ------------------------------------------------------------------ 3.7: „Login/Logout in der Nähe“ ist weg

	static final String[] GONE_SEARCH = {"Logout", "Login", "In der Nähe", "ausgeloggt", "Render-Distance",
			"Invis", "Raketen", "Feuerwerk", "Kisten-Leuchten", "Feuerpartikel", "RGB-Glow"};
	static final String[] KEPT_SEARCH = {"Meldungen", "Warzone", "Gegner", "Waypoints", "Case-Sperre"};
	static int goneIdx, goneChat0;
	static String goneArea;

	/** Kommt ein Text in den Knöpfen/Feldern des Bildschirms vor? */
	static boolean screenHas(Screen s, String text) {
		if (s == null) return false;
		for (var c : s.children()) {
			if (c instanceof AbstractWidget w && w.getMessage().getString().contains(text)) return true;
		}
		return false;
	}

	/** Alle Zeilen im Chatverlauf (liest die Liste per Reflection). */
	static List<String> chatAll(Minecraft mc) {
		List<String> out = new ArrayList<>();
		try {
			Field f = mc.gui.hud.getChat().getClass().getDeclaredField("allMessages");
			f.setAccessible(true);
			for (Object m : (List<?>) f.get(mc.gui.hud.getChat()))
				out.add(((net.minecraft.client.multiplayer.chat.GuiMessage) m).content().getString());
		} catch (ReflectiveOperationException e) {
			log("  Chat nicht lesbar: " + e);
		}
		return out;
	}

	private static void run37(Minecraft mc, BlazeConfig cfg) throws Exception {
		switch (step) {
			case 450 -> {
				mc.gui.setScreen(null);
				mc.getWindow().setWindowed(1920, 1080);
				scale(mc, 2);
				log("3.7: „Login/Logout in der Nähe“ – Prüfung beginnt");
				int found = 0;
				for (String cls : List.of("de.blazetracker.NearbyPlayers", "de.blazetracker.NearbyHud")) {
					try {
						Class.forName(cls);
						found++;
					} catch (ClassNotFoundException e) {
						// erwartet
					}
				}
				check(found == 0, "Klassen NearbyPlayers und NearbyHud gibt es nicht mehr");
				// 3.7.1: Kisten-Leuchten und Invis-Raketen
				int found371 = 0;
				for (String cls : List.of("de.blazetracker.WarzoneChests", "de.blazetracker.invis.InvisRockets", "de.blazetracker.invis.InvisLogic",
						"de.blazetracker.mixin.ClientLevelParticleMixin")) {
					try {
						Class.forName(cls);
						found371++;
					} catch (ClassNotFoundException e) {
						// erwartet
					}
				}
				check(found371 == 0, "3.7.1: Klassen WarzoneChests, InvisRockets, InvisLogic und ClientLevelParticleMixin gibt es nicht mehr");
				int gone371 = 0;
				for (String[] en2 : new String[][]{{"Tab", "WZCHESTS"}, {"Tab", "INVISROCKETS"}, {"Card", "INVISROCKETS"}}) {
					try {
						en(en2[0], en2[1]);
					} catch (IllegalArgumentException e) {
						gone371++;
					}
				}
				check(gone371 == 3, "3.7.1: Menü-Seiten „Kisten-Leuchten“ und „Invis-Raketen“ und die Karte „Invis-Raketen“ gibt es nicht mehr");
				Object spots = en("Card", "SPOTS");
				Field spf = spots.getClass().getDeclaredField("subs");
				spf.setAccessible(true);
				StringBuilder spn = new StringBuilder();
				for (Object t : (Object[]) spf.get(spots)) {
					Field tf = t.getClass().getDeclaredField("label");
					tf.setAccessible(true);
					spn.append(spn.isEmpty() ? "" : ", ").append(tf.get(t));
				}
				check(spn.toString().equals("Waypoints, Route, Aussehen, Teilen"), "PvP › Kisten-Spots: " + spn);
				boolean cfgGone = true;
				for (String k : List.of("wzChestGlow", "wzChestFlames", "wzChestRange", "invisRockets", "invisRocketsPer")) {
					try {
						BlazeConfig.class.getField(k);
						cfgGone = false;
					} catch (NoSuchFieldException e) {
						// erwartet
					}
				}
				check(cfgGone, "3.7.1: Einstellungen der beiden Module gibt es nicht mehr");
				boolean box = false;
				for (HudBox b : BlazeTrackerClient.ALL_BOXES) box |= b.key().equals("nearby") || b.name().contains("Login") || b.name().contains("Nähe");
				check(!box && BlazeTrackerClient.ALL_BOXES.size() == 14 && BlazeTrackerClient.HUD_BOXES.size() == 13,
						"Keine Anzeige „Login/Logout in der Nähe“ mehr (" + BlazeTrackerClient.ALL_BOXES.size() + " Anzeigen)");
				check(!Areas.FEATURES.containsKey("nearby") && !Areas.FEATURES.containsValue("Login/Logout in der Nähe"),
						"Bereiche: keine Zeile „Login/Logout in der Nähe“");
				boolean noTab;
				try {
					en("Tab", "NEARBY");
					noTab = false;
				} catch (IllegalArgumentException e) {
					noTab = true;
				}
				check(noTab, "Menü-Seite „In der Nähe“ gibt es nicht mehr");
				Object team = en("Card", "TEAM");
				Field sf = team.getClass().getDeclaredField("subs");
				sf.setAccessible(true);
				Object[] subs = (Object[]) sf.get(team);
				StringBuilder names = new StringBuilder();
				for (Object t : subs) {
					Field tf = t.getClass().getDeclaredField("label");
					tf.setAccessible(true);
					names.append(names.isEmpty() ? "" : ", ").append(tf.get(t));
				}
				check(names.toString().equals("Team, Gegner, Namensschilder, Tab-Liste, Meldungen"),
						"PvP › Team & Gegner: " + names);
				menu(mc, "MODS", "TEAM", "PRESENCE", "");
				step = 451;
				wait = 15;
			}
			case 451 -> {
				// Die Reiter der Unterseiten sind gezeichnet (keine Knöpfe): geöffnete Seite per Reflection lesen
				check(mc.gui.screen() instanceof SettingsScreen && field(mc.gui.screen(), "page") == en("Tab", "PRESENCE")
						&& !screenHas(mc.gui.screen(), "In der Nähe"), "Team & Gegner › Meldungen öffnet, keine Seite „In der Nähe“");
				shot(mc, "37-1-team-gegner.png");
				menu(mc, "HUD", null, null, "");
				step = 452;
				wait = 15;
			}
			case 452 -> {
				check(!screenHas(mc.gui.screen(), "Login") && !screenHas(mc.gui.screen(), "In der Nähe"), "Tab HUD: keine Zeile „Login/Logout in der Nähe“");
				shot(mc, "37-2-hud-liste.png");
				mc.gui.setScreen(new de.blazetracker.screen.HudEditScreen(null));
				step = 453;
				wait = 10;
			}
			case 453 -> {
				check(!screenHas(mc.gui.screen(), "Login"), "HUD-Editor (J): keine Box „Login/Logout in der Nähe“");
				shot(mc, "37-3-hud-editor.png");
				menu(mc, "MODS", "AREAS", "AREAS", "");
				step = 454;
				wait = 15;
			}
			case 454 -> {
				check(!screenHas(mc.gui.screen(), "Login") && !screenHas(mc.gui.screen(), "In der Nähe"), "QoL › Bereiche: keine Zeile „Login/Logout in der Nähe“");
				shot(mc, "37-4-bereiche.png");
				goneIdx = 0;
				step = 455;
			}
			case 455 -> {
				if (goneIdx >= GONE_SEARCH.length + KEPT_SEARCH.length) {
					mc.gui.setScreen(null);
					step = 457;
					return;
				}
				String q = goneIdx < GONE_SEARCH.length ? GONE_SEARCH[goneIdx] : KEPT_SEARCH[goneIdx - GONE_SEARCH.length];
				menu(mc, "MODS", null, null, q);
				step = 456;
				wait = 4;
			}
			case 456 -> {
				boolean gone = goneIdx < GONE_SEARCH.length;
				String q = gone ? GONE_SEARCH[goneIdx] : KEPT_SEARCH[goneIdx - GONE_SEARCH.length];
				boolean open = mc.gui.screen() instanceof SettingsScreen;
				boolean hit = open && resultsContain(mc.gui.screen(), q);
				if (gone) check(open && !hit, "Menü-Suche „" + q + "“: 0 Treffer, Menü bleibt offen");
				else check(hit, "Menü-Suche „" + q + "“ findet weiter etwas");
				if (goneIdx == 0) shot(mc, "37-5-suche-logout.png");
				if (q.equals("Meldungen")) shot(mc, "37-6-suche-meldungen.png");
				goneIdx++;
				step = 455;
			}
			// ---- 30 s Warzone: es darf keine Login/Logout-Zeile im Chat erscheinen
			case 457 -> {
				goneArea = cfg.areaOverride;
				cfg.areaOverride = "WARZONE";
				cfg.save();
				goneChat0 = chatAll(mc).size();
				cmd(mc, "tp @p 0.5 -60 0.5 0 0");
				cmd(mc, "summon pig 3 -60 6 {NoAI:1b,Silent:1b,PersistenceRequired:1b,Tags:[\"gonetest\"]}");
				cmd(mc, "summon armor_stand -3 -60 6 {CustomName:'\"Gegner\"',CustomNameVisible:1b,Tags:[\"gonetest\"]}");
				// 3.7.1: Kiste und Enderkiste in der Warzone – es darf kein Rahmen und kein Feuer mehr kommen (Bild 37-7)
				cmd(mc, "setblock 1 -60 4 chest");
				cmd(mc, "setblock -1 -60 4 ender_chest");
				log("3.7: 30 s in der Warzone …");
				step = 458;
				wait = 300;
			}
			case 458 -> {
				// Mitten drin: Spieler-ähnliche Wesen tauchen auf und verschwinden wieder (alter Auslöser: verschwindet in der Nähe)
				cmd(mc, "kill @e[tag=gonetest]");
				cmd(mc, "summon armor_stand 4 -60 4 {CustomName:'\"Neu\"',CustomNameVisible:1b,Tags:[\"gonetest\"]}");
				step = 459;
				wait = 300;
			}
			case 459 -> {
				List<String> chat = chatAll(mc);
				List<String> bad = new ArrayList<>();
				for (String l : chat) if (l.contains("ausgeloggt") || l.contains("eingeloggt") || l.contains("in deiner Nähe")) bad.add(l);
				check(bad.isEmpty(), "30 s Warzone: keine Login/Logout-Zeile im Chat (" + chat.size() + " Zeilen im Verlauf, "
						+ (chat.size() - goneChat0) + " neu)" + (bad.isEmpty() ? "" : ": " + bad));
				check(Areas.current() == Areas.Area.WARZONE, "Bereich war die ganze Zeit Warzone");
				shot(mc, "37-7-warzone.png");
				cmd(mc, "kill @e[tag=gonetest]");
				cmd(mc, "setblock 1 -60 4 air");
				cmd(mc, "setblock -1 -60 4 air");
				cfg.areaOverride = goneArea;
				cfg.save();
				mc.getWindow().setWindowed(1920, 1080);
				scale(mc, 2);
				menuIdx = 0;
				step = 30;
				wait = 5;
			}
			default -> {
			}
		}
	}

	// ------------------------------------------------------------------ Handbuch-Bilder (-Dlenzoqol.clienttest.handbuch=true oder ab=500)

	/** {Top, Karte oder null, Unterseite oder null, Kategorie oder null, Dateiname} */
	static final List<String[]> HB = new ArrayList<>();
	static int hbIdx;
	static String hbArea;
	static boolean hbDone;

	static void hbList() throws Exception {
		HB.clear();
		for (String cat : List.of("PVE", "PVP", "MINING", "FISHING", "QOL", "OPTIK"))
			HB.add(new String[]{"MODS", null, null, cat, "hb-kat-" + cat.toLowerCase(Locale.ROOT)});
		Class<?> cc = Class.forName(SettingsScreen.class.getName() + "$Card");
		Field catF = cc.getDeclaredField("cat"), subsF = cc.getDeclaredField("subs");
		catF.setAccessible(true);
		subsF.setAccessible(true);
		for (Object c : cc.getEnumConstants()) {
			String card = ((Enum<?>) c).name();
			Object cat = catF.get(c);
			String top = cat != null ? "MODS" : switch (card) {
				case "HUDTAB" -> "HUD";
				case "WPTAB" -> "WAYPOINTS";
				case "PROFTAB" -> "PROFILE";
				default -> "WIKI";
			};
			for (Object t : (Object[]) subsF.get(c)) {
				String tab = ((Enum<?>) t).name();
				HB.add(new String[]{top, card, tab, null, "hb-" + card.toLowerCase(Locale.ROOT) + "-" + tab.toLowerCase(Locale.ROOT)});
			}
		}
	}

	/** Menü öffnen; bei einer Kategorie-Übersicht nur die Kategorie setzen. */
	static void hbOpen(Minecraft mc, String[] p, boolean bottom) throws Exception {
		if (p[3] != null) {
			menu(mc, "MODS", null, null, "");
			setStatic("cat", en("Cat", p[3]));
			setStatic("gridScroll", bottom ? 99999 : 0);
			setStatic("pageScroll", bottom ? 99999 : 0);
			mc.gui.setScreen(new SettingsScreen(null));
		} else {
			menu(mc, p[0], p[1], p[2], "");
			if (bottom) {
				setStatic("pageScroll", 99999);
				mc.gui.setScreen(new SettingsScreen(null));
			}
		}
	}

	/** Panel-Lage fürs Zuschneiden ins Log schreiben (GUI-Einheiten × Skalierung = Pixel). */
	static void hbPanel(Minecraft mc, String name) throws Exception {
		Screen s = mc.gui.screen();
		log(String.format(Locale.ROOT, "HBPANEL %s %d %d %d %d %d", name, (int) field(s, "left"), (int) field(s, "ptop"), (int) field(s, "pw"),
				(int) field(s, "ph"), mc.getWindow().getGuiScale()));
	}

	private static void runHandbuch(Minecraft mc, BlazeConfig cfg) throws Exception {
		switch (step) {
			case 500 -> {
				mc.gui.setScreen(null);
				mc.getWindow().setWindowed(1920, 1080);
				scale(mc, 3);
				cfg.menuLight = false;
				cfg.performanceMode = false;
				cfg.save();
				cmd(mc, "time set noon");
				cmd(mc, "weather clear");
				cmd(mc, "tp @p 0.5 -60 0.5 0 0");
				hbList();
				log("Handbuch: " + HB.size() + " Menü-Ansichten");
				hbIdx = 0;
				step = 510;
				wait = 20;
			}
			case 510 -> {
				if (hbIdx >= HB.size()) {
					mc.gui.setScreen(null);
					step = 520;
					return;
				}
				hbOpen(mc, HB.get(hbIdx), false);
				step = 511;
				wait = 18;
			}
			case 511 -> {
				String[] p = HB.get(hbIdx);
				hbPanel(mc, p[4]);
				shot(mc, p[4] + ".png");
				int max = (int) field(mc.gui.screen(), "pageMax");
				if (max > 20) {
					// wie ein Spieler: Mausrad über dem Panel, bis die Seite unten ist
					Screen sc = mc.gui.screen();
					int cx = (int) field(sc, "left") + (int) field(sc, "pw") / 2, cy = (int) field(sc, "ptop") + (int) field(sc, "ph") / 2;
					for (int i = 0; i < 80; i++) mc.gui.screen().mouseScrolled(cx, cy, 0, -1);
					step = 512;
					wait = 18;
				} else {
					hbIdx++;
					step = 510;
				}
			}
			case 512 -> {
				String[] p = HB.get(hbIdx);
				hbPanel(mc, p[4] + "-2");
				shot(mc, p[4] + "-2.png");
				hbIdx++;
				step = 510;
			}
			// ---- Spiel-Szenen
			case 520 -> {
				hbArea = cfg.areaOverride;
				cfg.areaOverride = "MINE";
				cfg.blockHighlight = true;
				cfg.save();
				cmd(mc, "fill -3 -61 5 3 -58 7 minecraft:stone");
				cmd(mc, "setblock -2 -60 5 minecraft:gold_ore");
				cmd(mc, "setblock 0 -59 5 minecraft:gold_ore");
				cmd(mc, "setblock 2 -60 5 minecraft:lapis_ore");
				cmd(mc, "setblock -1 -61 5 minecraft:deepslate_lapis_ore");
				cmd(mc, "setblock 1 -58 5 minecraft:deepslate_gold_ore");
				cmd(mc, "tp @p 0.5 -60 1.5 0 10");
				step = 521;
				wait = 40;
			}
			case 521 -> {
				shot(mc, "hb-spiel-erze.png");
				cfg.blockHighlight = false;
				cfg.areaOverride = "WARZONE";
				cfg.save();
				cmd(mc, "fill -3 -61 5 3 -58 7 minecraft:air");
				cmd(mc, "tellraw @p \"Booster » Lenzo_Test hat einen Minen-Booster aktiviert! (30 Min)\"");
				cmd(mc, "tellraw @p \"Booster » Lenzo_Test hat einen Angel-Booster aktiviert! (30 Min)\"");
				cmd(mc, "tellraw @p \"Booster » Lenzo_Test hat den Chest Booster aktiviert\"");
				cmd(mc, "tellraw @p \"Du hast das Kit Starter abgeholt\"");
				step = 522;
				wait = 30;
			}
			case 522 -> {
				shot(mc, "hb-spiel-booster.png");
				mc.options.keyPlayerList.setDown(true);
				step = 523;
				wait = 8;
			}
			case 523 -> {
				shot(mc, "hb-spiel-tabliste.png");
				mc.options.keyPlayerList.setDown(false);
				cfg.areaOverride = "ISLAND";
				cfg.save();
				cmd(mc, "bossbar add lenzo:hb {text:\"Welle 2/3 » 5/12 Mobs\",color:\"red\"}");
				cmd(mc, "bossbar set lenzo:hb players @a");
				cmd(mc, "tellraw @p \"Welle 2 beginnt\"");
				step = 524;
				wait = 60;
			}
			case 524 -> {
				shot(mc, "hb-spiel-wellen.png");
				cmd(mc, "bossbar remove lenzo:hb");
				cfg.areaOverride = "MINE";
				if (!cfg.lockedSlots.contains(0)) cfg.lockedSlots.add(0);
				if (!cfg.lockedSlots.contains(1)) cfg.lockedSlots.add(1);
				cfg.save();
				cmd(mc, "clear @p");
				cmd(mc, "item replace entity @p hotbar.0 with minecraft:netherite_pickaxe");
				cmd(mc, "item replace entity @p hotbar.1 with minecraft:diamond_sword");
				cmd(mc, "give @p minecraft:gold_ore 64");
				cmd(mc, "give @p minecraft:lapis_ore 32");
				cmd(mc, "give @p minecraft:enchanted_book[minecraft:stored_enchantments={\"minecraft:efficiency\":5}] 1");
				step = 525;
				wait = 20;
			}
			case 525 -> {
				mc.gui.setScreen(new InventoryScreen(mc.player));
				step = 526;
				wait = 20;
			}
			case 526 -> {
				shot(mc, "hb-spiel-inventar.png");
				mc.gui.setScreen(new de.blazetracker.screen.HudEditScreen(null));
				step = 527;
				wait = 20;
			}
			case 527 -> {
				shot(mc, "hb-hud-editor.png");
				mc.gui.setScreen(null);
				cfg.lockedSlots.remove((Integer) 0);
				cfg.lockedSlots.remove((Integer) 1);
				cfg.areaOverride = hbArea;
				cfg.save();
				log("Handbuch-Bilder fertig");
				step = 40;
				wait = 5;
			}
			default -> {
			}
		}
	}

	/** Steht in den Suchergebnissen des Menüs mindestens ein Eintrag? (liest die Liste per Reflection) */
	static boolean resultsContain(Screen s, String q) {
		try {
			for (Field f : SettingsScreen.class.getDeclaredFields()) {
				if (!f.getName().equals("slots")) continue;
				f.setAccessible(true);
				List<?> l = (List<?>) f.get(s);
				log("  Suche „" + q + "“: " + l.size() + " Treffer" + (l.isEmpty() ? "" : " – " + l.getFirst()));
				return !l.isEmpty();
			}
		} catch (ReflectiveOperationException e) {
			log("  Suche nicht lesbar: " + e);
		}
		return false;
	}
}
