package de.blazetracker;

import de.blazetracker.mixin.AbstractContainerScreenAccessor;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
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
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * /skilltree: gemaxte Skills („Stufe: 5 / 5“) leicht grün hinterlegen,
 * bei allen anderen steht die Stufe klein auf dem Slot (z. B. „4/5“).
 */
public final class SkillTree {
	private static final Pattern STUFE = Pattern.compile("stufe\\s*:?\\s*(\\d+)\\s*/\\s*(\\d+)");

	private SkillTree() {}

	public static boolean isSkillTree(AbstractContainerScreen<?> acs) {
		String t = acs.getTitle().getString().toLowerCase(Locale.ROOT);
		return t.contains("skill tree") || t.contains("skilltree") || t.contains("skill-tree");
	}

	/** {stufe, max} aus dem Tooltip, oder null. */
	static int[] level(Minecraft mc, ItemStack st) {
		if (st.isEmpty() || mc.level == null) return null;
		for (Component c : st.getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL)) {
			String s = ChatFormatting.stripFormatting(c.getString());
			if (s == null) continue;
			Matcher m = STUFE.matcher(s.toLowerCase(Locale.ROOT));
			if (m.find()) {
				try {
					return new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))};
				} catch (NumberFormatException e) {
					return null;
				}
			}
		}
		return null;
	}

	public static void register(Minecraft mc, AbstractContainerScreen<?> acs) {
		if (!isSkillTree(acs)) return;
		AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) acs;
		Map<Integer, int[]> levels = new HashMap<>();
		int[] tick = {0};
		// Tooltips nur alle paar Ticks lesen (Seitenwechsel / Kauf werden trotzdem schnell erkannt)
		ScreenEvents.afterTick(acs).register(s -> {
			if (tick[0]++ % 4 != 0) return;
			levels.clear();
			for (Slot sl : acs.getMenu().slots) {
				if (sl.container instanceof Inventory) continue;
				int[] lv = level(mc, sl.getItem());
				if (lv != null && lv[1] > 0) levels.put(sl.index, lv);
			}
		});
		ScreenEvents.afterExtract(acs).register((s, g, mouseX, mouseY, delta) -> {
			if (!BlazeConfig.get().skillTreeMark) return;
			int lx = acc.blazetracker$getLeftPos(), ly = acc.blazetracker$getTopPos();
			for (Slot sl : acs.getMenu().slots) {
				int[] lv = levels.get(sl.index);
				if (lv == null || sl.getItem().isEmpty()) continue;
				int x = lx + sl.x, y = ly + sl.y;
				if (lv[0] >= lv[1]) {
					g.fill(x, y, x + 16, y + 16, 0x4855FF55);
					g.outline(x - 1, y - 1, 18, 18, 0xC055FF55);
				} else {
					String txt = lv[0] + "/" + lv[1];
					int col = lv[0] == 0 ? 0xFFFF7777 : 0xFFFFFF55;
					g.pose().pushMatrix();
					g.pose().translate(x + 17, y + 11);
					g.pose().scale(0.6f, 0.6f);
					int w = mc.font.width(txt);
					g.fill(-w - 2, -1, 1, 9, 0xB0000000);
					g.text(mc.font, txt, -w, 0, col, true);
					g.pose().popMatrix();
				}
			}
		});
	}
}
