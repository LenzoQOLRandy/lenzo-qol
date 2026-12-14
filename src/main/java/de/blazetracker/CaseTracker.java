package de.blazetracker;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * Zählt, wie viele Cases man bekommen hat (je Seltenheit): steigt die Anzahl einer Case-Sorte im Inventar,
 * wird die Differenz gezählt. Enderkisten werden ignoriert (Umlagern zählt nicht).
 */
public final class CaseTracker {
	public enum Rarity {
		COMMON("Gewöhnlich", 0xFFFFFF), UNCOMMON("Ungewöhnlich", 0x55FF55), RARE("Selten", 0x5599FF),
		EPIC("Episch", 0xAA55FF), LEGENDARY("Legendär", 0xFFAA00), PET("Haustier", 0xFF77CC), MINING("Mining", 0x55FFFF);

		public final String label;
		public final int color;

		Rarity(String label, int color) {
			this.label = label;
			this.color = color;
		}
	}

	private static Map<Rarity, Integer> prev;
	private static int grace;

	private CaseTracker() {}

	/** Seltenheit einer Case, oder null wenn das Item keine Case ist. */
	public static Rarity rarityOf(ItemStack st) {
		if (!ItemHighlight.isCase(st)) return null;
		String n = ChatFormatting.stripFormatting(st.getHoverName().getString());
		n = n == null ? "" : n.toLowerCase(Locale.ROOT);
		if (n.contains("ungewöhnlich") || n.contains("uncommon")) return Rarity.UNCOMMON;
		if (n.contains("gewöhnlich") || n.contains("common")) return Rarity.COMMON;
		if (n.contains("legend")) return Rarity.LEGENDARY;
		if (n.contains("episch") || n.contains("epic")) return Rarity.EPIC;
		if (n.contains("haustier") || n.contains("pet")) return Rarity.PET;
		if (n.contains("mining")) return Rarity.MINING;
		if (n.contains("selten") || n.contains("rare")) return Rarity.RARE;
		return null;
	}

	public static boolean shown(Rarity r) {
		Boolean b = BlazeConfig.get().caseShown.get(r.name());
		return b == null ? r != Rarity.MINING : b;
	}

	public static void setShown(Rarity r, boolean v) {
		BlazeConfig.get().caseShown.put(r.name(), v);
		BlazeConfig.get().save();
	}

	public static int count(Rarity r) {
		return BlazeConfig.get().caseCounts.getOrDefault(r.name(), 0);
	}

	public static int total() {
		int t = 0;
		for (Rarity r : Rarity.values()) if (shown(r)) t += count(r);
		return t;
	}

	public static void reset() {
		ChestCounter.reset();
		BlazeConfig.get().caseCounts.clear();
		BlazeConfig.get().save();
		prev = null;
	}

	private static Map<Rarity, Integer> inventoryCounts(Inventory inv) {
		Map<Rarity, Integer> m = new EnumMap<>(Rarity.class);
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack st = inv.getItem(i);
			Rarity r = rarityOf(st);
			if (r != null) m.merge(r, st.getCount(), Integer::sum);
		}
		// Item am Mauszeiger (gerade aus der Kiste genommen) zählt mit
		if (Minecraft.getInstance().player != null) {
			ItemStack carried = Minecraft.getInstance().player.containerMenu.getCarried();
			Rarity r = rarityOf(carried);
			if (r != null) m.merge(r, carried.getCount(), Integer::sum);
		}
		return m;
	}

	private static boolean enderChestOpen(Minecraft mc) {
		if (mc.gui.screen() == null) return false;
		String t = mc.gui.screen().getTitle().getString().toLowerCase(Locale.ROOT);
		return t.contains("ender");
	}

	private static int tickNo;

	public static void tick(Minecraft mc) {
		if (mc.player == null) { prev = null; return; }
		// Enderkiste jeden Tick prüfen (billig), Inventar nur alle 10 Ticks scannen
		boolean ender = enderChestOpen(mc);
		if (ender) grace = 20;
		else if (grace > 0) grace--;
		int step = Perf.interval(10);
		if (tickNo++ % step != 0) return;
		Map<Rarity, Integer> now = inventoryCounts(mc.player.getInventory());
		BlazeConfig cfg = BlazeConfig.get();
		boolean allowed = !ender && grace == 0
				&& (!cfg.caseCountWarzoneOnly || Areas.current() == Areas.Area.WARZONE);
		if (prev != null && allowed) {
			boolean changed = false;
			for (Rarity r : Rarity.values()) {
				int d = now.getOrDefault(r, 0) - prev.getOrDefault(r, 0);
				if (d > 0) {
					cfg.caseCounts.merge(r.name(), d, Integer::sum);
					changed = true;
				}
			}
			if (changed) cfg.saveLater();
		}
		prev = now;
	}
}
