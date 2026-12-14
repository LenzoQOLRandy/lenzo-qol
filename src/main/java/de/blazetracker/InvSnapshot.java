package de.blazetracker;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Ein gemeinsamer Inventar-Scan für alle Anzeigen (Inventarwert, Mining-Session):
 * höchstens alle paar Ticks statt in jedem Bild bzw. jedem Tick.
 */
public final class InvSnapshot {
	private static long value;
	private static Map<Item, Integer> priced = new IdentityHashMap<>();
	private static int tick;
	private static long version;

	private InvSnapshot() {}

	/** Gesamtwert des Inventars laut Preisliste. */
	public static long value() {
		return value;
	}

	/** Item → Anzahl, nur Items mit Preis. */
	public static Map<Item, Integer> priced() {
		return priced;
	}

	/** Zählt bei jedem neuen Scan hoch. */
	public static long version() {
		return version;
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null) { value = 0; priced = new IdentityHashMap<>(); return; }
		if (tick++ % Perf.interval(5) != 0) return;
		Inventory inv = mc.player.getInventory();
		long sum = 0;
		Map<Item, Integer> m = new IdentityHashMap<>();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack st = inv.getItem(i);
			if (st.isEmpty()) continue;
			int price = ItemPrices.priceOf(st.getItem());
			if (price <= 0) continue;
			sum += (long) price * st.getCount();
			m.merge(st.getItem(), st.getCount(), Integer::sum);
		}
		value = sum;
		priced = m;
		version++;
	}
}
