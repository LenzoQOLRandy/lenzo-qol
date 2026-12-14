package de.blazetracker;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.regex.Pattern;

/**
 * Kategorie eines Verzauberungsbuchs (Bogen, Angeln, Mining, Insel-/PvP-Rüstung, Insel-/PvP-Schwert, Special).
 * Erkannt am Enchant-Namen; gibt es den Namen in mehreren Kategorien (z. B. „Erfahrung“ für Mining = orange
 * und Angeln = gelb), entscheidet die Farbe des Item-Namens.
 */
public final class BookCategory {
	/** id, Anzeigename, wofür, Farbe. Reihenfolge = Reihenfolge der Knöpfe. */
	public record Cat(String id, String label, String forWhat, int color) {}

	private static List<Cat> cats;
	private static final Pattern LEVEL = Pattern.compile("\\s+([ivxlc]+|\\d+)$");
	private record Res(Cat cat, String key) {}

	private static final Map<ItemStack, Optional<Res>> CACHE = Collections.synchronizedMap(new WeakHashMap<>());
	private static long cacheClearedAt;

	private BookCategory() {}

	private static String forWhat(String id) {
		return switch (id) {
			case "bow" -> "Bogen";
			case "fishing" -> "Angel";
			case "mining" -> "Spitzhacke";
			case "island_armor" -> "Insel-Rüstung";
			case "island_sword" -> "Insel-Schwert";
			case "pvp_armor" -> "PvP-Rüstung";
			case "pvp_sword" -> "PvP-Schwert";
			default -> "Special";
		};
	}

	public static List<Cat> all() {
		if (cats == null) {
			List<Cat> l = new ArrayList<>();
			for (WikiData.EnchantCategory c : WikiData.enchants()) {
				int col = c.enchants.isEmpty() ? c.color : c.enchants.get(0).color;   // Buchfarbe = Farbe der Enchants
				l.add(new Cat(c.id, c.name, forWhat(c.id), col & 0xFFFFFF));
			}
			cats = l;
		}
		return cats;
	}

	/** Nach einem Wiki-Update neu aufbauen. */
	public static void reset() {
		cats = null;
		CACHE.clear();
	}

	public static Cat byId(String id) {
		for (Cat c : all()) if (c.id().equals(id)) return c;
		return null;
	}

	/** Erste Farbe im Namen (bei mehrfarbigen Namen die des ersten sichtbaren Textes). */
	static Integer nameColor(Component name) {
		Optional<Integer> o = name.visit((Style st, String text) -> {
			if (text.isBlank()) return Optional.empty();
			TextColor c = st.getColor();
			return c == null ? Optional.empty() : Optional.of(c.getValue());
		}, Style.EMPTY);
		return o.orElse(null);
	}

	private static int dist(int a, int b) {
		int dr = (a >> 16 & 255) - (b >> 16 & 255), dg = (a >> 8 & 255) - (b >> 8 & 255), db = (a & 255) - (b & 255);
		return dr * dr + dg * dg + db * db;
	}

	/** Kategorie eines Buchs, oder null (kein Verzauberungsbuch / unbekannt). */
	public static Cat of(ItemStack st) {
		Res r = res(st);
		return r == null ? null : r.cat();
	}

	/** Schlüssel „kategorie:enchant“ eines Buchs (z. B. „mining:laser“), oder null. */
	public static String keyOf(ItemStack st) {
		Res r = res(st);
		return r == null ? null : r.key();
	}

	private static Res res(ItemStack st) {
		if (st.isEmpty() || !st.is(Items.ENCHANTED_BOOK)) return null;
		long now = System.currentTimeMillis();
		if (now - cacheClearedAt > 5000) { CACHE.clear(); cacheClearedAt = now; }
		Optional<Res> c = CACHE.get(st);
		if (c == null) {
			// Tooltip lesen ruft den eigenen Tooltip-Zusatz auf, der wieder hierher fragt → Sperre gegen Endlosschleife
			if (computing) return null;
			computing = true;
			try {
				c = Optional.ofNullable(compute(st));
			} finally {
				computing = false;
			}
			CACHE.put(st, c);
		}
		return c.orElse(null);
	}

