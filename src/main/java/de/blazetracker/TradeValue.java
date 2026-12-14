package de.blazetracker;

import de.blazetracker.mixin.AbstractContainerScreenAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.ArrayList;
import java.util.List;

/**
 * Handels-Menü („» Handeln“): links = eigene Seite, rechts = Gegenseite, Spalte 5 = Trenner, unterste Reihe = Knöpfe.
 * Fährt man über die dunkle Glasscheibe unten rechts, steht dort der Gesamtwert der Erze der Gegenseite.
 */
public final class TradeValue {
	private TradeValue() {}

	public static boolean isTrade(AbstractContainerScreen<?> s) {
		String t = ChatFormatting.stripFormatting(s.getTitle().getString());
		return t != null && t.contains("Handeln");
	}

	/** {Wert Gegenseite, Items ohne Preis Gegenseite, Wert eigene Seite} */
	public static long[] values(AbstractContainerScreen<?> s) {
		long other = 0, unpriced = 0, mine = 0;
		for (Slot sl : s.getMenu().slots) {
			if (sl.container instanceof Inventory) continue;
			int size = sl.container.getContainerSize();
			if (size < 18 || size % 9 != 0) continue;
			int idx = sl.getContainerSlot(), row = idx / 9, col = idx % 9, rows = size / 9;
			if (row >= rows - 1) continue;                  // unterste Reihe = Knöpfe
			ItemStack st = sl.getItem();
			if (st.isEmpty()) continue;
			int price = ItemPrices.priceOf(st.getItem());
			if (col >= 5) {
				if (price > 0) other += (long) price * st.getCount();
				else unpriced += st.getCount();
			} else if (col <= 3 && price > 0) {
				mine += (long) price * st.getCount();
			}
		}
		return new long[]{other, unpriced, mine};
	}

	/** Ist das die dunkle Glasscheibe unten rechts? */
	public static boolean isValueSlot(Slot sl) {
		if (sl == null || sl.container instanceof Inventory) return false;
		int size = sl.container.getContainerSize();
		return size >= 18 && sl.getContainerSlot() == size - 1;
	}

	public static List<Component> lines(AbstractContainerScreen<?> s) {
		long[] v = values(s);
		List<Component> l = new ArrayList<>();
		l.add(Component.literal("Gesamtwert der Erze:").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
		l.add(Component.literal(Fmt.num(v[0]) + " Gems").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
		if (v[1] > 0) l.add(Component.literal("+ " + Fmt.num(v[1]) + " Items ohne Preis").withStyle(ChatFormatting.DARK_GRAY));
		l.add(Component.literal("Deine Seite: " + Fmt.num(v[2]) + " Gems").withStyle(ChatFormatting.GRAY));
		return l;
	}

	/** Hängt die Zeilen an den Tooltip der Glasscheibe an (falls der Server den Tooltip zeigt). */
	public static boolean appendTooltip(ItemStack stack, List<Component> out) {
		Minecraft mc = Minecraft.getInstance();
		if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> acs) || !isTrade(acs)) return false;
		Slot hov = ((AbstractContainerScreenAccessor) acs).blazetracker$getHoveredSlot();
		if (!isValueSlot(hov) || hov.getItem() != stack) return false;
		out.clear();                                         // statt leerem Scheiben-Namen nur unser Wert
		out.addAll(lines(acs));
		return true;
	}

	/** Hat der Server den Tooltip ausgeblendet? Dann zeichnet Lenzo QOL ihn selbst. */
	public static boolean tooltipHidden(ItemStack st) {
		TooltipDisplay td = st.get(DataComponents.TOOLTIP_DISPLAY);
		return td != null && td.hideTooltip();
	}
}
