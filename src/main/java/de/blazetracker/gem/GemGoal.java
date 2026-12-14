package de.blazetracker.gem;

import de.blazetracker.BlazeConfig;
import de.blazetracker.Perf;
import de.blazetracker.Sidebar;
import de.blazetracker.UserPack;
import de.blazetracker.mixin.BossHealthOverlayAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 3.5: Verbindet die Gem-Ziel-Leiste mit dem Spiel. Liest alle 5 Ticks die Scoreboard-Zeilen rechts (nur lesen, was
 * der Spieler sowieso sieht), startet Hochzählen, Regen, Ton und Meilensteine und zeichnet den Regen über HUD und
 * Menüs. Rein optisch: keine Pakete, keine Chat-Nachrichten, keine Klicks, keine Netzwerk-Verbindung.
 */
public final class GemGoal {
	static final GemLogic LOGIC = new GemLogic();
	static final GemDisplay DISPLAY = new GemDisplay();
	static final GemRain RAIN = new GemRain(0x6E6D5A1L);
	/** Beispielwerte für die Vorschau-Knöpfe, solange kein Ziel eingetragen ist. */
	public static final long DEMO_GOAL = 121_400_000L, DEMO_VALUE = 45_000_000L;
	public static final String SOUND_COINS = "builtin:coins";

	public enum Preview { PLUS1, PLUS10, MILESTONE, GOAL }

	private static boolean started;
	private static int tick;
	// Welt-Kennung: bei jedem Welt-/Server-Wechsel ein neues Objekt (der Tracker hält so keine alte Welt fest)
	private static ClientLevel lastLevel;
	private static Object ctx = new Object();
	// Diagnose
	private static List<String> lastLines = List.of();
	private static GemNumber.Found lastFound;
	// Vorschau
	private static long previewGoal = DEMO_GOAL;
	private static boolean previewRain;
	// Bossleisten
	private static float bossOffset = -1;
	private static long bossAt;
	// Regen
	private static long rainAt, sourceAt;
	private static ItemStack[] rainItems;
	// Ton (immer höchstens einer)
	private static SimpleSoundInstance sound1, sound2;
	// Texte
	private static String reachedS = "", reachedName = null;
	private static long reachedGoal = Long.MIN_VALUE;
	// Für Tests und Diagnose
	public static int firstEvents, gainEvents, lossEvents, milestoneEvents, goalEvents, soundsPlayed;
	public static GemRain.Plan lastPlan;
	/** Zeichenzeit (CPU, ns) und Anzahl Bilder: Regen bzw. Leiste. */
	public static long rainDrawNs, barDrawNs;
	public static int rainDrawFrames, barDrawFrames;

	private GemGoal() {}

	// ================================================================== Start, Ziel

	/** Nach dem Laden der Config: letzten Wert grau anzeigen, bis das Scoreboard gelesen ist. Keine Animation. */
	public static void init() {
		BlazeConfig cfg = BlazeConfig.get();
		started = true;
		LOGIC.tracker.reset();
		LOGIC.setGoal(cfg.gemGoalPrice, cfg.gemMilestones);
		DISPLAY.snap(cfg.gemLastValue, cfg.gemGoalPrice, System.nanoTime());
		RAIN.clear();
	}

	/** Ziel aus dem Menü (oder „Nächstes Ziel“): keine Geld-Animation, die Leiste gleitet in 0,4 s; Meilensteine neu. */
	public static void setGoal(long price) {
		BlazeConfig cfg = BlazeConfig.get();
		long old = LOGIC.goal();
		price = Math.max(0, price);
		cfg.gemGoalPrice = price;
		if (price == old) return;
		cfg.gemMilestones = 0;
		LOGIC.setGoal(price, 0);
		if (price <= 0) return;
		long now = System.nanoTime();
		if (old <= 0 || DISPLAY.previewing()) DISPLAY.setGoalNow(price, now);
		else DISPLAY.goal(price, now);
	}

	/** Eingetragenes Ziel, 0 = keins. */
	public static long goal() {
		return LOGIC.goal();
	}

	/** Übernommener Wert aus dem Scoreboard, sonst der zuletzt gespeicherte, sonst -1. */
	public static long value() {
		long v = LOGIC.tracker.value();
		return v >= 0 ? v : BlazeConfig.get().gemLastValue;
	}

	// ================================================================== Lesen (Client-Tick)

