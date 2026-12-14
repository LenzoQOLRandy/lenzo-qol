package de.blazetracker.anim;

import de.blazetracker.Areas;
import de.blazetracker.BlazeConfig;
import de.blazetracker.BookLevels;
import de.blazetracker.EnchantWiki;
import de.blazetracker.ItemHighlight;
import de.blazetracker.Perf;
import de.blazetracker.UserPack;
import de.blazetracker.WikiData;
import de.blazetracker.books.BookColor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.object.book.BookModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix3x2fStack;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * 3.3: Große Animation, wenn auf den Islands ein gewähltes Buch (Standard: Löwenherz, Seelenschild) ins Inventar
 * kommt: Bass-Drop, ein Buch ploppt auf, klappt auf und blättert, Schätze fliegen heraus, darüber „+ II Löwenherz“
 * in der Buchfarbe.
 * <p>Rein optisch: kein Screen, fängt keine Eingaben ab, sendet nichts. Mit F1 unsichtbar, bei Weltwechsel/Tod weg.
 */
public final class BookAnimation {
	/** Wählbare Insel-Rüstungs-Verzauberungen (Wiki). */
	public static final List<String> ISLAND_BOOKS = List.of("Heilkraut", "Kriegsbund", "Löwenherz", "Seelenschild",
			"Bollwerk", "Erdwall", "Sturkopf");
	public static final String SOUND_BASSDROP = "builtin:bassdrop";