	private static boolean computing;

	/**
	 * Erst im Item-Namen suchen; auf RandyMC heißt das Item aber „Enchanted Book“ und der Buchname
	 * (z. B. „Laser I“ in Orange) steht in der zweiten Tooltip-Zeile – dann die Tooltip-Zeilen durchgehen.
	 */
	private static Res compute(ItemStack st) {
		Res r = fromLine(st.getHoverName());
		if (r != null) return r;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return null;
		try {
			List<Component> lines = st.getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL);
			for (int i = 1; i < lines.size(); i++) {
				r = fromLine(lines.get(i));
				if (r != null) return r;
			}
		} catch (Exception ignored) {
		}
		return null;
	}

	/** Enchant-Name (+ Farbe) in einer Textzeile erkennen. */
	private static Res fromLine(Component line) {
		String plain = ChatFormatting.stripFormatting(line.getString());
		if (plain == null || plain.isBlank()) return null;
		String name = LEVEL.matcher(plain.trim().toLowerCase(Locale.ROOT)).replaceAll("").trim();
		Integer color = nameColor(line);

		// Kategorien, in denen es einen Enchant mit diesem Namen gibt (längster Treffer gewinnt)
		Map<String, String> candidates = new java.util.LinkedHashMap<>();   // Kategorie → Enchant
		int best = 0;
		for (WikiData.EnchantCategory ec : WikiData.enchants()) {
			for (WikiData.Enchant e : ec.enchants) {
				String en = e.name.toLowerCase(Locale.ROOT);
				if (!ItemHighlight.containsWord(name, en)) continue;
				if (en.length() > best) { best = en.length(); candidates.clear(); }
				if (en.length() == best) candidates.putIfAbsent(ec.id, en);
			}
		}
		if (candidates.isEmpty()) return null;
		String catId;
		if (candidates.size() == 1 || color == null) {
			catId = candidates.keySet().iterator().next();
		} else {
			// mehrdeutig (z. B. Erfahrung: Mining orange / Angeln gelb) → nächste Farbe entscheidet
			catId = null;
			int bd = Integer.MAX_VALUE;
			for (String id : candidates.keySet()) {
				Cat cat = byId(id);
				if (cat == null) continue;
				int d = dist(color, cat.color());
				if (d < bd) { bd = d; catId = id; }
			}
			if (catId == null) catId = candidates.keySet().iterator().next();
		}
		Cat cat = byId(catId);
		return cat == null ? null : new Res(cat, catId + ":" + candidates.get(catId));
	}

	public static String key(WikiData.EnchantCategory c, WikiData.Enchant e) {
		return c.id + ":" + e.name.toLowerCase(Locale.ROOT);
	}

	/** Kategorien aus Wörtern der Suche („erfahrung angel“, „pvp schwert“ …). Gibt null zurück, wenn keine genannt. */
	public static Set<String> fromWords(List<String> words) {
		Set<String> result = null;
		for (String w : words) {
			Set<String> s = switch (w) {
				case "bogen", "bogenbuch", "bow" -> Set.of("bow");
				case "angel", "angeln", "angelbuch", "fishing" -> Set.of("fishing");
				case "mining", "picke", "spitzhacke", "pickaxe", "minen" -> Set.of("mining");
				case "schwert", "sword" -> Set.of("island_sword", "pvp_sword");
				case "rüstung", "ruestung", "armor" -> Set.of("island_armor", "pvp_armor");
				case "pvp" -> Set.of("pvp_armor", "pvp_sword");
				case "insel", "island" -> Set.of("island_armor", "island_sword");
				case "special" -> Set.of("special");
				default -> null;
			};
			if (s == null) continue;
			if (result == null) result = new LinkedHashSet<>(s);
			else result.retainAll(s);
		}
		return result;
	}

	public static boolean isCategoryWord(String w) {
		return fromWords(List.of(w)) != null;
	}
}