	public static void tick(Minecraft mc) {
		BlazeConfig cfg = BlazeConfig.get();
		if (!started) init();
		long now = System.nanoTime();
		// Ziel von außen geändert (Config neu geladen): ohne Animation übernehmen
		if (cfg.gemGoalPrice != LOGIC.goal()) {
			LOGIC.setGoal(cfg.gemGoalPrice, cfg.gemMilestones);
			if (cfg.gemGoalPrice > 0) DISPLAY.setGoalNow(cfg.gemGoalPrice, now);
		}
		if (DISPLAY.previewOver(now)) endPreview(now);
		if (mc.player == null || mc.level == null) {
			lastLevel = null;
			return;
		}
		if (mc.level != lastLevel) {                 // Join, Welt- oder Server-Wechsel: neu anfangen, nichts feiern
			lastLevel = mc.level;
			ctx = new Object();
			RAIN.clear();
			DISPLAY.stopEffects();
		}
		if (mc.gui.hud.isHidden() && RAIN.active()) RAIN.clear();   // F1: nichts zeigen, Werte trotzdem übernehmen
		if (!cfg.gemGoalOn) return;
		if (tick++ % 5 != 0) return;
		List<String> lines = Sidebar.lines(mc);
		if (lines != lastLines) {                    // Sidebar liefert bis zu 500 ms dieselbe Liste
			lastLines = lines;
			lastFound = GemNumber.find(lines);
		}
		long reading = lastFound != null && lastFound.ok() ? lastFound.value() : -1;
		GemLogic.Result r = LOGIC.update(now / 1_000_000L, reading, ctx);
		switch (r) {
			case FIRST -> onFirst(now);
			case GAIN -> onGain(mc, cfg, now);
			case LOSS -> onLoss(mc, cfg, now);
			default -> { }
		}
		persist(cfg);
	}

	private static void onFirst(long now) {
		firstEvents++;
		RAIN.clear();
		DISPLAY.stopEffects();
		if (!DISPLAY.previewing()) DISPLAY.snap(LOGIC.tracker.value(), LOGIC.goal(), now);
	}

	private static void onGain(Minecraft mc, BlazeConfig cfg, long now) {
		gainEvents++;
		long to = LOGIC.tracker.to(), gain = LOGIC.gain(), goal = LOGIC.goal();
		endPreviewForReal(now);
		boolean show = shown(mc);
		if (show && cfg.gemAnim) DISPLAY.gain(to, gain, LOGIC.merged(), now);
		else DISPLAY.snap(to, goal, now);
		if (!show || goal <= 0) return;
		int ms = cfg.gemMilestonesOn ? LOGIC.milestone() : -1;
		if (ms > 0) {
			DISPLAY.milestone(ms, now);
			if (ms >= 100) goalEvents++;
			else milestoneEvents++;
		}
		double share = (double) gain / goal;
		GemRain.Kind kind = ms >= 100 ? GemRain.Kind.GOAL : ms > 0 ? GemRain.Kind.MILESTONE : GemRain.Kind.GAIN;
		if (cfg.gemRain) rain(mc, cfg, share, kind, false);
		if (cfg.gemSoundOn) {
			if (ms >= 100) playGoal(mc, cfg.gemVolume);
			else if (ms > 0 || !LOGIC.merged()) playGain(mc, cfg.gemSound, cfg.gemVolume, share, ms > 0);
		}
	}

	private static void onLoss(Minecraft mc, BlazeConfig cfg, long now) {
		lossEvents++;
		long to = LOGIC.tracker.to(), from = LOGIC.tracker.from();
		endPreviewForReal(now);
		if (shown(mc) && cfg.gemAnim) DISPLAY.loss(to, from - to, cfg.gemShowLoss, now);
		else DISPLAY.snap(to, LOGIC.goal(), now);
	}

	/** Leiste gerade wirklich zu sehen (an, Ziel da, Bereich, kein F1)? Sonst nur Werte übernehmen. */
	private static boolean shown(Minecraft mc) {
		return !mc.gui.hud.isHidden() && GemBar.INSTANCE.visible();
	}

	/** Wert und gefeierte Meilensteine merken (gebündelt gespeichert). */
	private static void persist(BlazeConfig cfg) {
		long v = LOGIC.tracker.value();
		boolean dirty = false;
		if (v >= 0 && v != cfg.gemLastValue) {
			cfg.gemLastValue = v;
			dirty = true;
		}
		if (LOGIC.doneMask() != cfg.gemMilestones) {
			cfg.gemMilestones = LOGIC.doneMask();
			dirty = true;
		}
		if (dirty) cfg.saveLater();
	}

