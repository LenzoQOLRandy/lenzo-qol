package de.blazetracker;

import de.blazetracker.mixin.AbstractContainerScreenAccessor;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Item-Highlight: frei einstellbare Regeln („XP-Flaschen“, „Legendäre Case“ …).
 * Treffer leuchten in Kisten in RGB oder einer festen Farbe, beim Öffnen kommt ein Hinweis und optional ein Ton,
 * der sich wiederholen kann – es läuft immer nur ein Ton, eine neue Kiste startet ihn von vorn.
 */
public final class ItemHighlight {
	private static final Pattern CASE_WORD = Pattern.compile("\\bcase\\b");
	public static final SoundEvent BUILTIN_LEGENDARY = SoundEvent.createVariableRangeEvent(
			Identifier.fromNamespaceAndPath("blazetracker", "legendary"));
	/** Auswahl im Menü: Schlüssel und Anzeigename der eingebauten Töne. */
	public static final String[][] BUILTIN = {
			{"", "Kein Ton"}, {"builtin:legendary", "Legendär-Alarm"}, {"builtin:pling", "Level-up + Pling"},
			{"builtin:anvil", "Amboss"}, {"builtin:bell", "Glocke"}};

	/** Der gerade laufende Ton (immer höchstens einer). */
	private static SimpleSoundInstance current;

	private ItemHighlight() {}

	// ------------------------------------------------------------------ Treffer

	/** Für den Case-Tracker: Drachenei oder Name enthält das Wort „Case“. */
	public static boolean isCase(ItemStack st) {
		if (st.isEmpty()) return false;
		if (st.is(Items.DRAGON_EGG)) return true;
		String n = ChatFormatting.stripFormatting(st.getHoverName().getString());
		return n != null && CASE_WORD.matcher(n.toLowerCase(Locale.ROOT)).find();
	}

