package de.blazetracker;

import de.blazetracker.books.HitSummary;
import de.blazetracker.mixin.AbstractContainerScreenAccessor;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Buch-Filter (nur Warzone): ausgewählte Bücher leuchten in Kisten hellgrün,
 * damit man sie schnell heraussortieren kann. Auswahl im Menü (Items → Buch-Filter).
 */
public final class BookFilter {
	private BookFilter() {}

	public static boolean active() {
		BlazeConfig cfg = BlazeConfig.get();
		return cfg.bookFilterEnabled && !cfg.bookFilter.isEmpty() && Areas.current() == Areas.Area.WARZONE;
	}

	public static boolean selected(String key) {
		return BlazeConfig.get().bookFilter.contains(key);
	}

	public static void toggle(String key) {
		BlazeConfig cfg = BlazeConfig.get();
		if (!cfg.bookFilter.remove(key)) cfg.bookFilter.add(key);
		cfg.save();
	}

	public static void register(Minecraft mc, AbstractContainerScreen<?> acs) {
		if (acs instanceof CreativeModeInventoryScreen) return;
		AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) acs;
		boolean[][] hits = {new boolean[0]};
		long[] sig = {0};
		String[] sel = {""};
		int[] tick = {0};
		HitLines lines = new HitLines();
		boolean chestMenu = !(acs instanceof InventoryScreen);
		// 3.2: nur neu zählen, wenn sich ein Slot oder die Auswahl ändert – höchstens 4× pro Sekunde (alle 5 Ticks)
		ScreenEvents.afterTick(acs).register(s -> {
			if (tick[0]++ % (Perf.low() ? 10 : 5) != 0) return;   // Leistungsmodus: höchstens 2× pro Sekunde
			if (!active()) {
				if (hits[0].length > 0) { hits[0] = new boolean[0]; lines.clear(); sig[0] = 0; }
				return;
			}
			List<Slot> slots = acs.getMenu().slots;
			long sg = InventorySearch.signature(slots);
			String selection = String.valueOf(BlazeConfig.get().bookFilter);
			if (sg == sig[0] && selection.equals(sel[0]) && hits[0].length > 0) return;
			sig[0] = sg;
			sel[0] = selection;
			boolean[] h = new boolean[slots.size()];
			List<HitSummary.Hit> found = new ArrayList<>();
			for (int i = 0; i < slots.size(); i++) {
				Slot sl = slots.get(i);
				ItemStack st = sl.getItem();
				String k = BookCategory.keyOf(st);
				if (k != null && selected(k)) {
					h[i] = true;
					found.add(new HitSummary.Hit(InventorySearch.inContainer(acs, sl), st.getCount(), st.getMaxStackSize(), BookLevels.of(st).forSummary()));
				}
			}
			hits[0] = h;
			lines.set(HitSummary.summarize(found, selectedNames()), "Buch-Filter: ", mc.font, Math.max(acc.blazetracker$getImageWidth(), 176));
		});
		ScreenEvents.afterExtract(acs).register((s, g, mouseX, mouseY, delta) -> {
			boolean[] h = hits[0];
			if (h.length == 0) return;
			List<Slot> slots = acs.getMenu().slots;
			int lx = acc.blazetracker$getLeftPos(), ly = acc.blazetracker$getTopPos();
			for (int i = 0; i < Math.min(h.length, slots.size()); i++) {
				if (!h[i]) continue;
				Slot sl = slots.get(i);
				int x = lx + sl.x, y = ly + sl.y;
				g.fill(x, y, x + 16, y + 16, 0x6655FF55);                // hellgrün hinterlegt
				g.outline(x - 1, y - 1, 18, 18, 0xFF8CFF8C);
				g.outline(x - 2, y - 2, 20, 20, 0x8055FF55);
			}
			if (!chestMenu) return;   // im eigenen Inventar nur markieren
			// „Buch-Filter: 3 Treffer“ oben rechts über der Kiste – gibt es die Suchleiste, über deren Texten
			int top = InventorySearch.textTop(acs);
			int y = top == Integer.MIN_VALUE ? ly - 10 : top - 10;
			int right = lx + acc.blazetracker$getImageWidth();
			if (y < 1) y = ly + acc.blazetracker$getImageHeight() + 3;
			lines.draw(g, mc.font, right, y, ly + acc.blazetracker$getImageHeight() + 13, mouseX, mouseY);
		});
	}

	/** Namen der ausgewählten Verzauberungen (Schlüssel „kategorie:name“) – für die Stufen-Zeile. */
	private static java.util.function.Predicate<String> selectedNames() {
		java.util.Set<String> names = new java.util.HashSet<>();
		for (String k : BlazeConfig.get().bookFilter) {
			int i = k.indexOf(':');
			names.add((i >= 0 ? k.substring(i + 1) : k).strip().toLowerCase(java.util.Locale.ROOT));
		}
		return n -> n != null && names.contains(n.strip().toLowerCase(java.util.Locale.ROOT));
	}
}