	/** Verbindung getrennt: alles Laufende beenden. */
	public static void onDisconnect() {
		lastLevel = null;
		ctx = new Object();
		RAIN.clear();
		DISPLAY.stopEffects();
		stopSound(Minecraft.getInstance());
	}

	// ================================================================== Vorschau (ändert nie den echten Wert)

	/** „▶ +1 % testen“ usw.: zeigt Hochzählen, Regen, Ton und Banner wie echt – der echte Wert bleibt unverändert. */
	public static void preview(Minecraft mc, Preview p) {
		BlazeConfig cfg = BlazeConfig.get();
		long goal = cfg.gemGoalPrice > 0 ? cfg.gemGoalPrice : DEMO_GOAL;
		long real = value();
		long base = cfg.gemGoalPrice > 0 && real >= 0 && real < goal * 0.88 ? real : goal == DEMO_GOAL ? DEMO_VALUE : goal * 37 / 100;
		long from, to;
		int ms = -1;
		switch (p) {
			case PLUS1 -> {
				from = base;
				to = from + Math.max(1, goal / 100);
			}
			case PLUS10 -> {
				from = base;
				to = from + Math.max(1, goal / 10);
			}
			case MILESTONE -> {
				from = goal * 48 / 100;
				to = goal * 52 / 100;
				ms = 50;
			}
			default -> {
				from = goal * 96 / 100;
				to = goal + goal / 50;
				ms = 100;
			}
		}
		long now = System.nanoTime();
		previewGoal = goal;
		RAIN.clear();
		DISPLAY.stopEffects();
		DISPLAY.previewStart(from, goal, now);
		if (cfg.gemAnim) DISPLAY.gain(to, to - from, false, now);
		else DISPLAY.snap(to, goal, now);
		if (ms > 0 && cfg.gemMilestonesOn) DISPLAY.milestone(ms, now);
		boolean milestones = ms > 0 && cfg.gemMilestonesOn;
		double share = (double) (to - from) / goal;
		GemRain.Kind kind = !milestones ? GemRain.Kind.GAIN : ms >= 100 ? GemRain.Kind.GOAL : GemRain.Kind.MILESTONE;
		previewRain = true;
		if (cfg.gemRain) rain(mc, cfg, share, kind, true);
		if (cfg.gemSoundOn) {
			if (milestones && ms >= 100) playGoal(mc, cfg.gemVolume);
			else playGain(mc, cfg.gemSound, cfg.gemVolume, share, milestones);
		}
	}

	/** Vorschau läuft (Anzeige zeigt Beispielwerte)? */
	public static boolean previewing() {
		return DISPLAY.previewing();
	}

	/** Nach der Vorschau ruhig zurück auf den echten Stand. */
	private static void endPreview(long now) {
		DISPLAY.previewEnd(value(), LOGIC.goal(), now);
		previewRain = false;
	}

	/** Ein echtes Ereignis kommt während der Vorschau: Vorschau sofort beenden, vom echten alten Wert weiter. */
	private static void endPreviewForReal(long now) {
		if (!DISPLAY.previewing()) return;
		DISPLAY.cancelPreview();
		DISPLAY.stopEffects();
		RAIN.clear();
		previewRain = false;
		DISPLAY.snap(LOGIC.tracker.from(), LOGIC.goal(), now);
	}

	// ================================================================== Für die Leiste

	public static GemDisplay display() {
		return DISPLAY;
	}

	/** Ziel, das die Leiste zeigt (in der Vorschau ggf. das Beispiel-Ziel). */
	public static long goalForView() {
		if (DISPLAY.previewing()) return previewGoal;
		long g = LOGIC.goal();
		return g > 0 ? g : DEMO_GOAL;
	}

	public static boolean knownForView() {
		return DISPLAY.known();
	}

	/** Gems-Zeile gerade nicht im Scoreboard (oder noch nie gelesen, nur gespeicherter Wert) → grau mit „zuletzt“. */
	public static boolean staleForView() {
		return !DISPLAY.previewing() && DISPLAY.known() && (LOGIC.tracker.value() < 0 || LOGIC.tracker.stale());
	}

	public static double valueForView(long now) {
		return DISPLAY.value(now);
	}

