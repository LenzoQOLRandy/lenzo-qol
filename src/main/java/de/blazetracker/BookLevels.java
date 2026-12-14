package de.blazetracker;

import de.blazetracker.books.BookColor;
import de.blazetracker.books.HitSummary;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Verzauberungen eines Buchs mit Stufe: für die römische Zahl im Slot und die Stufen-Übersicht der Suche.
 * <ul>
 *   <li>Server-Bücher (z. B. „Laser I“ in Orange): Name oder Lore-Zeile über den Enchant-Index aus dem Wiki
 *       (wie „Chance im Tooltip“).</li>
 *   <li>Sonst die echten gespeicherten Verzauberungen ({@code STORED_ENCHANTMENTS}).</li>
 * </ul>
 * Das Ergebnis wird je ItemStack gemerkt (WeakHashMap) und nur neu bestimmt, wenn sich Name, Lore oder
 * Verzauberungen des Stacks ändern. Es wird kein Tooltip gebaut.
 */
public final class BookLevels {
	private BookLevels() {}

	/**
	 * Eine Verzauberung des Buchs; {@code color} = Seltenheitsfarbe aus dem Wiki (RGB) oder -1,
	 * {@code textColor} = Farbe der Schrift auf dem Buch (3.3, erster Buchstabe des Namens) oder -1.
	 */
	public record Ench(String name, int level, int color, int textColor) {}

	/**
	 * Alle Verzauberungen, die höchste Stufe, „mehrere“ und die Farben der höchsten (RGB, -1 = keine):
	 * {@code color} = Seltenheitsfarbe, {@code textColor} = Schriftfarbe auf dem Buch.
	 */
	public record Data(List<Ench> enchants, int maxLevel, boolean several, int color, int textColor) {
		public static final Data NONE = new Data(List.of(), 0, false, -1, -1);

		/** Die Verzauberung mit der höchsten Stufe (bei gleicher Stufe die zuerst gefundene). */
		public Ench best() {
			Ench b = null;
			for (Ench e : enchants) if (b == null || e.level() > b.level()) b = e;
			return b;
		}

		/** Für die Trefferzählung. */
		public List<HitSummary.Ench> forSummary() {
			List<HitSummary.Ench> out = new ArrayList<>(enchants.size());
			for (Ench e : enchants) out.add(new HitSummary.Ench(e.name(), e.level()));
			return out;
		}
	}

	private record Entry(Object stored, Object lore, Object name, Object itemName, Data data) {}

	private static final Map<ItemStack, Entry> CACHE = new WeakHashMap<>();

	/** Nach neuen Wiki-Daten oder geänderten Einstellungen. */
	public static void invalidate() {
		CACHE.clear();
	}

	public static Data of(ItemStack st) {
		if (st == null || st.isEmpty() || !st.is(Items.ENCHANTED_BOOK)) return Data.NONE;
		Object stored = st.get(DataComponents.STORED_ENCHANTMENTS);
		Object lore = st.get(DataComponents.LORE);
		Object name = st.get(DataComponents.CUSTOM_NAME);
		Object itemName = st.get(DataComponents.ITEM_NAME);
		Entry e = CACHE.get(st);
		if (e != null && e.stored() == stored && e.lore() == lore && e.name() == name && e.itemName() == itemName) return e.data();
		Data d;
		try {
			d = compute(st, (ItemEnchantments) stored, (ItemLore) lore);
		} catch (RuntimeException ex) {
			d = Data.NONE;   // eine seltsame Server-Zeile darf das Inventar nicht stören
		}
		CACHE.put(st, new Entry(stored, lore, name, itemName, d));
		return d;
	}

	private static Data compute(ItemStack st, ItemEnchantments stored, ItemLore lore) {
		List<Ench> list = new ArrayList<>();
		// 1. Server-Bücher: Name und Lore-Zeilen gegen den Enchant-Index. Die Schriftfarbe ist die des ersten
		//    Buchstabens des Namens in genau dieser Zeile; hat die Zeile keine, gilt die Farbe des Item-Namens.
		Component hover = st.getHoverName();
		int nameColor = BookColor.firstColor(hover);
		List<Component> lines = new ArrayList<>();
		lines.add(hover);
		if (lore != null) lines.addAll(lore.lines());
		Map<WikiData.Enchant, Ench> found = new java.util.LinkedHashMap<>();
		for (Component line : lines) {
			EnchantTooltip.Hit h = line == null ? null : EnchantTooltip.match(line);
			if (h == null) continue;
			Ench old = found.get(h.enchant());
			if (old != null && old.level() >= h.level()) continue;
			int text = BookColor.firstLetterColor(line, h.enchant().name);
			if (text < 0) text = nameColor;
			found.put(h.enchant(), new Ench(h.enchant().name, h.level(), h.enchant().rarityColor & 0xFFFFFF, text));
		}
		list.addAll(found.values());
		// 2. sonst echte (Vanilla-/Datapack-)Verzauberungen
		if (list.isEmpty() && stored != null && !stored.isEmpty()) {
			for (Object2IntMap.Entry<Holder<Enchantment>> en : stored.entrySet()) {
				int lvl = en.getIntValue();
				if (lvl <= 0) continue;
				Component desc = en.getKey().value().description();
				String n = desc.getString().strip();
				if (n.isEmpty()) continue;
				WikiData.Enchant w = EnchantWiki.find(n, BookCategory.nameColor(desc));
				// Vanilla-Tooltip: grau, Flüche rot. Das Grau ist im Slot zu blass → Seltenheitsfarbe bzw. weiß
				int text = nameColor >= 0 ? nameColor : BookColor.firstColor(Enchantment.getFullname(en.getKey(), lvl));
				if (text == BookColor.VANILLA_GRAY) text = -1;
				list.add(new Ench(n, lvl, w != null ? w.rarityColor & 0xFFFFFF : -1, text));
			}
		}
		if (list.isEmpty()) return Data.NONE;
		// Farbe: die der Verzauberung mit der höchsten Stufe (die Zahl zeigt deren Stufe)
		Ench best = list.get(0);
		for (Ench x : list) if (x.level() > best.level()) best = x;
		return new Data(List.copyOf(list), best.level(), list.size() > 1, best.color(), best.textColor());
	}
}
