package de.blazetracker;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Liest im /booster-Menü die Status-Items (z. B. grüner Farbstoff unter dem Booster) aus:
 * „Status: Aktiv“, „Verbleibende Zeit: 17:50“, „Zünder: Name“. Welcher Booster es ist,
 * steht im Item direkt darüber. So stimmen die Timer auch, wenn ein Booster schon vor dem Join lief.
 */
public final class BoosterMenuReader {
	private static final Pattern TIME = Pattern.compile("Verbleibende Zeit:\\s*(?:(\\d+):)?(\\d+):(\\d{2})");
	private static final Pattern BY = Pattern.compile("Zünder:\\s*([A-Za-z0-9_]{3,16})");
	private static int tick;

	private BoosterMenuReader() {}

	public static boolean isBoosterMenu(AbstractContainerScreen<?> s) {
		String t = ChatFormatting.stripFormatting(s.getTitle().getString());
		return t != null && t.contains("Booster");
	}

	/** Alle 10 Ticks, solange das Menü offen ist. */
	public static void scan(Minecraft mc, AbstractContainerScreen<?> s) {
		if (tick++ % 10 != 0 || mc.level == null) return;
		Map<Integer, ItemStack> byIndex = new HashMap<>();
		for (Slot sl : s.getMenu().slots) {
			if (!(sl.container instanceof Inventory)) byIndex.put(sl.getContainerSlot(), sl.getItem());
		}
		BlazeConfig cfg = BlazeConfig.get();
		boolean changed = false;
		for (var en : byIndex.entrySet()) {
			ItemStack st = en.getValue();
			if (st.isEmpty()) continue;
			StringBuilder sb = new StringBuilder();
			for (Component c : st.getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL)) {
				sb.append(c.getString()).append('\n');
			}
			String text = ChatFormatting.stripFormatting(sb.toString());
			if (text == null || !text.contains("Status:")) continue;
			ItemStack above = byIndex.get(en.getKey() - 9);
			if (above == null || above.isEmpty()) continue;
			BoosterTimers.Type type = BoosterTimers.typeOf(above.getHoverName().getString());
			if (type == null) continue;

			long now = System.currentTimeMillis();
			Matcher m = TIME.matcher(text);
			if (text.contains("Status: Aktiv") && m.find()) {
				long secs = (m.group(1) != null ? Long.parseLong(m.group(1)) * 3600 : 0)
						+ Long.parseLong(m.group(2)) * 60 + Long.parseLong(m.group(3));
				long end = now + secs * 1000;
				Long old = cfg.boosterTimerEnds.get(type.name());
				if (old == null || Math.abs(old - end) > 3000) {
					cfg.boosterTimerEnds.put(type.name(), end);
					changed = true;
				}
				Matcher b = BY.matcher(text);
				if (b.find()) cfg.boosterTimerBy.put(type.name(), b.group(1));
				if (type == BoosterTimers.Type.CHEST) {
					cfg.boosterEnd = end;
					if (b.find(0)) cfg.boosterBy = b.group(1);
				}
			} else if (!text.contains("Status: Aktiv")) {
				Long old = cfg.boosterTimerEnds.get(type.name());
				if (old != null && old > now) {        // laut Menü nicht (mehr) aktiv
					cfg.boosterTimerEnds.put(type.name(), now);
					changed = true;
				}
			}
		}
		if (changed) cfg.save();
	}
}