	public static double fillForView(long now) {
		return DISPLAY.fill(now);
	}

	public static boolean reachedForView(long now) {
		return DISPLAY.known() && DISPLAY.value(now) >= goalForView() - 0.5;
	}

	/** Überschrift: eigener Name oder „Gem-Ziel“. */
	public static String headerText() {
		String n = DISPLAY.previewing() && LOGIC.goal() <= 0 ? "" : BlazeConfig.get().gemGoalName;
		return n == null || n.isBlank() ? "Gem-Ziel" : n;
	}

	/** Zweite Zeile im „Ziel erreicht“-Banner: „Mine Stufe 8 ist bezahlbar!“ bzw. „121,4 Mio Gems geschafft!“. */
	public static String goalReachedLine() {
		String name = DISPLAY.previewing() && LOGIC.goal() <= 0 ? "" : BlazeConfig.get().gemGoalName;
		if (name == null) name = "";
		long goal = goalForView();
		if (!name.equals(reachedName) || goal != reachedGoal) {
			reachedName = name;
			reachedGoal = goal;
			reachedS = name.isBlank() ? GemNumber.format(goal) + " Gems geschafft!" : name.strip() + " ist bezahlbar!";
		}
		return reachedS;
	}

	// ================================================================== Bossleisten

	/** Wie weit die Leiste auf der Standard-Position nach unten rutscht (weich). */
	public static float bossOffset() {
		return Math.max(0, bossOffset);
	}

	/** Einmal pro Bild: Ziel-Abstand aus den sichtbaren Bossleisten, weich angeglichen. */
	public static void updateBossOffset(Minecraft mc, int screenH) {
		long now = System.nanoTime();
		BlazeConfig cfg = BlazeConfig.get();
		int n = cfg.gemAvoidBossbars && GemBar.INSTANCE.autoPos() ? bossBars(mc, screenH) : 0;
		float target = GemDisplay.bossOffset(n);
		if (bossOffset < 0) {
			bossOffset = target;
		} else {
			float dt = Math.clamp((now - bossAt) / 1e9f, 0f, 0.1f);
			bossOffset += (target - bossOffset) * (1 - (float) Math.exp(-14 * dt));
			if (Math.abs(target - bossOffset) < 0.05f) bossOffset = target;
		}
		bossAt = now;
	}

	/** So viele Bossleisten zeichnet Minecraft gerade (ab y = 12, je 19 px, bis ein Drittel der Höhe). */
	public static int bossBars(Minecraft mc, int screenH) {
		try {
			int size = ((BossHealthOverlayAccessor) mc.gui.hud.getBossOverlay()).blazetracker$getEvents().size();
			return GemDisplay.visibleBossBars(size, screenH);
		} catch (RuntimeException e) {
			return 0;
		}
	}


	// ================================================================== Regen

	/** Die Leiste meldet jedes Bild, wo sie steht (dort fängt der Regen an). */
	public static void source(float x0, float x1, float y, float scale, int sw, int sh) {
		RAIN.source(x0, x1, y, sw, sh, scale);
		sourceAt = System.nanoTime();
	}

	private static boolean menuOpen(Minecraft mc) {
		return mc.gui.screen() != null && !(mc.gui.screen() instanceof ChatScreen);
	}

	private static void rain(Minecraft mc, BlazeConfig cfg, double share, GemRain.Kind kind, boolean preview) {
		boolean menu = menuOpen(mc) && !preview;
		if (menu && !cfg.gemRainMenus) return;
		GemRain.Plan p = GemRain.plan(share, kind, cfg.gemAmount, Perf.low(), menu);
		lastPlan = p;
		if (p.items() <= 0) return;
		float seconds = switch (kind) {
			case GOAL -> 1.6f;
			case MILESTONE -> 1.1f;
			default -> 0.35f + 0.5f * Math.min(1f, p.items() / 60f);
		};
		RAIN.queue(p.items(), p.blocks(), p.wide(), seconds);
	}

	public static int rainAlive() {
		return RAIN.aliveCount();
	}

	public static boolean rainActive() {
		return RAIN.active();
	}