	/** Passt der Stack zu einer der durch „;“ getrennten Angaben der Regel? */
	public static boolean matches(BlazeConfig.HighlightRule r, ItemStack st) {
		if (st.isEmpty() || r.match.isBlank()) return false;
		String name = null;
		for (String raw : r.match.split(";")) {
			String m = raw.trim();
			if (m.isEmpty()) continue;
			String lower = m.toLowerCase(Locale.ROOT);
			if (lower.startsWith("effect:")) {
				if (effectSeconds(st, lower.substring(7).trim()) != Integer.MIN_VALUE) return true;
				continue;
			}
			if (lower.startsWith("model:")) {
				Identifier model = st.get(DataComponents.ITEM_MODEL);
				if (model != null && model.toString().equalsIgnoreCase(m.substring(6).trim())) return true;
				continue;
			}
			if (lower.startsWith("name:")) lower = lower.substring(5).trim();
			else {
				Identifier id = lower.contains(":") ? Identifier.tryParse(lower) : null;
				if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
					if (BuiltInRegistries.ITEM.getKey(st.getItem()).equals(id)) return true;
					continue;
				}
			}
			if (name == null) {
				String n = ChatFormatting.stripFormatting(st.getHoverName().getString());
				name = n == null ? "" : n.toLowerCase(Locale.ROOT);
			}
			if (containsWord(name, lower)) return true;
		}
		return false;
	}

	// ------------------------------------------------------------------ Tränke

	/** Englische und deutsche Namen der Effekte – für Server-Tränke, die nur im Text stehen (ohne echte Trank-Daten). */
	private static final java.util.Map<String, String[]> EFFECT_WORDS = java.util.Map.of(
			"minecraft:strength", new String[]{"stärke", "strength"},
			"minecraft:speed", new String[]{"schnelligkeit", "speed", "swiftness", "geschwindigkeit"},
			"minecraft:fire_resistance", new String[]{"feuerresistenz", "fire resistance", "feuerschutz"});

	/**
	 * Hat der Stack diesen Trank-Effekt? Rückgabe: Dauer in Sekunden (0 = unbekannt/endlos),
	 * Integer.MIN_VALUE = kein Treffer. Zuerst die echten Trank-Daten, sonst Name/Beschreibung
	 * („Stärke (16:00)“ – der Effektname und eine Zeit müssen in derselben Zeile stehen).
	 */
	public static int effectSeconds(ItemStack st, String effect) {
		if (st.isEmpty()) return Integer.MIN_VALUE;
		String want = effect.contains(":") ? effect : "minecraft:" + effect;
		net.minecraft.world.item.alchemy.PotionContents pc = st.get(DataComponents.POTION_CONTENTS);
		if (pc != null) {
			float scale = st.is(Items.LINGERING_POTION) ? 0.25f : 1f;
			for (net.minecraft.world.effect.MobEffectInstance e : pc.getAllEffects()) {
				Identifier id = BuiltInRegistries.MOB_EFFECT.getKey(e.getEffect().value());
				if (id == null || !id.toString().equals(want)) continue;
				return e.isInfiniteDuration() ? 0 : PotionTime.ticksToSeconds(Math.round(e.getDuration() * scale));
			}
		}
		// Server-Tränke ohne Trank-Daten: Name und Beschreibung durchsuchen
		List<String> words = new ArrayList<>(List.of(EFFECT_WORDS.getOrDefault(want, new String[0])));
		var reg = BuiltInRegistries.MOB_EFFECT.getValue(Identifier.tryParse(want));
		if (reg != null) words.add(Component.translatable(reg.getDescriptionId()).getString().toLowerCase(Locale.ROOT));
		if (words.isEmpty()) return Integer.MIN_VALUE;
		List<Component> lines = new ArrayList<>();
		lines.add(st.getHoverName());
		net.minecraft.world.item.component.ItemLore lore = st.get(DataComponents.LORE);
		if (lore != null) lines.addAll(lore.lines());
		for (Component c : lines) {
			String t = ChatFormatting.stripFormatting(c.getString());
			if (t == null) continue;
			String low = t.toLowerCase(Locale.ROOT);
			int sec = PotionTime.parseSeconds(t);
			if (sec < 0) continue;
			for (String w : words) if (!w.isBlank() && containsWord(low, w)) return sec;
		}
		return Integer.MIN_VALUE;
	}

	/** Dauer für die Anzeige im Slot: erste „effect:“-Angabe der Regel, die passt. */
	static String durationLabel(BlazeConfig.HighlightRule r, ItemStack st) {
		for (String raw : r.match.split(";")) {
			String m = raw.trim().toLowerCase(Locale.ROOT);
			if (!m.startsWith("effect:")) continue;
			int sec = effectSeconds(st, m.substring(7).trim());
			if (sec != Integer.MIN_VALUE) return PotionTime.label(sec);
		}
		// Regel ohne „effect:“ (z. B. per Name): Zeit aus Name/Beschreibung
		List<Component> lines = new ArrayList<>();
		lines.add(st.getHoverName());
		net.minecraft.world.item.component.ItemLore lore = st.get(DataComponents.LORE);
		if (lore != null) lines.addAll(lore.lines());
		for (Component c : lines) {
			int sec = PotionTime.parseSeconds(ChatFormatting.stripFormatting(c.getString()));
			if (sec > 0) return PotionTime.label(sec);
		}
		return "";
	}

	/** Minuten oben im Slot (klein, mit dunklem Hintergrund, über dem Item). */
	private static void drawDuration(GuiGraphicsExtractor g, net.minecraft.client.gui.Font font, int x, int y, String label, int color) {
		if (label.isEmpty()) return;
		float k = 0.75f;
		int tw = font.width(label);
		float w = tw * k;
		float left = x + 8 - w / 2f;
		g.fill(Math.round(left) - 1, y - 1, Math.round(left + w) + 1, y + 7, 0xC0000000);
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(left, y);
		pose.scale(k, k);
		g.text(font, label, 0, 0, 0xFF000000 | color, false);
		pose.popMatrix();
	}

	/** Enthält der Name den Suchtext als ganze Wörter? („Case“ trifft „Legendäre Case“, aber nicht „Showcase“.) */
	static boolean containsWord(String name, String q) {
		int from = 0;
		while (true) {
			int i = name.indexOf(q, from);
			if (i < 0) return false;
			int e = i + q.length();
			boolean startOk = i == 0 || !Character.isLetterOrDigit(name.charAt(i - 1));
			boolean endOk = e >= name.length() || !Character.isLetterOrDigit(name.charAt(e));
			if (startOk && endOk) return true;
			from = i + 1;
		}
	}

	private static boolean areaOk(BlazeConfig.HighlightRule r) {
		return r.area == null || r.area.equals("ALL") || r.area.equals(Areas.current().name());
	}

	/** Index der ersten passenden aktiven Regel, oder -1. */
	static int ruleFor(ItemStack st, boolean container) {
		List<BlazeConfig.HighlightRule> rules = BlazeConfig.get().highlightRules;
		for (int i = 0; i < rules.size(); i++) {
			BlazeConfig.HighlightRule r = rules.get(i);
			if (!r.enabled || (r.containersOnly && !container) || !areaOk(r)) continue;
			if (matches(r, st)) return i;
		}
		return -1;
	}

	// ------------------------------------------------------------------ Im Inventar

	public static void register(Minecraft mc, AbstractContainerScreen<?> acs) {
		AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) acs;
		// Treffer pro Slot: alle 4 Ticks im Tick berechnen, im Bild nur noch zeichnen
		int[][] hits = {new int[0]};
		String[][] labels = {new String[0]};
		boolean[] announced = {false};
		long[] alarmStart = {0};
		String[] alarmSound = {null};
		int[] alarmSeconds = {0};
		int[] tick = {0};
		int[] lastStart = {0};

		ScreenEvents.afterTick(acs).register(s -> {
			BlazeConfig cfg = BlazeConfig.get();
			if (!cfg.caseHighlight) { hits[0] = new int[0]; return; }
			int t = tick[0]++;
			if (t % 4 == 0) {
				List<Slot> slots = acs.getMenu().slots;
				int[] h = new int[slots.size()];
				String[] lab = new String[slots.size()];
				int[] counts = new int[cfg.highlightRules.size()];
				for (int i = 0; i < slots.size(); i++) {
					Slot sl = slots.get(i);
					boolean container = !(sl.container instanceof Inventory);
					h[i] = ruleFor(sl.getItem(), container);
					if (h[i] >= 0 && cfg.highlightRules.get(h[i]).showDuration) lab[i] = durationLabel(cfg.highlightRules.get(h[i]), sl.getItem());
					if (h[i] >= 0 && container) counts[h[i]] += sl.getItem().getCount();
				}
				hits[0] = h;
				labels[0] = lab;
				// Beim ersten Treffer in der Kiste: Hinweis + Ton der wichtigsten Regel (Reihenfolge der Liste)
				if (!announced[0]) {
					for (int k = 0; k < counts.length; k++) {
						if (counts[k] == 0) continue;
						BlazeConfig.HighlightRule r = cfg.highlightRules.get(k);
						if (r.message.isBlank() && r.sound.isEmpty()) continue;   // stille Regel (z. B. Tränke) verdeckt keinen Alarm
						announced[0] = true;
						if (!r.message.isBlank() && mc.player != null) {
							mc.player.sendOverlayMessage(Component.literal(r.message.replace("{n}", String.valueOf(counts[k])).replace("{name}", r.name))
									.withStyle(st -> st.withColor("RGB".equals(r.colorMode) ? 0xFF55FF : r.color).withBold(true)));
						}
						if (!r.sound.isEmpty()) {
							alarmSound[0] = r.sound;
							alarmSeconds[0] = r.soundSeconds;
							alarmStart[0] = System.currentTimeMillis();
							startSound(mc, r.sound);           // stoppt einen noch laufenden Ton und startet neu
							lastStart[0] = t;
						}
						break;
					}
				}
			}
			// Wiederholen, solange die Kiste offen ist und die Dauer nicht vorbei ist – nie doppelt übereinander
			if (alarmSound[0] != null && alarmStart[0] > 0) {
				if (System.currentTimeMillis() - alarmStart[0] > alarmSeconds[0] * 1000L) { alarmStart[0] = -1; return; }
				if (t - lastStart[0] >= 10 && (current == null || !mc.getSoundManager().isActive(current))) {
					startSound(mc, alarmSound[0]);
					lastStart[0] = t;
				}
			}
		});

		ScreenEvents.afterExtract(acs).register((s, g, mouseX, mouseY, delta) -> {
			int[] h = hits[0];
			if (h.length == 0) return;
			List<BlazeConfig.HighlightRule> rules = BlazeConfig.get().highlightRules;
			List<Slot> slots = acs.getMenu().slots;
			int lx = acc.blazetracker$getLeftPos(), ly = acc.blazetracker$getTopPos();
			for (int i = 0; i < Math.min(h.length, slots.size()); i++) {
				if (h[i] < 0 || h[i] >= rules.size()) continue;
				Slot sl = slots.get(i);
				BlazeConfig.HighlightRule r = rules.get(h[i]);
				draw(g, lx + sl.x, ly + sl.y, !(sl.container instanceof Inventory), r, sl.getItem());
				String[] lab = labels[0];
				if (r.showDuration && i < lab.length && lab[i] != null) {
					int col = "RGB".equals(r.colorMode) || "RARITY".equals(r.colorMode) ? 0xFFFFFF : r.color;
					drawDuration(g, mc.font, lx + sl.x, ly + sl.y, lab[i], lighten(col));
				}
			}
		});
	}

	// ------------------------------------------------------------------ Töne

	/** Anzeigename eines Ton-Schlüssels. */
	public static String soundLabel(String key) {
		for (String[] b : BUILTIN) if (b[0].equals(key)) return b[1];
		if (key.startsWith("file:")) return key.substring(5) + ".ogg";
		return key;
	}

	/** Alle wählbaren Töne: eingebaute + Dateien aus dem Sound-Ordner. */
	public static List<String> soundKeys() {
		List<String> l = new ArrayList<>();
		for (String[] b : BUILTIN) l.add(b[0]);
		for (String f : UserPack.soundFiles()) l.add("file:" + f);
		return l;
	}

	/** Laufenden Ton stoppen und diesen von vorn starten. */
	public static void startSound(Minecraft mc, String key) {
		var sm = mc.getSoundManager();
		if (current != null) sm.stop(current);
		current = null;
		SoundEvent ev;
		switch (key) {
			case "builtin:legendary" -> {
				// eigener Legendär-Sound (legendary.ogg im Sound-Ordner) hat Vorrang, sonst der eingebaute
				SoundEvent own = UserPack.soundEvent("legendary");
				ev = own != null ? own : sm.getSoundEvent(BUILTIN_LEGENDARY.location()) != null ? BUILTIN_LEGENDARY : SoundEvents.ANVIL_LAND;
			}
			case "builtin:pling" -> {
				sm.play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 2.0f));
				ev = SoundEvents.PLAYER_LEVELUP;
			}
			case "builtin:anvil" -> ev = SoundEvents.ANVIL_LAND;
			case "builtin:bell" -> ev = SoundEvents.BELL_BLOCK;
			default -> {
				if (!key.startsWith("file:")) return;
				ev = UserPack.soundEvent(key.substring(5));
				if (ev == null) return;                        // Datei noch nicht geladen („Neu laden“)
			}
		}
		current = SimpleSoundInstance.forUI(ev, key.equals("builtin:pling") ? 1.4f : 1.0f, 1.0f);
		sm.play(current);
	}

	// ------------------------------------------------------------------ Zeichnen

	/** Farbe für Text auf Dunkel: sehr dunkle Regel-Farben aufhellen. */
	private static int lighten(int c) {
		int r = (c >> 16) & 255, gr = (c >> 8) & 255, b = c & 255;
		if (r + gr + b > 300) return c & 0xFFFFFF;
		return ((r + 255) / 2) << 16 | ((gr + 255) / 2) << 8 | ((b + 255) / 2);
	}

	private static int rgb(float hue, int alpha) {
		return (alpha << 24) | (Color.HSBtoRGB(hue - (float) Math.floor(hue), 1f, 1f) & 0xFFFFFF);
	}

	/**
	 * Farbe der Seltenheit: die Farbe des Item-Namens (so färbt der Server z. B. „Legendäre Case“ gold),
	 * sonst die Farbe der Case-Seltenheit, sonst die Regel-Farbe.
	 */
	static int rarityColor(ItemStack st, int fallback) {
		java.util.Optional<Integer> c = st.getHoverName().visit((net.minecraft.network.chat.Style style, String text) -> {
			if (text.isBlank() || style.getColor() == null) return java.util.Optional.empty();
			return java.util.Optional.of(style.getColor().getValue());
		}, net.minecraft.network.chat.Style.EMPTY);
		if (c.isPresent() && (c.get() & 0xFFFFFF) != 0xFFFFFF) return c.get() & 0xFFFFFF;
		CaseTracker.Rarity r = CaseTracker.rarityOf(st);
		if (r != null) return r.color;
		return c.map(v -> v & 0xFFFFFF).orElse(fallback & 0xFFFFFF);
	}

	/** Rahmen + Füllung + Punkt – je nach Regel: Regenbogen, feste Farbe oder Farbe der Seltenheit (ruhig wie bei der Suche). */
	private static void draw(GuiGraphicsExtractor g, int x, int y, boolean strong, BlazeConfig.HighlightRule r, ItemStack st) {
		if ("RARITY".equals(r.colorMode)) {
			// wie die Suche: farbig hinterlegt + Rahmen, kein Blinken; im eigenen Inventar dezenter
			int c = rarityColor(st, r.color);
			if (r.fill) g.fill(x, y, x + 16, y + 16, (strong ? 0x60 : 0x30) << 24 | c);
			if (r.frame) {
				g.outline(x - 1, y - 1, 18, 18, 0xFF000000 | c);
				if (strong) g.outline(x - 2, y - 2, 20, 20, 0x90000000 | c);
			}
			if (r.dot && strong) g.fill(x + 12, y, x + 16, y + 4, 0xFF000000 | c);   // kleine Ecke in Seltenheitsfarbe
			return;
		}
		boolean rainbow = "RGB".equals(r.colorMode);
		float t = (System.currentTimeMillis() % 100_000L) / 1000f;
		float hue = t * 1.5f;
		int pulse = (int) (90 + 80 * Math.sin(t * 12));
		int fixed = r.color & 0xFFFFFF;
		if (r.fill) g.fill(x, y, x + 16, y + 16, rainbow ? rgb(hue + 0.5f, strong ? pulse : pulse / 2) : ((strong ? pulse : pulse / 2) << 24) | fixed);
		if (r.frame) {
			int w = strong ? 2 : 1;
			for (int i = 0; i < w; i++) {
				int o = 1 + i;
				g.fill(x - o, y - o, x + 16 + o, y - o + 1, rainbow ? rgb(hue, 255) : 0xFF000000 | fixed);
				g.fill(x + 16 + o - 1, y - o, x + 16 + o, y + 16 + o, rainbow ? rgb(hue + 0.25f, 255) : 0xFF000000 | fixed);
				g.fill(x - o, y + 16 + o - 1, x + 16 + o, y + 16 + o, rainbow ? rgb(hue + 0.5f, 255) : 0xFF000000 | fixed);
				g.fill(x - o, y - o, x - o + 1, y + 16 + o, rainbow ? rgb(hue + 0.75f, 255) : 0xFF000000 | fixed);
			}
		}
		if (r.dot && strong && (System.currentTimeMillis() / 250) % 2 == 0) {
			g.fill(x + 6, y - 7, x + 10, y - 3, rainbow ? rgb(hue + 0.1f, 255) : 0xFF000000 | fixed);
		}
	}

	// ------------------------------------------------------------------ Regeln anlegen

	/** Neue Regel für dieses Item (Name bei Server-Items, sonst Item-ID). */
	public static BlazeConfig.HighlightRule ruleFrom(ItemStack st) {
		BlazeConfig.HighlightRule r = new BlazeConfig.HighlightRule();
		r.colorMode = "RGB";
		String name = ChatFormatting.stripFormatting(st.getHoverName().getString());
		boolean custom = st.get(DataComponents.CUSTOM_NAME) != null || st.get(DataComponents.ITEM_MODEL) != null
				&& !st.get(DataComponents.ITEM_MODEL).equals(st.getPrototype().get(DataComponents.ITEM_MODEL));
		r.name = name == null || name.isBlank() ? "Regel" : name.trim();
		r.match = custom ? r.name : BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
		r.message = "⚠ {n}× " + r.name + " in der Kiste!";
		return r;
	}

	/** Neue Regel aus einer Eingabe (Item-ID oder Name). */
	public static BlazeConfig.HighlightRule ruleFrom(String input) {
		BlazeConfig.HighlightRule r = new BlazeConfig.HighlightRule();
		r.colorMode = "RGB";
		String in = input.trim();
		Identifier id = in.contains(":") ? Identifier.tryParse(in.toLowerCase(Locale.ROOT)) : null;
		if (id == null && !in.contains(" ") && BuiltInRegistries.ITEM.containsKey(Identifier.withDefaultNamespace(in.toLowerCase(Locale.ROOT)))) {
			id = Identifier.withDefaultNamespace(in.toLowerCase(Locale.ROOT));
		}
		if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
			r.match = id.toString();
			r.name = new ItemStack(BuiltInRegistries.ITEM.getValue(id)).getHoverName().getString();
		} else {
			r.match = in;
			r.name = in;
		}
		r.message = "⚠ {n}× " + r.name + " in der Kiste!";
		return r;
	}

	public static void add(BlazeConfig.HighlightRule r) {
		BlazeConfig.get().highlightRules.add(r);
		BlazeConfig.get().save();
	}
}