	private static final Identifier BOOK_TEXTURE = Identifier.withDefaultNamespace("textures/entity/enchantment/enchanting_table_book.png");
	private static final SoundEvent BASSDROP = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("blazetracker", "bassdrop"));
	/** Goldbarren, Goldblock, Diamantblock, Smaragdblock – einmal angelegt, erst beim ersten Zeichnen
	 *  (beim Laden der Klasse sind die Item-Daten im Titelbildschirm noch nicht fertig). */
	private static ItemStack[] treasure;

	/** Ein gestartetes oder wartendes Buch. */
	private record Entry(String title, int rgb) {}

	private static final ArrayDeque<Entry> QUEUE = new ArrayDeque<>();
	private static final BookTrigger TRIGGER = new BookTrigger();
	private static final Particles PARTICLES = new Particles(0x1EB0_0C5L);
	private static final List<BookTrigger.Book> SNAPSHOT = new ArrayList<>();

	private static BookModel model;
	private static Entry current;
	private static long startNanos, lastFrameNanos;
	private static double duration;
	private static int burstsDone;
	private static int tick;
	private static ClientLevel lastLevel;
	private static boolean wasDead;
	private static SimpleSoundInstance sound;
	/** Für den Client-Test: Animationen seit Start und letzter Titel. */
	static int started;
	static String lastTitle = "";

	private BookAnimation() {}

	// ------------------------------------------------------------------ Auslöser

	/** 20× pro Sekunde; das Inventar wird 4× pro Sekunde verglichen. */
	public static void tick(Minecraft mc) {
		long nowMs = System.currentTimeMillis();
		if (mc.player == null || mc.level == null) {
			lastLevel = null;
			cancel();
			return;
		}
		if (mc.level != lastLevel) {                 // Join oder Weltwechsel
			lastLevel = mc.level;
			TRIGGER.reset(nowMs);
			cancel();
		}
		boolean dead = mc.player.isDeadOrDying();
		if (dead && !wasDead) {
			TRIGGER.reset(nowMs);
			cancel();
		}
		wasDead = dead;
		if (tick++ % 5 != 0) return;
		BlazeConfig cfg = BlazeConfig.get();
		SNAPSHOT.clear();
		BookTrigger.Rules rules = new BookTrigger.Rules(cfg.bookAnimBooks, cfg.bookAnimMinLevel);
		var inv = mc.player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) add(inv.getItem(i), rules);
		add(mc.player.containerMenu.getCarried(), rules);
		boolean areaOk = cfg.bookAnimAnywhere || Areas.current() == Areas.Area.ISLAND;
		var screen = mc.gui.screen();
		boolean excluded = screen instanceof AbstractContainerScreen<?> && !(screen instanceof InventoryScreen)
				&& !(screen instanceof CreativeModeInventoryScreen) && BookTrigger.excludedTitle(screen.getTitle().getString());
		List<BookTrigger.Book> gained = TRIGGER.update(SNAPSHOT, nowMs, areaOk, excluded || dead, rules);
		if (!cfg.bookAnim) return;
		for (BookTrigger.Book b : gained) enqueue(b);
	}

	/** Ein Stack → je Stück ein Eintrag; bei mehreren Verzauberungen die gewählte mit der höchsten Stufe. */
	private static void add(ItemStack st, BookTrigger.Rules rules) {
		if (st == null || st.isEmpty() || !st.is(Items.ENCHANTED_BOOK)) return;
		BookLevels.Data d = BookLevels.of(st);
		if (d.enchants().isEmpty()) return;
		BookLevels.Ench pick = null;
		for (BookLevels.Ench e : d.enchants()) {
			BookTrigger.Book b = new BookTrigger.Book(e.name(), e.level(), 0);
			if (rules.matches(b) && (pick == null || e.level() > pick.level())) pick = e;
		}
		if (pick == null) pick = d.best();
		int rgb = BookColor.pick(BookColor.Mode.BOOK, pick.textColor(), pick.color());
		BookTrigger.Book b = new BookTrigger.Book(pick.name(), pick.level(), rgb);
		for (int i = 0; i < st.getCount(); i++) SNAPSHOT.add(b);
	}

	public static void enqueue(BookTrigger.Book b) {
		if (QUEUE.size() >= AnimTimeline.MAX_QUEUE) return;
		QUEUE.add(new Entry(title(b.name(), b.level()), b.rgb()));
	}

	/** „+ II Löwenherz“. */
	public static String title(String name, int level) {
		return BookTrigger.title(name, level);
	}

	/** Knopf „Vorschau“ im Menü: sofort „+ II Löwenherz“, mit Ton (laufende/wartende werden ersetzt). */
	public static void preview() {
		QUEUE.clear();
		current = null;
		WikiData.Enchant w = EnchantWiki.find("Löwenherz", null);
		int rarity = w != null ? w.rarityColor & 0xFFFFFF : 0x55FFFF;
		QUEUE.add(new Entry(title("Löwenherz", 2), BookColor.pick(BookColor.Mode.BOOK, -1, rarity)));
	}

	/** Abbrechen (Weltwechsel, Tod, Trennen). */
	public static void cancel() {
		QUEUE.clear();
		current = null;
		PARTICLES.clear();
		if (sound != null) Minecraft.getInstance().getSoundManager().stop(sound);
		sound = null;
	}

	public static boolean active() {
		return current != null || !QUEUE.isEmpty();
	}

	// ------------------------------------------------------------------ Ton

	/** Alle wählbaren Töne: Bass-Drop, dann die vom Item-Highlight (inkl. „Kein Ton“ und eigener .ogg). */
	public static List<String> soundKeys() {
		List<String> l = new ArrayList<>();
		l.add(SOUND_BASSDROP);
		l.addAll(ItemHighlight.soundKeys());
		return l;
	}

	public static String soundLabel(String key) {
		return SOUND_BASSDROP.equals(key) ? "Bass-Drop" : ItemHighlight.soundLabel(key);
	}

	/** Ton abspielen (auch „Ton testen“). */
	public static void playSound(Minecraft mc, String key, int volumePercent) {
		var sm = mc.getSoundManager();
		if (sound != null) sm.stop(sound);
		sound = null;
		float vol = Math.clamp(volumePercent, 0, 100) / 100f;
		if (vol <= 0 || key == null || key.isEmpty()) return;
		SoundEvent ev;
		float pitch = 1.0f;
		switch (key) {
			case SOUND_BASSDROP -> {
				SoundEvent own = UserPack.soundEvent("bassdrop");                    // eigene bassdrop.ogg hat Vorrang
				ev = own != null ? own : sm.getSoundEvent(BASSDROP.location()) != null ? BASSDROP : null;
				if (ev == null) {                                                    // Notlösung aus Vanilla-Tönen
					ev = SoundEvents.NOTE_BLOCK_BASS.value();
					pitch = 0.5f;
				}
			}
			case "builtin:legendary" -> {
				SoundEvent own = UserPack.soundEvent("legendary");                   // wie beim Item-Highlight
				ev = own != null ? own : sm.getSoundEvent(ItemHighlight.BUILTIN_LEGENDARY.location()) != null
						? ItemHighlight.BUILTIN_LEGENDARY : SoundEvents.ANVIL_LAND;
			}
			case "builtin:pling" -> {
				ev = SoundEvents.PLAYER_LEVELUP;
				pitch = 1.4f;
				sm.play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 2.0f, vol));
			}
			case "builtin:anvil" -> ev = SoundEvents.ANVIL_LAND;
			case "builtin:bell" -> ev = SoundEvents.BELL_BLOCK;
			default -> {
				if (!key.startsWith("file:")) return;
				ev = UserPack.soundEvent(key.substring(5));
				if (ev == null) return;
			}
		}
		sound = SimpleSoundInstance.forUI(ev, pitch, vol);
		sm.play(sound);
	}

	// ------------------------------------------------------------------ Zeichnen

	/** HUD (kein Menü offen) bzw. nach dem Menü; pro Bild genau einmal. */
	public static void draw(GuiGraphicsExtractor g, Minecraft mc) {
		if (current == null && QUEUE.isEmpty()) return;
		if (mc.gui.hud.isHidden()) return;                 // F1
		long now = System.nanoTime();
		BlazeConfig cfg = BlazeConfig.get();
		if (current == null) start(mc, cfg, now);
		double t = (now - startNanos) / 1e9;
		AnimTimeline.Frame f = AnimTimeline.at(t, duration);
		if (f.done()) {
			current = null;
			PARTICLES.clear();
			if (!QUEUE.isEmpty()) draw(g, mc);
			return;
		}
		float dt = lastFrameNanos == 0 ? 0 : (now - lastFrameNanos) / 1e9f;
		lastFrameNanos = now;
		boolean low = Perf.low();
		float sz = Math.clamp(cfg.bookAnimSize, 50, 150) / 100f;
		// Wellen nachholen, die fällig sind
		int total = AnimTimeline.itemCount(cfg.bookAnimAmount, low);
		while (burstsDone < AnimTimeline.BURST_AT.length && t >= AnimTimeline.burstTime(burstsDone, duration)) {
			PARTICLES.burst(AnimTimeline.burstCount(burstsDone, total), sz);
			burstsDone++;
		}
		PARTICLES.step(dt, 1f);

		int w = g.guiWidth(), h = g.guiHeight();
		// Alles (Titel oben bis Buchunterkante ≈ 170 Einheiten) muss auf den Bildschirm passen – auch bei GUI 4
		sz *= Math.min(1f, (h - 12) / 170f);
		int cx = w / 2;
		int cy = h / 2 + Math.round(12 * sz);
		float a = (float) f.alpha();
		int rgb = current.rgb() & 0xFFFFFF;
		Matrix3x2fStack pose = g.pose();

		if (cfg.bookAnimDim) g.fill(0, 0, w, h, argb(0.25f * a, 0));
		drawGlow(g, pose, cx, cy, sz, (float) f.bookScale(), a, rgb, t, low);

		// Buch (Zaubertisch-Modell): Rechteck fest, nur die Größe ändert sich
		if (f.bookScale() > 0.02 && a > 0.02) {
			if (model == null) model = new BookModel(mc.getEntityModels().bakeLayer(ModelLayers.BOOK));
			int bw = Math.round(190 * sz), bh = Math.round(140 * sz);
			g.book(model, BOOK_TEXTURE, (float) (150 * sz * f.bookScale()), (float) f.open(), (float) f.flip(),
					cx - bw / 2, cy - bh / 2, cx + bw / 2, cy + bh / 2);
		}

		drawTreasure(g, pose, cx, cy, sz);
		drawSparks(g, pose, cx, cy, sz, a, t);
		drawTitle(g, mc.font, pose, cx, cy - Math.round(84 * sz), sz, f, a, rgb);
	}

	private static void start(Minecraft mc, BlazeConfig cfg, long now) {
		int waiting = QUEUE.size();                       // inkl. diesem
		current = QUEUE.poll();
		duration = AnimTimeline.duration(cfg.bookAnimDuration, waiting);
		startNanos = now;
		lastFrameNanos = 0;
		burstsDone = 0;
		PARTICLES.clear();
		started++;
		lastTitle = current.title();
		playSound(mc, cfg.bookAnimSound, cfg.bookAnimVolume);
	}

	/** Weicher Schein in der Buchfarbe und langsam drehende Lichtstrahlen (Strahlen nicht im Leistungsmodus). */
	private static void drawGlow(GuiGraphicsExtractor g, Matrix3x2fStack pose, int cx, int cy, float sz, float scale,
	                             float a, int rgb, double t, boolean low) {
		float s = Math.min(1f, scale) * sz;
		if (s <= 0.01f) return;
		pose.pushMatrix();
		pose.translate(cx, cy);
		if (!low) {
			pose.pushMatrix();
			pose.rotate((float) (t * 0.35));
			int len = Math.round(170 * s);
			for (int i = 0; i < 12; i++) {
				pose.rotate((float) (Math.PI * 2 / 12));
				int half = Math.max(2, Math.round((i % 2 == 0 ? 10 : 5) * s));
				g.fillGradient(-half, -len, half, 0, argb(0, rgb), argb(0.38f * a, rgb));
			}
			pose.popMatrix();
		}
		// Schein: übereinander gedrehte, halb durchsichtige Quadrate (innen heller)
		for (int i = 0; i < 6; i++) {
			int r = Math.round((88 - i * 13) * s);
			pose.pushMatrix();
			pose.rotate((float) (i * Math.PI / 12 + t * 0.2));
			g.fill(-r, -r, r, r, argb(0.07f * a, rgb));
			pose.popMatrix();
		}
		pose.popMatrix();
	}

	private static void drawTreasure(GuiGraphicsExtractor g, Matrix3x2fStack pose, int cx, int cy, float sz) {
		if (treasure == null) treasure = new ItemStack[]{new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.GOLD_BLOCK),
				new ItemStack(Items.DIAMOND_BLOCK), new ItemStack(Items.EMERALD_BLOCK)};
		Particles p = PARTICLES;
		for (int i = 0; i < Particles.MAX; i++) {
			if (!p.alive[i]) continue;
			float sc = p.scale[i] * sz * p.alpha(i);       // Items können nicht durchsichtig werden → schrumpfen
			if (sc < 0.05f) continue;
			pose.pushMatrix();
			pose.translate(cx + p.x[i], cy + p.y[i]);
			pose.rotate(p.rot[i]);
			pose.scale(sc, sc);
			g.item(treasure[p.kind[i]], -8, -8);
			pose.popMatrix();
		}
	}

	/** Ein paar Funken (gezeichnete Vierzack-Sterne, kein Schriftzeichen) rund ums Buch, die aufblitzen. */
	private static void drawSparks(GuiGraphicsExtractor g, Matrix3x2fStack pose, int cx, int cy, float sz,
	                               float a, double t) {
		for (int i = 0; i < 9; i++) {
			double phase = t * 2.2 + i * 0.37;
			double tw = Math.sin(phase * Math.PI);
			if (tw <= 0.15) continue;
			double ang = i * 2.399 + Math.floor(phase) * 0.9;       // springt nach jedem Aufblitzen weiter
			double rad = (70 + (i * 23) % 45) * sz;
			pose.pushMatrix();
			pose.translate((float) (cx + Math.cos(ang) * rad), (float) (cy + Math.sin(ang) * rad * 0.75));
			float k = (float) (0.8 + tw * 0.8) * sz;
			pose.scale(k, k);
			int col = argb((float) tw * a, i % 3 == 0 ? 0xFFF4B0 : 0xFFFFFF);
			if (col >>> 24 != 0) {
				g.fill(-1, -5, 1, 5, col);                  // senkrechter Zacken
				g.fill(-5, -1, -1, 1, col);                 // waagrechte Zacken
				g.fill(1, -1, 5, 1, col);
				pose.rotate((float) (Math.PI / 4));
				g.fill(-2, -2, 2, 2, col);                  // Kern
			}
			pose.popMatrix();
		}
	}

	private static void drawTitle(GuiGraphicsExtractor g, Font font, Matrix3x2fStack pose, int cx, int y, float sz,
	                              AnimTimeline.Frame f, float a, int rgb) {
		float ta = (float) f.titleAlpha() * a;
		if (ta < 0.04f || f.titleScale() <= 0.01) return;
		String text = current.title();
		float k = (float) (2.75 * sz * f.titleScale());
		int tw = font.width(text);
		pose.pushMatrix();
		pose.translate(cx, y);
		pose.scale(k, k);
		int x0 = -tw / 2, y0 = -4;
		if (BookColor.isDark(rgb)) {
			int halo = argb(0.82f * ta, 0xE8E8E8);
			g.text(font, text, x0 - 1, y0, halo, false);
			g.text(font, text, x0 + 1, y0, halo, false);
			g.text(font, text, x0, y0 - 1, halo, false);
			g.text(font, text, x0, y0 + 1, halo, false);
			g.text(font, text, x0, y0, argb(ta, rgb), false);
		} else {
			g.text(font, text, x0, y0, argb(ta, rgb), true);
		}
		pose.popMatrix();
		// Glanz-Streifen: ein schmales Fenster läuft einmal über den Titel und zeigt ihn dort fast weiß
		if (f.shine() >= 0) {
			float full = tw * k;
			float band = 7 * sz * 2.75f / 2;
			float bx = cx - full / 2 - band + (float) f.shine() * (full + 2 * band);
			int top = Math.round(y - 6 * k), bottom = Math.round(y + 6 * k);
			g.enableScissor(Math.round(bx - band), top, Math.round(bx + band), bottom);
			pose.pushMatrix();
			pose.translate(cx, y);
			pose.scale(k, k);
			g.text(font, text, x0, y0, argb(0.85f * ta, 0xFFFFFF), false);
			pose.popMatrix();
			g.disableScissor();
		}
	}

	/** Farbe mit Deckkraft; sehr kleine Werte werden ganz weggelassen (Minecraft würde sie sonst deckend zeichnen). */
	private static int argb(float alpha, int rgb) {
		int al = Math.round(Math.clamp(alpha, 0f, 1f) * 255);
		if (al < 5) al = 0;
		return (al << 24) | (rgb & 0xFFFFFF);
	}

	// ------------------------------------------------------------------ Test-Hilfen

	/** Für den Client-Test: Zeit der laufenden Animation in Sekunden, -1 = keine. */
	public static double elapsed() {
		return current == null ? -1 : (System.nanoTime() - startNanos) / 1e9;
	}

	public static int startedCount() {
		return started;
	}

	public static String lastTitle() {
		return lastTitle;
	}

	public static int itemsInFlight() {
		return PARTICLES.aliveCount();
	}
}