	/**
	 * Regen zeichnen – als Letztes über HUD bzw. Menü, pro Bild genau einmal (HUD ohne Menü, sonst der Screen-Haken).
	 * Bei offenem Menü nur, wenn „Regen auch über Menüs“ an ist (Vorschau im Menü immer).
	 */
	public static void drawTop(GuiGraphicsExtractor g, Minecraft mc) {
		long now = System.nanoTime();
		float dt = rainAt == 0 ? 0 : (now - rainAt) / 1e9f;
		rainAt = now;
		if (!RAIN.active()) {
			previewRain = false;
			return;
		}
		if (mc.gui.hud.isHidden() && mc.gui.screen() == null) {
			RAIN.clear();
			return;
		}
		BlazeConfig cfg = BlazeConfig.get();
		int w = g.guiWidth(), h = g.guiHeight();
		// Leiste wird gerade nicht gezeichnet → Regen aus der Standard-Position oben mittig
		if (now - sourceAt > 500_000_000L) RAIN.source(w / 2f - 96, w / 2f + 96, GemBar.TOP + bossOffset() + 46 + GemBar.RAIN_GAP, w, h, 1f);
		boolean menu = menuOpen(mc);
		RAIN.protectCenter(!menu);
		RAIN.fall(switch (cfg.gemFall) {
			case "HALF" -> GemRain.Fall.HALF;
			case "FULL" -> GemRain.Fall.FULL;
			default -> GemRain.Fall.SHORT;
		});
		RAIN.cap(Perf.low() ? GemRain.MAX_LOW : GemRain.MAX);
		RAIN.step(dt);
		if (menu && !cfg.gemRainMenus && !previewRain) return;
		g.nextStratum();                             // über allem, auch über Text im Menü
		Matrix3x2fStack pose = g.pose();
		for (int i = 0; i < GemRain.MAX; i++) {
			if (!RAIN.alive[i]) continue;
			float s = RAIN.drawScale(i);
			if (s < 0.05f) continue;
			pose.pushMatrix();
			pose.translate(RAIN.x[i], RAIN.y[i]);
			pose.rotate(RAIN.rot[i]);
			pose.scale(s, s);
			g.item(rainStack(RAIN.kind[i]), -8, -8);
			pose.popMatrix();
		}
		// Glitzer-Sterne (gezeichnet, kein Schriftzeichen) über den Items
		g.nextStratum();
		for (int i = 0; i < GemRain.MAX; i++) {
			if (!RAIN.alive[i]) continue;
			float sp = RAIN.sparkleAmount(i);
			if (sp <= 0) continue;
			float s = RAIN.drawScale(i);
			GemBar.star(g, pose, RAIN.x[i] + 5 * s, RAIN.y[i] - 5 * s, 0.6f * sp * Math.max(0.6f, s), GemBar.argb(sp, 0xFFFFF0));
		}
		rainDrawNs += System.nanoTime() - now;
		rainDrawFrames++;
	}

	/** Items erst beim ersten Zeichnen anlegen (nie statisch beim Laden der Klasse). */
	private static ItemStack rainStack(int kind) {
		if (rainItems == null) rainItems = new ItemStack[]{new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.EMERALD),
				new ItemStack(Items.DIAMOND), new ItemStack(Items.GOLD_NUGGET), new ItemStack(Items.GOLD_BLOCK),
				new ItemStack(Items.EMERALD_BLOCK), new ItemStack(Items.DIAMOND_BLOCK)};
		return rainItems[Math.clamp(kind, 0, rainItems.length - 1)];
	}

	// ================================================================== Ton

	/** Wählbare Töne für Anstiege: Münzen (XP + Amethyst), Level-up + Pling, Glocke und eigene .ogg-Dateien. */
	public static List<String> soundKeys() {
		List<String> l = new ArrayList<>();
		l.add(SOUND_COINS);
		l.add("builtin:pling");
		l.add("builtin:bell");
		for (String f : UserPack.soundFiles()) l.add("file:" + f);
		return l;
	}

	public static String soundLabel(String key) {
		return switch (key == null ? "" : key) {
			case SOUND_COINS -> "Münzen (XP + Amethyst)";
			case "builtin:pling" -> "Level-up + Pling";
			case "builtin:bell" -> "Glocke";
			default -> key != null && key.startsWith("file:") ? key.substring(5) + ".ogg" : "Münzen (XP + Amethyst)";
		};
	}

	/** Je größer der Gewinn (Anteil am Ziel), desto höher der Ton: 0,85 … 1,4. */
	public static float pitchFor(double share) {
		if (!(share > 0)) return 0.85f;
		double x = Math.log10(Math.max(share, 0.0005) / 0.0005) / Math.log10(0.1 / 0.0005);
		return (float) (0.85 + 0.55 * Math.clamp(x, 0, 1));
	}

	/** Ton für einen Anstieg (auch „Ton testen“). Ein laufender Ton wird vorher beendet. */
	public static void playGain(Minecraft mc, String key, int volumePercent, double share, boolean milestone) {
		stopSound(mc);
		float vol = Math.clamp(volumePercent, 0, 100) / 100f;
		if (vol <= 0) return;
		var sm = mc.getSoundManager();
		float pitch = Math.min(2f, pitchFor(share) + (milestone ? 0.15f : 0f));
		String k = key == null || key.isEmpty() ? SOUND_COINS : key;
		switch (k) {
			case SOUND_COINS -> {
				SoundEvent own = UserPack.soundEvent("gems");                     // eigene gems.ogg hat Vorrang
				if (own != null) {
					sound1 = SimpleSoundInstance.forUI(own, 1.0f, vol);
				} else {
					sound1 = SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, pitch, 0.7f * vol);
					sound2 = SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, Math.min(2f, pitch * 1.1f), vol);
				}
			}
			case "builtin:pling" -> {
				sound1 = SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, Math.min(2f, pitch * 1.2f), 0.6f * vol);
				sound2 = SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), Math.min(2f, pitch * 1.4f), vol);
			}
			case "builtin:bell" -> sound1 = SimpleSoundInstance.forUI(SoundEvents.BELL_BLOCK, Math.min(2f, pitch * 1.1f), vol);
			default -> {
				SoundEvent ev = k.startsWith("file:") ? UserPack.soundEvent(k.substring(5)) : null;
				if (ev == null) return;
				sound1 = SimpleSoundInstance.forUI(ev, 1.0f, vol);
			}
		}
		if (sound1 != null) sm.play(sound1);
		if (sound2 != null) sm.play(sound2);
		soundsPlayed++;
	}

	/** Festlicher Ton für „Ziel erreicht“: eigene goal.ogg, sonst Level-up + Glocke. */
	public static void playGoal(Minecraft mc, int volumePercent) {
		stopSound(mc);
		float vol = Math.clamp(volumePercent, 0, 100) / 100f;
		if (vol <= 0) return;
		var sm = mc.getSoundManager();
		SoundEvent own = UserPack.soundEvent("goal");
		if (own != null) {
			sound1 = SimpleSoundInstance.forUI(own, 1.0f, vol);
		} else {
			sound1 = SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1.0f, vol);
			sound2 = SimpleSoundInstance.forUI(SoundEvents.BELL_BLOCK, 1.3f, 0.8f * vol);
		}
		sm.play(sound1);
		if (sound2 != null) sm.play(sound2);
		soundsPlayed++;
	}

	private static void stopSound(Minecraft mc) {
		var sm = mc.getSoundManager();
		if (sound1 != null) sm.stop(sound1);
		if (sound2 != null) sm.stop(sound2);
		sound1 = sound2 = null;
	}

	// ================================================================== Diagnose

	/** Was gerade gelesen wird – für die Menü-Seite (liest selbst, auch wenn das Modul aus ist). */
	public static List<String> diagnosis(Minecraft mc) {
		List<String> out = new ArrayList<>();
		if (mc.level == null) {
			out.add("Nicht auf einem Server – kein Scoreboard zu sehen");
			return out;
		}
		List<String> lines = Sidebar.lines(mc);
		if (lines.isEmpty()) {
			out.add("Rechts ist gerade kein Scoreboard zu sehen");
			return out;
		}
		GemNumber.Found f = GemNumber.find(lines);
		if (f == null) {
			out.add("Keine Zeile mit ‚Gems‘ gefunden. Scoreboard rechts:");
			for (int i = 0; i < Math.min(lines.size(), 16); i++) out.add("  " + shorten(lines.get(i), 38));
		} else if (!f.ok()) {
			out.add("Zeile ‚" + shorten(f.line(), 38) + "‘ gefunden, aber keine Zahl lesbar");
		} else {
			out.add("Scoreboard: ‚" + shorten(f.line(), 38) + "‘ → " + GemNumber.format(f.value()));
			if (LOGIC.tracker.pending()) out.add("Neuer Wert wird gerade bestätigt …");
		}
		return out;
	}

	static String shorten(String s, int max) {
		s = s == null ? "" : s.strip();
		return s.length() <= max ? s : s.substring(0, max - 1) + "…";
	}
}
